"""Chargeur de fragments monophoniques depuis les corpus OpenScore (CC0 1.0)."""

from fractions import Fraction
import json
from pathlib import Path
import random
from typing import Dict, List, Optional, Sequence, Tuple
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

from omr_vocab import (
    CLEF_BOTTOM_DIATONIC,
    DURATION_SPECS,
    FIFTHS_MAX,
    FIFTHS_MIN,
    REST_KEYS,
    STAFF_STEP_MAX,
    STAFF_STEP_MIN,
    STEPS,
    TIME_SIGNATURES,
)
from score_generator import serialize_monophonic_measures

FRACTION_TO_NOTE_DUR: Dict[Fraction, str] = {spec[0]: key for key, spec in DURATION_SPECS.items()}
FRACTION_TO_REST_DUR: Dict[Fraction, str] = {DURATION_SPECS[key][0]: key for key in REST_KEYS}

OPENSCORE_REPOS: Tuple[Tuple[str, str], ...] = (
    ("OpenScore/Lieder", "main"),
    ("OpenScore/StringQuartets", "main"),
)


def read_mxl_xml(path: Path) -> str:
    """Lit le contenu MusicXML d'un fichier `.mxl` (compressé) ou `.xml`/`.musicxml`."""
    if path.suffix.lower() != ".mxl":
        return path.read_text(encoding="utf-8", errors="replace")

    with zipfile.ZipFile(path, "r") as zf:
        names = zf.namelist()
        target: Optional[str] = None
        if "META-INF/container.xml" in names:
            container = ET.fromstring(zf.read("META-INF/container.xml"))
            for rootfile in container.iter():
                if rootfile.tag.endswith("rootfile"):
                    full_path = rootfile.attrib.get("full-path", "")
                    if full_path in names:
                        target = full_path
                        break
        if target is None:
            for name in names:
                low = name.lower()
                if not low.startswith("meta-inf/") and (low.endswith(".xml") or low.endswith(".musicxml")):
                    target = name
                    break
        if target is None:
            raise ValueError(f"Aucun fichier MusicXML trouvé dans {path}")
        return zf.read(target).decode("utf-8", errors="replace")


def _local_tag(elem: ET.Element) -> str:
    return elem.tag.split("}", 1)[-1]


def _parse_measure_events(
    measure_el: ET.Element,
    divisions: int,
    clef: str,
    fifths: int,
    time_sig: str,
) -> Optional[List[Tuple[bool, str, str, int, int]]]:
    """Extrait les événements d'une mesure strictement monophonique dans le périmètre v1, ou None."""
    if divisions <= 0 or clef not in CLEF_BOTTOM_DIATONIC or time_sig not in TIME_SIGNATURES:
        return None
    if not (FIFTHS_MIN <= fifths <= FIFTHS_MAX):
        return None

    beats, unit = TIME_SIGNATURES[time_sig]
    expected_len = Fraction(beats, unit)
    bottom_diatonic = CLEF_BOTTOM_DIATONIC[clef]

    events: List[Tuple[bool, str, str, int, int]] = []
    voices = set()
    total_dur = Fraction(0, 1)

    for child in measure_el:
        tag = _local_tag(child)
        if tag in ("backup", "forward"):
            return None
        if tag != "note":
            continue

        is_rest = False
        has_chord = False
        has_grace = False
        has_unsupported = False
        dur_val: Optional[int] = None
        step: Optional[str] = None
        octave: Optional[int] = None
        alter = 0
        voice_id = "1"

        for sub in child:
            stag = _local_tag(sub)
            if stag == "chord":
                has_chord = True
            elif stag == "grace":
                has_grace = True
            elif stag in ("time-modification", "cue"):
                has_unsupported = True
            elif stag == "notations":
                for nsub in sub:
                    if _local_tag(nsub) in ("tied", "tuplet"):
                        has_unsupported = True
            elif stag == "tie":
                has_unsupported = True
            elif stag == "rest":
                is_rest = True
            elif stag == "duration" and sub.text:
                try:
                    dur_val = int(sub.text.strip())
                except ValueError:
                    return None
            elif stag == "voice" and sub.text:
                voice_id = sub.text.strip()
            elif stag == "pitch":
                for psub in sub:
                    ptag = _local_tag(psub)
                    if ptag == "step" and psub.text:
                        step = psub.text.strip().upper()
                    elif ptag == "octave" and psub.text:
                        try:
                            octave = int(psub.text.strip())
                        except ValueError:
                            return None
                    elif ptag == "alter" and psub.text:
                        try:
                            alter = int(round(float(psub.text.strip())))
                        except ValueError:
                            return None

        if has_chord or has_grace or has_unsupported or dur_val is None or dur_val <= 0:
            return None

        voices.add(voice_id)
        if len(voices) > 1:
            return None

        dur_frac = Fraction(dur_val, 4 * divisions)
        total_dur += dur_frac

        if is_rest:
            dur_key = FRACTION_TO_REST_DUR.get(dur_frac)
            if dur_key is None:
                return None
            events.append((True, dur_key, "C", 0, 4))
        else:
            dur_key = FRACTION_TO_NOTE_DUR.get(dur_frac)
            if dur_key is None or step not in STEPS or octave is None:
                return None
            if alter not in (-1, 0, 1):
                return None
            diatonic = octave * 7 + STEPS.index(step)
            staff_step = diatonic - bottom_diatonic
            if not (STAFF_STEP_MIN <= staff_step <= STAFF_STEP_MAX):
                return None
            events.append((False, dur_key, step, alter, octave))

    if not events or total_dur != expected_len:
        return None
    return events


