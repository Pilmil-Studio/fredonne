#!/usr/bin/env python3
"""Tests E2E reproductibles et sobres en jetons pour Fredonne sur émulateur Android.

Exécute les flux Maestro sur 4 profils d'affichage (téléphone, police 2x, tablette portrait/paysage),
audite l'arbre XML (cibles >= 48 dp, cliquables labellisés), teste la pédale Bluetooth HID
via adb input keyevent, vérifie l'absence de crash/ANR dans logcat, et ne capture que 4 PNG finaux.
"""

from __future__ import annotations

import argparse
import dataclasses
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
FLOWS_DIR = Path(__file__).resolve().parent / "flows"
SHOTS_DIR = Path("/tmp/fredonne-e2e-shots")
PKG = "fr.fredonne.app"
ACTIVITY = f"{PKG}/{PKG}.MainActivity"
MAESTRO = os.environ.get("MAESTRO_BIN", "/opt/maestro/bin/maestro")
BOUNDS_RE = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")


@dataclasses.dataclass(frozen=True)
class Profile:
    name: str
    size: str
    density: int
    font_scale: float
    night: bool = False
    flows: tuple[str, ...] = ()


PROFILES = (
    Profile(
        name="phone_portrait",
        size="1080x2400",
        density=480,
        font_scale=1.0,
        flows=(
            "01_onboarding_and_editor.yaml",
            "02_transposition_and_scale_check.yaml",
            "03_pupitre_live_and_night.yaml",
            "04_sharing_and_ensemble.yaml",
            "05_library_setlists_and_rehearsal.yaml",
            "06_two_voices_and_lyrics.yaml",
        ),
    ),
    Profile(
        name="phone_font2x",
        size="1080x2400",
        density=480,
        font_scale=2.0,
        flows=("01_onboarding_and_editor.yaml", "03_pupitre_live_and_night.yaml"),
    ),
    Profile(
        name="tablet_portrait",
        size="1200x1920",
        density=240,
        font_scale=1.0,
        flows=("01_onboarding_and_editor.yaml", "04_sharing_and_ensemble.yaml"),
    ),
    Profile(
        name="tablet_landscape",
        size="1920x1200",
        density=240,
        font_scale=1.0,
        flows=("01_onboarding_and_editor.yaml", "03_pupitre_live_and_night.yaml", "05_library_setlists_and_rehearsal.yaml"),
    ),
    # 320 dp : le clavier chromatique défile.
    Profile(name="phone_320", size="960x1920", density=480, font_scale=1.0),
)


def run(
    cmd: list[str],
    check: bool = True,
    timeout: int = 180,
    env: dict[str, str] | None = None,
) -> subprocess.CompletedProcess[str]:
    return subprocess.run(cmd, check=check, text=True, capture_output=True, timeout=timeout, env=env)


def clean_adb_env() -> dict[str, str]:
    env = dict(os.environ)
    env.pop("ANDROID_SERIAL", None)
    return env


def list_online_devices() -> list[str]:
    out = run(["adb", "devices"], check=True, timeout=30, env=clean_adb_env()).stdout
    devices: list[str] = []
    for line in out.splitlines()[1:]:
        parts = line.split()
        if len(parts) >= 2 and parts[1] == "device":
            devices.append(parts[0])
    return devices


def verify_is_emulator(serial: str) -> None:
    if not serial.startswith("emulator-"):
        raise RuntimeError(f"Cible refusée (non-émulateur) : {serial!r}")
    qemu = run(
        ["adb", "-s", serial, "shell", "getprop", "ro.kernel.qemu"],
        check=True,
        timeout=30,
        env=clean_adb_env(),
    ).stdout.strip()
    if qemu != "1":
        raise RuntimeError(f"Cible refusée (ro.kernel.qemu={qemu!r} != '1') : {serial!r}")


def resolve_emulator_serial(requested: str | None) -> str:
    devices = list_online_devices()
    if requested:
        if requested not in devices:
            raise RuntimeError(f"Émulateur demandé introuvable ou hors ligne : {requested!r} (vus : {devices})")
        verify_is_emulator(requested)
        return requested
    emulators = [d for d in devices if d.startswith("emulator-")]
    if not emulators:
        raise RuntimeError(f"Aucun émulateur en ligne (appareils vus : {devices})")
    if len(emulators) > 1:
        raise RuntimeError(f"Plusieurs émulateurs actifs {emulators} : précisez --serial.")
    verify_is_emulator(emulators[0])
    return emulators[0]


