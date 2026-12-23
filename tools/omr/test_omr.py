"""Tests unitaires du vocabulaire OMR et du générateur de portées synthétiques."""

from fractions import Fraction
import ast
import json
import sys
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

sys.path.insert(0, str(Path(__file__).resolve().parent))

from kaggle_run import build_kernel_script, build_notebook_json  # noqa: E402
from omr_vocab import (  # noqa: E402
    BLANK_ID,
    DecodedNote,
    DecodedRest,
    MeasureAccidentals,
    STEP_TO_ORD,
    TIME_SIGNATURES,
    TOKEN_TO_ID,
    VOCAB,
    ctc_beam_search_decode,
    ctc_greedy_decode,
    decode_tokens_to_score,
    evaluate_prediction,
)
from openscore_loader import extract_fragments_from_musicxml, read_mxl_xml  # noqa: E402
from score_generator import DIVISIONS, generate_synthetic_score  # noqa: E402


class TestOmrVocabAndGenerator(unittest.TestCase):

    def test_vocab_unique_and_blank_zero(self) -> None:
        self.assertEqual(VOCAB[BLANK_ID], "<blank>")
        self.assertEqual(len(VOCAB), len(set(VOCAB)))
        self.assertEqual(len(VOCAB), len(TOKEN_TO_ID))

    def test_ctc_greedy_decode(self) -> None:
        ids = [
            0,
            TOKEN_TO_ID["clef:G2"],
            TOKEN_TO_ID["clef:G2"],
            0,
            TOKEN_TO_ID["time:4/4"],
            0,
            TOKEN_TO_ID["staff_step:4"],
            TOKEN_TO_ID["staff_step:4"],
            TOKEN_TO_ID["dur:quarter"],
            0,
            TOKEN_TO_ID["staff_step:4"],
        ]
        self.assertEqual(
            ctc_greedy_decode(ids),
            ["clef:G2", "time:4/4", "staff_step:4", "dur:quarter", "staff_step:4"],
        )

    def test_ctc_beam_search_prefers_complete_measure_and_syntax(self) -> None:
        def frames(spec):
            rows = []
            for scores in spec:
                row = [-10.0] * len(VOCAB)
                for tok, value in scores.items():
                    row[TOKEN_TO_ID[tok]] = value
                rows.append(row)
            return rows

        # Dernière durée ambiguë : le glouton choisit la noire (mesure 3/4), la recherche en faisceau la blanche (4/4)
        logits = frames([
            {"time:4/4": 5.0},
            {"staff_step:0": 5.0},
            {"dur:half": 5.0},
            {"staff_step:2": 5.0},
            {"dur:quarter": 2.0, "dur:half": 1.8},
            {"barline": 5.0},
        ])
        greedy = ctc_greedy_decode([max(range(len(r)), key=r.__getitem__) for r in logits])
        beam = ctc_beam_search_decode(logits)
        self.assertEqual(greedy[4], "dur:quarter")
        self.assertEqual(
            beam,
            ["time:4/4", "staff_step:0", "dur:half", "staff_step:2", "dur:half", "barline"],
        )
        self.assertEqual(decode_tokens_to_score(beam).rhythm_valid_rate(), 1.0)
        self.assertLess(decode_tokens_to_score(greedy).rhythm_valid_rate(), 1.0)

        # `vis_acc:*` doit être suivi de `staff_step:*` : un `dur:*` direct est élagué
        self.assertEqual(
            ctc_beam_search_decode(frames([{"vis_acc:#": 5.0}, {"dur:quarter": 5.0, "<blank>": 4.9}])),
            ["vis_acc:#"],
        )
        self.assertEqual(ctc_beam_search_decode([]), [])

    def test_generator_roundtrip_and_xml_consistency(self) -> None:
        for seed in range(200):
            xml_str, tokens, meta = generate_synthetic_score(seed=seed)
            root = ET.fromstring(xml_str)
            score = decode_tokens_to_score(tokens)

            self.assertEqual(score.clef, meta["clef"])
            self.assertEqual(score.fifths, meta["fifths"])
            self.assertEqual(score.time_signature, meta["time_signature"])
            self.assertEqual(len(score.measures), meta["num_measures"])

            beats, unit = TIME_SIGNATURES[score.time_signature]
            expected_len = Fraction(beats, unit)

            # Vérifie que chaque mesure XML correspond exactement au décodage depuis les jetons
            xml_measures = root.findall("./part/measure")
            self.assertEqual(len(xml_measures), len(score.measures))

            for xml_m, dec_m in zip(xml_measures, score.measures):
                total_dur = sum(
                    (ev.duration for ev in dec_m if isinstance(ev, (DecodedNote, DecodedRest))),
                    Fraction(0, 1),
                )
                self.assertEqual(total_dur, expected_len, f"seed={seed}")

                xml_notes = xml_m.findall("note")
                self.assertEqual(len(xml_notes), len(dec_m), f"seed={seed}")
                for xml_n, dec_ev in zip(xml_notes, dec_m):
                    dur_units = int(xml_n.findtext("duration"))
                    self.assertEqual(Fraction(dur_units, 4 * DIVISIONS), dec_ev.duration)
                    if xml_n.find("rest") is not None:
                        self.assertIsInstance(dec_ev, DecodedRest)
                    else:
                        self.assertIsInstance(dec_ev, DecodedNote)
                        step = xml_n.findtext("pitch/step")
                        alter_txt = xml_n.findtext("pitch/alter")
                        alter = int(alter_txt) if alter_txt is not None else 0
                        octave = int(xml_n.findtext("pitch/octave"))
                        self.assertEqual((dec_ev.step, dec_ev.alter, dec_ev.octave), (step, alter, octave))

    def test_evaluate_prediction_perfect_and_error(self) -> None:
        _, tokens, _ = generate_synthetic_score(seed=7)
        perfect = evaluate_prediction(tokens, tokens)
        self.assertEqual(perfect["ser"], 0.0)
        self.assertEqual(perfect["ner"], 0.0)
        self.assertEqual(perfect["header_ok"], 1.0)
        self.assertEqual(perfect["rhythm_valid_rate"], 1.0)
        self.assertEqual(perfect["exact_sequence"], 1.0)
        self.assertEqual(perfect["exact_notes"], 1.0)

        corrupted = tokens[:-2]
        err = evaluate_prediction(corrupted, tokens)
        self.assertGreater(err["ser"], 0.0)
        self.assertLess(err["rhythm_valid_rate"], 1.0)

    def test_measure_accidentals_octave_scoped_and_reset_on_barline(self) -> None:
        acc = MeasureAccidentals(fifths=1)  # Fa# à la clé
        f5_diatonic = 5 * 7 + STEP_TO_ORD["F"]
        f4_diatonic = 4 * 7 + STEP_TO_ORD["F"]
        # Fa5 dièse suit l'armure : aucun signe visible
        self.assertIsNone(acc.visible_accidental(f5_diatonic, "F", 1))
        # Fa5 bécarre : signe visible 'n'
        self.assertEqual(acc.visible_accidental(f5_diatonic, "F", 0), "n")
        # Fa4 dièse (autre octave) reste régi par l'armure : aucun signe visible
        self.assertIsNone(acc.visible_accidental(f4_diatonic, "F", 1))
        # Deuxième Fa5 bécarre dans la même mesure : aucun signe visible
        self.assertIsNone(acc.visible_accidental(f5_diatonic, "F", 0))

    def test_kaggle_kernel_script_and_notebook_valid(self) -> None:
        script = build_kernel_script(["--preset", "smoke"])
        ast.parse(script)
        self.assertNotIn("KGAT_", script)
        self.assertIn("train_crnn.py", script)
        nb = json.loads(build_notebook_json(script))
        self.assertEqual(nb["nbformat"], 4)
        self.assertEqual(nb["cells"][0]["cell_type"], "code")

    def test_openscore_extract_fragments_and_mxl_roundtrip(self) -> None:
        import tempfile
        import zipfile

        xml_src, expected_tokens, _ = generate_synthetic_score(seed=19, min_measures=3, max_measures=3)
        frags = extract_fragments_from_musicxml(xml_src, min_measures=2, max_measures=4, source_name="test")
        self.assertEqual(len(frags), 1)
        _, extracted_tokens, _ = frags[0]
        self.assertEqual(extracted_tokens, expected_tokens)

        with tempfile.TemporaryDirectory() as tmp:
            mxl_path = Path(tmp) / "sample.mxl"
            with zipfile.ZipFile(mxl_path, "w") as zf:
                zf.writestr("score.xml", xml_src.encode("utf-8"))
            loaded_xml = read_mxl_xml(mxl_path)
            self.assertIn("<score-partwise", loaded_xml)

    def test_render_synth_compiles_and_lilypond_fallback(self) -> None:
        src = (Path(__file__).resolve().parent / "render_synth.py").read_text(encoding="utf-8")
        compile(src, "render_synth.py", "exec")
        try:
            import numpy as np
            from PIL import Image  # noqa: F401
        except ImportError:
            self.skipTest("numpy/Pillow absents")
        import random
        import types
        from unittest import mock

        if "verovio" not in sys.modules:
            try:
                import verovio  # noqa: F401
            except ImportError:
                sys.modules["verovio"] = types.SimpleNamespace(toolkit=lambda: None)  # type: ignore[assignment]
        import render_synth as rs

        # Sans lilypond : helper silencieux, repli possible
        with mock.patch.object(rs.shutil, "which", return_value=None):
            self.assertFalse(rs.lilypond_available())
            self.assertIsNone(rs.render_musicxml_lilypond("<score-partwise/>", random.Random(1)))
        # lilypond présent mais en échec : None, jamais d'exception
        with mock.patch.object(rs.shutil, "which", return_value="/bin/true"), \
                mock.patch.object(rs.subprocess, "run", side_effect=OSError("boom")):
            self.assertIsNone(rs.render_musicxml_lilypond("<score-partwise/>", random.Random(1)))
        self.assertIn("one-line-breaking", rs._prepare_lilypond_source('\\version "2.24.0"\n\\score {}', 20.0))

        # Distracteurs : portée intacte, image toujours valide, jamais plus étroite
        staff = np.full((60, 400), 255, dtype=np.uint8)
        for y in (20, 25, 30, 35, 40):
            staff[y, :] = 0
        for seed in range(12):
            out = rs.add_typographic_distractors(staff, random.Random(seed))
            self.assertEqual(out.dtype, np.uint8)
            self.assertEqual(out.shape[1], staff.shape[1])
            self.assertGreaterEqual(out.shape[0], staff.shape[0])
            self.assertEqual(int((out == 0).all(axis=1).sum()), 5)
        aug = rs.augment_photo(staff, random.Random(3), distractor_prob=1.0)
        self.assertEqual(aug.ndim, 2)


if __name__ == "__main__":
    unittest.main()