def extract_fragments_from_musicxml(
    xml_text: str,
    min_measures: int = 2,
    max_measures: int = 4,
    source_name: str = "openscore",
) -> List[Tuple[str, List[str], Dict[str, object]]]:
    """Découpe un MusicXML en fragments monophoniques de `min_measures..max_measures` mesures."""
    root = ET.fromstring(xml_text)
    if _local_tag(root) != "score-partwise":
        return []

    fragments: List[Tuple[str, List[str], Dict[str, object]]] = []

    for part in root:
        if _local_tag(part) != "part":
            continue

        divisions = 0
        clef: Optional[str] = None
        fifths: Optional[int] = None
        time_sig: Optional[str] = None
        run_measures: List[List[Tuple[bool, str, str, int, int]]] = []

        def flush_run() -> None:
            if (
                len(run_measures) >= min_measures
                and clef in CLEF_BOTTOM_DIATONIC
                and fifths is not None
                and time_sig in TIME_SIGNATURES
            ):
                xml_str, tokens, meta = serialize_monophonic_measures(clef, fifths, time_sig, run_measures)
                meta["source"] = source_name
                fragments.append((xml_str, tokens, meta))
            run_measures.clear()

        for measure_el in part:
            if _local_tag(measure_el) != "measure":
                continue

            new_div = divisions
            new_clef = clef
            new_fifths = fifths
            new_time = time_sig
            header_changed = False

            for child in measure_el:
                if _local_tag(child) != "attributes":
                    continue
                for attr in child:
                    atag = _local_tag(attr)
                    if atag == "divisions" and attr.text:
                        try:
                            new_div = int(attr.text.strip())
                        except ValueError:
                            new_div = 0
                    elif atag == "key":
                        for ksub in attr:
                            if _local_tag(ksub) == "fifths" and ksub.text:
                                try:
                                    new_fifths = int(ksub.text.strip())
                                except ValueError:
                                    new_fifths = None
                                header_changed = header_changed or (new_fifths != fifths)
                    elif atag == "time":
                        beats_txt: Optional[str] = None
                        unit_txt: Optional[str] = None
                        for tsub in attr:
                            ttag = _local_tag(tsub)
                            if ttag == "beats" and tsub.text:
                                beats_txt = tsub.text.strip()
                            elif ttag == "beat-type" and tsub.text:
                                unit_txt = tsub.text.strip()
                        if beats_txt and unit_txt:
                            new_time = f"{beats_txt}/{unit_txt}"
                            header_changed = header_changed or (new_time != time_sig)
                    elif atag == "clef":
                        sign_txt = ""
                        line_txt = ""
                        for csub in attr:
                            ctag = _local_tag(csub)
                            if ctag == "sign" and csub.text:
                                sign_txt = csub.text.strip().upper()
                            elif ctag == "line" and csub.text:
                                line_txt = csub.text.strip()
                        if sign_txt or line_txt:
                            new_clef = f"{sign_txt}{line_txt}"
                            header_changed = header_changed or (new_clef != clef)

            if header_changed:
                flush_run()

            divisions = new_div
            clef = new_clef
            fifths = new_fifths
            time_sig = new_time

            if clef is None or fifths is None or time_sig is None:
                flush_run()
                continue

            events = _parse_measure_events(measure_el, divisions, clef, fifths, time_sig)
            if events is None:
                flush_run()
                continue

            run_measures.append(events)
            if len(run_measures) >= max_measures:
                flush_run()

        flush_run()

    return fragments


