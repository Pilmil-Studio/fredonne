"""Évaluation bout-en-bout (détecteur de portées + CRNN) sur un dossier d'images de pages."""

import argparse
import json
from pathlib import Path
from typing import Dict, List, Tuple

import numpy as np
import onnxruntime as ort
from PIL import Image, ImageDraw

from omr_vocab import ctc_greedy_decode, decode_tokens_to_score
from page_generator import PAGE_INPUT_SIZE, letterbox_page
from render_synth import normalize_staff_image
from staff_detector import decode_staff_boxes


def run_full_page_inference(
    image_path: Path,
    det_sess: ort.InferenceSession,
    crnn_sess: ort.InferenceSession,
    conf_thresh: float = 0.35,
) -> Tuple[Dict[str, object], Image.Image]:
    """Détecte les portées sur `image_path`, lit chaque portée au CRNN et produit un aperçu annoté."""
    gray_img = Image.open(image_path).convert("L")
    arr = np.asarray(gray_img, dtype=np.uint8)
    orig_h, orig_w = arr.shape

    lb_u8, scale, pad_x, pad_y = letterbox_page(arr, target_size=PAGE_INPUT_SIZE)
    gray_lb = lb_u8.astype(np.float32) / 255.0
    bg = max(float(np.percentile(gray_lb, 90)), 0.25)
    det_in = np.clip((bg - gray_lb) / bg, 0.0, 1.0).astype(np.float32)[None, None, :, :]

    det_out = det_sess.run(None, {"page_image": det_in})[0][0]
    boxes = decode_staff_boxes(det_out, conf_thresh=conf_thresh, iou_thresh=0.35)

    annotated = gray_img.convert("RGB")
    draw = ImageDraw.Draw(annotated)
    staff_results: List[Dict[str, object]] = []

    for idx, (cx, cy, bw, bh, score) in enumerate(boxes):
        # Marge de sécurité (+3 % largeur, +8 % hauteur) pour ne jamais couper une barre finale ou ligne supplémentaire
        bw_pad = bw * 1.06
        bh_pad = bh * 1.16
        # Convertit du repère letterbox [0, 1] vers le repère pixel de l'image d'origine
        x0_lb = (cx - bw_pad * 0.5) * PAGE_INPUT_SIZE
        y0_lb = (cy - bh_pad * 0.5) * PAGE_INPUT_SIZE
        x1_lb = (cx + bw_pad * 0.5) * PAGE_INPUT_SIZE
        y1_lb = (cy + bh_pad * 0.5) * PAGE_INPUT_SIZE

        x0 = max(0, int(round((x0_lb - pad_x) / scale)))
        y0 = max(0, int(round((y0_lb - pad_y) / scale)))
        x1 = min(orig_w, int(round((x1_lb - pad_x) / scale)))
        y1 = min(orig_h, int(round((y1_lb - pad_y) / scale)))
        if x1 - x0 < 24 or y1 - y0 < 12:
            continue

        crop = arr[y0:y1, x0:x1]
        norm_staff = normalize_staff_image(crop)
        crnn_in = norm_staff[None, None, :, :]
        logits = crnn_sess.run(["logits"], {"staff_image": crnn_in})[0][0]
        tokens = ctc_greedy_decode(logits.argmax(axis=-1).tolist())
        decoded = decode_tokens_to_score(tokens)
        notes_preview = [sig[1] for sig in decoded.event_signatures()[:12]]

        draw.rectangle([x0, y0, x1, y1], outline=(210, 40, 40), width=3)
        draw.text((x0 + 4, max(0, y0 - 14)), f"#{idx+1} ({score:.2f}) {' '.join(notes_preview[:6])}", fill=(210, 40, 40))

        staff_results.append({
            "staff_index": idx + 1,
            "score": round(score, 3),
            "bbox_px": [x0, y0, x1, y1],
            "clef": decoded.clef,
            "fifths": decoded.fifths,
            "time_signature": decoded.time_signature,
            "measure_count": len(decoded.measures),
            "rhythm_valid_rate": round(decoded.rhythm_valid_rate(), 3),
            "tokens": tokens,
            "notes_preview": notes_preview,
        })

    return {
        "file": image_path.name,
        "size": [orig_w, orig_h],
        "detected_staves": len(staff_results),
        "staves": staff_results,
    }, annotated


def main() -> None:
    parser = argparse.ArgumentParser(description="Évaluation page entière sur images réelles libres")
    parser.add_argument("--images-dir", type=Path, default=Path(".omr-runs/real-pages"))
    parser.add_argument("--detector-onnx", type=Path, required=True)
    parser.add_argument("--crnn-onnx", type=Path, required=True)
    parser.add_argument("--out-dir", type=Path, default=Path(".omr-runs/real-eval"))
    parser.add_argument("--conf", type=float, default=0.35)
    args = parser.parse_args()

    args.out_dir.mkdir(parents=True, exist_ok=True)
    det_sess = ort.InferenceSession(str(args.detector_onnx), providers=["CPUExecutionProvider"])
    crnn_sess = ort.InferenceSession(str(args.crnn_onnx), providers=["CPUExecutionProvider"])

    images = sorted(
        p for p in args.images_dir.iterdir()
        if p.is_file() and p.suffix.lower() in (".png", ".jpg", ".jpeg")
    )
    results: List[Dict[str, object]] = []
    for img_path in images:
        res, annotated = run_full_page_inference(img_path, det_sess, crnn_sess, conf_thresh=args.conf)
        results.append(res)
        annotated.save(args.out_dir / f"annot_{img_path.stem}.png")
        print(f"[real-eval] {img_path.name}: {res['detected_staves']} portées détectées")

    (args.out_dir / "real_pages_eval.json").write_text(
        json.dumps(results, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )


if __name__ == "__main__":
    main()