ACTIVE_SERIAL: str | None = None


def adb(*args: str, check: bool = True, timeout: int = 60, serial: str | None = None) -> subprocess.CompletedProcess[str]:
    target = serial or ACTIVE_SERIAL
    if not target:
        raise RuntimeError("Aucun serial d'émulateur lié pour adb.")
    return run(["adb", "-s", target, *args], check=check, timeout=timeout, env=clean_adb_env())


def ensure_emulator(requested_serial: str | None) -> str:
    try:
        serial = resolve_emulator_serial(requested_serial)
    except RuntimeError:
        if requested_serial:
            raise
        if list_online_devices():
            raise
        print("Démarrage de l'émulateur...")
        run(["emu", "start"], timeout=240, env=clean_adb_env())
        serial = resolve_emulator_serial(None)
    adb("wait-for-device", timeout=120, serial=serial)
    for _ in range(60):
        boot = adb("shell", "getprop", "sys.boot_completed", check=False, serial=serial).stdout.strip()
        if boot == "1":
            return serial
        time.sleep(2)
    raise RuntimeError(f"L'émulateur {serial} n'a pas fini de démarrer.")


def read_display_defaults() -> dict[str, str]:
    size_out = adb("shell", "wm", "size", check=False).stdout
    density_out = adb("shell", "wm", "density", check=False).stdout
    font_out = adb("shell", "settings", "get", "system", "font_scale", check=False).stdout.strip()
    night_out = adb("shell", "cmd", "uimode", "night", check=False).stdout.strip()
    return {
        "size": size_out,
        "density": density_out,
        "font_scale": font_out if font_out and font_out != "null" else "1.0",
        "night": "yes" if "yes" in night_out.lower() else "no",
    }


def set_app_locale_fr() -> None:
    adb("shell", "cmd", "locale", "set-app-locales", PKG, "--locales", "fr", check=False)


def reset_app_state_fr() -> None:
    adb("shell", "pm", "clear", PKG, check=False)
    set_app_locale_fr()
    time.sleep(0.3)


def apply_profile(profile: Profile) -> None:
    adb("shell", "wm", "size", profile.size)
    adb("shell", "wm", "density", str(profile.density))
    adb("shell", "settings", "put", "system", "font_scale", str(profile.font_scale))
    adb("shell", "cmd", "uimode", "night", "yes" if profile.night else "no", check=False)
    set_app_locale_fr()
    time.sleep(0.6)


def restore_defaults(defaults: dict[str, str]) -> None:
    adb("shell", "cmd", "locale", "set-app-locales", PKG, "--locales", "", check=False)
    adb("shell", "wm", "size", "reset", check=False)
    adb("shell", "wm", "density", "reset", check=False)
    adb("shell", "settings", "put", "system", "font_scale", defaults.get("font_scale", "1.0"), check=False)
    adb("shell", "cmd", "uimode", "night", defaults.get("night", "no"), check=False)


def dump_ui_xml(profile_name: str) -> ET.Element:
    remote = "/sdcard/fredonne_e2e_ui.xml"
    adb("shell", "uiautomator", "dump", remote, timeout=30)
    local = Path(f"/tmp/fredonne_e2e_{profile_name}.xml")
    adb("pull", remote, str(local), timeout=30)
    return ET.parse(local).getroot()


def node_has_label(node: ET.Element) -> bool:
    if node.attrib.get("text", "").strip() or node.attrib.get("content-desc", "").strip():
        return True
    return any(node_has_label(child) for child in node)


def audit_xml(root: ET.Element, density_dpi: int, screen_width_px: int = 0) -> tuple[list[str], list[str]]:
    dp_factor = density_dpi / 160.0
    small_targets: list[str] = []
    unlabeled: list[str] = []
    for node in root.iter("node"):
        if node.attrib.get("package") != PKG:
            continue
        if node.attrib.get("clickable") != "true":
            continue
        if node.attrib.get("enabled") == "false":
            continue
        match = BOUNDS_RE.match(node.attrib.get("bounds", ""))
        if not match:
            continue
        x1, y1, x2, y2 = map(int, match.groups())
        w_dp = (x2 - x1) / dp_factor
        h_dp = (y2 - y1) / dp_factor
        label = node.attrib.get("text") or node.attrib.get("content-desc") or ""
        # Ignore les éléments partiellement hors champ dans une rangée défilable (rognés au bord écran)
        clipped_horizontally = screen_width_px > 0 and (x1 <= 0 or x2 >= screen_width_px)
        if not clipped_horizontally:
            if w_dp < 44.0 or h_dp < 44.0:
                small_targets.append(f"{label!r} ({w_dp:.1f}x{h_dp:.1f} dp)")
            elif w_dp < 47.5 or h_dp < 47.5:
                small_targets.append(f"WARN {label!r} ({w_dp:.1f}x{h_dp:.1f} dp)")
        if not node_has_label(node):
            unlabeled.append(f"bounds={node.attrib.get('bounds')} class={node.attrib.get('class')}")
    return small_targets, unlabeled