def download_openscore_mxl(
    cache_dir: Path,
    max_files: int = 80,
    seed: int = 20261215,
) -> List[Path]:
    """Télécharge un échantillon de `.mxl` OpenScore (CC0 1.0) dans `cache_dir`."""
    cache_dir.mkdir(parents=True, exist_ok=True)
    existing = sorted(cache_dir.glob("*.mxl"))
    if len(existing) >= max_files:
        return existing[:max_files]

    candidates: List[Tuple[str, str, str]] = []
    for repo, branch in OPENSCORE_REPOS:
        tree_url = f"https://api.github.com/repos/{repo}/git/trees/{branch}?recursive=1"
        req = urllib.request.Request(tree_url, headers={"User-Agent": "fredonne-omr/1.0"})
        try:
            with urllib.request.urlopen(req, timeout=20) as resp:
                data = json.loads(resp.read().decode("utf-8"))
            for item in data.get("tree", []):
                p = str(item.get("path", ""))
                if p.lower().endswith(".mxl"):
                    candidates.append((repo, branch, p))
        except Exception as exc:
            print(f"[openscore] avertissement liste {repo}: {exc}")

    rng = random.Random(seed)
    rng.shuffle(candidates)

    downloaded: List[Path] = list(existing)
    seen_names = {p.name for p in downloaded}
    for repo, branch, rel_path in candidates:
        if len(downloaded) >= max_files:
            break
        safe_name = f"{repo.replace('/', '__')}__{Path(rel_path).name}"
        if safe_name in seen_names:
            continue
        raw_url = f"https://raw.githubusercontent.com/{repo}/{branch}/{urllib.parse.quote(rel_path)}"
        req = urllib.request.Request(raw_url, headers={"User-Agent": "fredonne-omr/1.0"})
        try:
            with urllib.request.urlopen(req, timeout=20) as resp:
                blob = resp.read()
            out_path = cache_dir / safe_name
            out_path.write_bytes(blob)
            downloaded.append(out_path)
            seen_names.add(safe_name)
        except Exception:
            continue

    return downloaded[:max_files]


def load_openscore_fragments(
    cache_dir: Path,
    max_files: int = 80,
    min_measures: int = 2,
    max_measures: int = 4,
    download: bool = True,
    seed: int = 20261215,
) -> List[Tuple[str, List[str], Dict[str, object]]]:
    """Charge (et télécharge si besoin) des fragments monophoniques OpenScore CC0."""
    if download:
        mxl_files = download_openscore_mxl(cache_dir, max_files=max_files, seed=seed)
    else:
        mxl_files = sorted(cache_dir.glob("*.mxl"))[:max_files]

    all_fragments: List[Tuple[str, List[str], Dict[str, object]]] = []
    for mxl_path in mxl_files:
        try:
            xml_text = read_mxl_xml(mxl_path)
            frags = extract_fragments_from_musicxml(
                xml_text,
                min_measures=min_measures,
                max_measures=max_measures,
                source_name=mxl_path.name,
            )
            all_fragments.extend(frags)
        except Exception:
            continue
    return all_fragments