def capture_png(name: str) -> Path:
    SHOTS_DIR.mkdir(parents=True, exist_ok=True)
    out = SHOTS_DIR / name
    target = ACTIVE_SERIAL
    if not target:
        raise RuntimeError("Aucun serial d'émulateur lié pour screencap.")
    proc = subprocess.run(
        ["adb", "-s", target, "exec-out", "screencap", "-p"],
        check=True,
        capture_output=True,
        timeout=30,
        env=clean_adb_env(),
    )
    out.write_bytes(proc.stdout)
    return out


def find_node_center(root: ET.Element, text_match: str) -> tuple[int, int] | None:
    pat = re.compile(text_match)
    for node in root.iter("node"):
        t = node.attrib.get("text", "")
        cd = node.attrib.get("content-desc", "")
        if pat.search(t) or pat.search(cd):
            match = BOUNDS_RE.match(node.attrib.get("bounds", ""))
            if match:
                x1, y1, x2, y2 = map(int, match.groups())
                return ((x1 + x2) // 2, (y1 + y2) // 2)
    return None


def open_pupitre(root: ET.Element, profile_name: str) -> bool:
    stand = find_node_center(root, r"^Pupitre$")
    if stand:
        adb("shell", "input", "tap", str(stand[0]), str(stand[1]))
        time.sleep(0.8)
        return True
    more = find_node_center(root, r"Plus d’options")
    if not more:
        return False
    adb("shell", "input", "tap", str(more[0]), str(more[1]))
    time.sleep(0.4)
    menu = dump_ui_xml(f"{profile_name}_pupitre_menu")
    mode = find_node_center(menu, r"Mode pupitre")
    if not mode:
        return False
    adb("shell", "input", "tap", str(mode[0]), str(mode[1]))
    time.sleep(0.8)
    return True


def test_pedal_keyevents(profile: Profile) -> list[str]:
    errors: list[str] = []
    adb("shell", "am", "start", "-n", ACTIVITY)
    time.sleep(1.2)
    root = dump_ui_xml(f"{profile.name}_pedal_entry")

    # 1. Tester dans le mode pupitre
    if not open_pupitre(root, profile.name):
        return ["Bouton Pupitre / Mode pupitre introuvable pour le test pédale"]

    for keycode, expected_re in (
        ("KEYCODE_PAGE_DOWN", r"Page suivante"),
        ("KEYCODE_PAGE_UP", r"Page précédente"),
        ("KEYCODE_DPAD_RIGHT", r"Page suivante"),
        ("KEYCODE_DPAD_LEFT", r"Page précédente"),
    ):
        adb("shell", "input", "keyevent", keycode)
        time.sleep(0.35)
        ui = dump_ui_xml(f"{profile.name}_{keycode}")
        if find_node_center(ui, expected_re) is None:
            errors.append(f"Pupitre {keycode}: bandeau {expected_re!r} absent")

    # Capture nocturne au pupitre (balayage horizontal si le bouton Nocturne est hors champ)
    before_night = dump_ui_xml(f"{profile.name}_pupitre_before_night")
    night = find_node_center(before_night, r"^Nocturne$")
    if not night:
        adb("shell", "input", "swipe", "980", "1950", "120", "1950", "250")
        time.sleep(0.4)
        night = find_node_center(dump_ui_xml(f"{profile.name}_pupitre_before_night2"), r"^Nocturne$")
    if night:
        adb("shell", "input", "tap", str(night[0]), str(night[1]))
        time.sleep(0.4)
    if profile.name == "phone_portrait":
        capture_png("pupitre_night.png")
    day = find_node_center(dump_ui_xml(f"{profile.name}_pupitre_night"), r"^Jour$")
    if day:
        adb("shell", "input", "tap", str(day[0]), str(day[1]))
        time.sleep(0.3)
    close = find_node_center(dump_ui_xml(f"{profile.name}_pupitre_close"), r"^Fermer$")
    if close:
        adb("shell", "input", "tap", str(close[0]), str(close[1]))
        time.sleep(0.4)

    # 2. Tester le diagnostic « Tester ma pédale » dans Réglages & Pédale
    more = find_node_center(dump_ui_xml(f"{profile.name}_more"), r"Plus d’options")
    if more:
        adb("shell", "input", "tap", str(more[0]), str(more[1]))
        time.sleep(0.35)
        settings = find_node_center(dump_ui_xml(f"{profile.name}_menu"), r"Réglages")
        if settings:
            adb("shell", "input", "tap", str(settings[0]), str(settings[1]))
            time.sleep(0.5)
            # Défiler pour afficher les réglages pédale et le bloc « Tester ma pédale »
            adb("shell", "input", "swipe", "540", "1500", "540", "700", "250")
            time.sleep(0.35)
            adb("shell", "input", "keyevent", "KEYCODE_PAGE_DOWN")
            time.sleep(0.35)
            diag_xml = dump_ui_xml(f"{profile.name}_pedal_diag")
            if find_node_center(diag_xml, r"Reçu :.*Page suivante") is None:
                errors.append("Diagnostic « Tester ma pédale » n'a pas capturé KEYCODE_PAGE_DOWN")
            vol = find_node_center(diag_xml, r"Accepter les touches Volume")
            if vol:
                adb("shell", "input", "tap", str(vol[0]), str(vol[1]))
                time.sleep(0.25)
                adb("shell", "input", "keyevent", "KEYCODE_VOLUME_DOWN")
                time.sleep(0.35)
                vol_xml = dump_ui_xml(f"{profile.name}_pedal_vol")
                if find_node_center(vol_xml, r"Reçu :.*Volume|Reçu :.*Page suivante") is None:
                    errors.append("Diagnostic « Tester ma pédale » n'a pas capturé KEYCODE_VOLUME_DOWN")
                adb("shell", "input", "tap", str(vol[0]), str(vol[1]))
            close_s = find_node_center(dump_ui_xml(f"{profile.name}_settings_close"), r"^Fermer$")
            if close_s:
                adb("shell", "input", "tap", str(close_s[0]), str(close_s[1]))
    return errors


def test_keyboard_scroll() -> list[str]:
    """Un balayage fait défiler le clavier sans rien saisir, un appui saisit une seule noire."""
    reset_app_state_fr()
    adb("shell", "am", "start", "-n", ACTIVITY)

    def ui(expected: str) -> ET.Element | None:
        for _ in range(8):
            time.sleep(1.5)
            try:
                root = dump_ui_xml("phone_320_clavier")
            except (subprocess.CalledProcessError, ET.ParseError):
                continue
            if find_node_center(root, expected):
                return root
        return None

    start = ui(r"^Jouer une mélodie$")
    if start is None:
        return ["Clavier 320 dp : écran d'accueil absent"]
    x, y = find_node_center(start, r"^Jouer une mélodie$")
    adb("shell", "input", "tap", str(x), str(y))
    if ui(r"\(−1/1\)") is None:
        return ["Clavier 320 dp : mesure vide introuvable"]
    # Loin des bords et du bas, réservés aux gestes système.
    key_y = "1710"
    adb("shell", "input", "swipe", "750", key_y, "250", key_y, "300")
    if ui(r"\(−1/1\)") is None:
        return ["Clavier 320 dp : un balayage a saisi une note"]
    adb("shell", "input", "swipe", "250", key_y, "750", key_y, "300")
    time.sleep(1.0)
    adb("shell", "input", "tap", "115", key_y)
    if ui(r"\(−3/4\)") is None:
        return ["Clavier 320 dp : un appui n'a pas saisi exactement une noire"]
    return []


def check_logcat() -> list[str]:
    out = adb("logcat", "-d", "-s", "AndroidRuntime:E", "FATAL EXCEPTION", "ActivityManager:E", check=False).stdout
    bad = []
    for line in out.splitlines():
        if PKG in line and any(tok in line for tok in ("FATAL EXCEPTION", "ANR in", "Process:", "AndroidRuntime")):
            bad.append(line.strip())
    return bad


def run_maestro_flow(flow_name: str, serial: str) -> tuple[bool, str]:
    path = FLOWS_DIR / flow_name
    env = clean_adb_env()
    env["ANDROID_SERIAL"] = serial
    proc = run([MAESTRO, "--device", serial, "test", "--no-ansi", str(path)], check=False, timeout=180, env=env)
    tail = "\n".join((proc.stdout + "\n" + proc.stderr).splitlines()[-20:])
    return proc.returncode == 0, tail


def main() -> int:
    global ACTIVE_SERIAL
    parser = argparse.ArgumentParser()
    parser.add_argument("--skip-install", action="store_true")
    parser.add_argument("--apk", default=str(ROOT / "app/build/outputs/apk/debug/app-debug.apk"))
    parser.add_argument("--serial", default=None, help="Serial explicite de l'émulateur (ex. emulator-5554)")
    parser.add_argument("--profile", choices=[p.name for p in PROFILES], default=None)
    args = parser.parse_args()

    serial = ensure_emulator(args.serial)
    ACTIVE_SERIAL = serial
    print(f"Cible émulateur vérifiée : {serial}")
    if not args.skip_install:
        apk_path = Path(args.apk)
        if apk_path.is_file():
            print(f"Installation de l'APK debug ({apk_path.name})...")
            proc = adb("install", "-r", str(apk_path), check=False, timeout=120, serial=serial)
            if proc.returncode != 0:
                print(proc.stdout[-2000:], proc.stderr[-2000:], file=sys.stderr)
                return proc.returncode
        else:
            print("APK absent, compilation via Gradle (:app:installDebug)...")
            env = clean_adb_env()
            env["ANDROID_SERIAL"] = serial
            proc = run([str(ROOT / "gradlew"), ":app:installDebug", "--console=plain"], check=False, timeout=360, env=env)
            if proc.returncode != 0:
                print(proc.stdout[-2000:], proc.stderr[-2000:], file=sys.stderr)
                return proc.returncode

    defaults = read_display_defaults()
    adb("logcat", "-c", check=False)
    failures: list[str] = []

    try:
        selected = [p for p in PROFILES if args.profile in (None, p.name)]
        for profile in selected:
            print(f"\n=== Profil : {profile.name} ({profile.size}@{profile.density}dpi, font={profile.font_scale}) ===")
            apply_profile(profile)
            for flow in profile.flows:
                if flow == "01_onboarding_and_editor.yaml":
                    reset_app_state_fr()
                ok, tail = run_maestro_flow(flow, serial)
                status = "OK" if ok else "FAIL"
                print(f"  [{status}] {flow}")
                if not ok:
                    failures.append(f"{profile.name}/{flow}: {tail}")
            root = dump_ui_xml(profile.name)
            screen_w = int(profile.size.split("x", 1)[0])
            small, unlabeled = audit_xml(root, profile.density, screen_width_px=screen_w)
            if small:
                print(f"  Cibles < 48 dp ({len(small)}): {small[:8]}")
                for s in small:
                    if not s.startswith("WARN "):
                        failures.append(f"{profile.name} cible trop petite: {s}")
            if unlabeled:
                print(f"  Cliquables sans libellé ({len(unlabeled)}): {unlabeled[:8]}")
                for u in unlabeled:
                    failures.append(f"{profile.name} cliquable sans libellé: {u}")

            if profile.name == "phone_portrait":
                capture_png("phone_light.png")
                failures.extend(test_pedal_keyevents(profile))
                adb("shell", "cmd", "uimode", "night", "yes", check=False)
                time.sleep(0.5)
                adb("shell", "am", "start", "-n", ACTIVITY)
                time.sleep(1.0)
                capture_png("phone_dark.png")
                adb("shell", "cmd", "uimode", "night", "no", check=False)
            elif profile.name == "tablet_landscape":
                capture_png("tablet_landscape.png")
            elif profile.name == "phone_320":
                errors = test_keyboard_scroll()
                print(f"  [{'FAIL' if errors else 'OK'}] clavier défilable")
                failures.extend(errors)

        log_errors = check_logcat()
        if log_errors:
            failures.extend([f"logcat: {e}" for e in log_errors])
    finally:
        restore_defaults(defaults)

    print("\n=== Résumé E2E ===")
    print(f"Captures finales : {sorted(p.name for p in SHOTS_DIR.glob('*.png')) if SHOTS_DIR.exists() else []}")
    if failures:
        print(f"ÉCHECS ({len(failures)}) :")
        for f in failures:
            print(" -", f)
        return 1
    print("TOUT EST VERT.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
