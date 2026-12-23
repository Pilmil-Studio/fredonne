"""Évaluation bout-en-bout (détecteur de portées + CRNN) sur un dossier d'images de pages."""

import argparse
import json
from pathlib import Path
from typing import Dict, List, Optional, Tuple

import numpy as np
import onnxruntime as ort
from PIL import Image, ImageDraw

from omr_vocab import ctc_beam_search_decode, decode_tokens_to_score
from page_generator import PAGE_INPUT_SIZE, letterbox_page
from render_synth import normalize_staff_image
from staff_detector import decode_staff_boxes


WIDE_PAGE_RATIO_NUM, WIDE_PAGE_RATIO_DEN = 22, 10  # repli bandeau large si w / h > 2,2
DESKEW_MAX_DEG = 4.0
DESKEW_STEP_DEG = 0.5

PixelBox = Tuple[int, int, int, int]  # (x0, y0, x1, y1), x1 et y1 exclusifs


def _ink_threshold(gray: np.ndarray) -> int:
    """Seuil d'encre (`pixel < seuil`) : 60 % du fond, le fond étant le 90e centile (au moins 64)."""
    flat = gray.ravel()
    idx = (flat.size - 1) * 9 // 10
    p90 = int(np.partition(flat, idx)[idx])
    return max(p90, 64) * 6 // 10


def expand_box_by_ink_profile(gray: np.ndarray, x0: int, y0: int, x1: int, y1: int) -> PixelBox:
    """Étend `[x0, x1]` de la boîte `[y0, y1]` jusqu'aux vrais bords gauche/droit de la portée (profil d'encre vertical).

    Aligné sur `OmrImagePreprocess.expandBoxByInkProfile` : colonne de portée = au moins
    `max(3, 3,5 % de la hauteur)` pixels d'encre ; trous tolérés `max(6, largeur // 100)` ; jamais de réduction.
    """
    h, w = gray.shape
    top = min(max(y0, 0), h - 1)
    bottom = min(max(y1, top + 1), h)
    left = min(max(x0, 0), w - 1)
    right = min(max(x1, left + 1), w)
    cols = (gray[top:bottom] < _ink_threshold(gray)).sum(axis=0)
    min_ink = max(3, ((bottom - top) * 35 + 500) // 1000)
    max_gap = max(6, w // 100)

    new_left, gap, x = left, 0, left - 1
    while x >= 0:
        if cols[x] >= min_ink:
            new_left, gap = x, 0
        else:
            gap += 1
            if gap > max_gap:
                break
        x -= 1
    new_right, gap, x = right, 0, right
    while x < w:
        if cols[x] >= min_ink:
            new_right, gap = x + 1, 0
        else:
            gap += 1
            if gap > max_gap:
                break
        x += 1
    return new_left, top, new_right, bottom


def detect_wide_staff_band_fallback(gray: np.ndarray, detected_box_count: int = 0) -> Optional[PixelBox]:
    """Repli sur image large (`w / h > 2,2`) sans boîte détectée : bande de portée par projection horizontale d'encre.

    Aligné sur `OmrImagePreprocess.detectWideStaffBandFallback`.
    """
    h, w = gray.shape
    if detected_box_count > 0 or w * WIDE_PAGE_RATIO_DEN <= h * WIDE_PAGE_RATIO_NUM:
        return None
    row_ink = (gray < _ink_threshold(gray)).sum(axis=1)
    max_row = int(row_ink.max())
    min_row = max(1, w * 25 // 100)
    cluster_gap = max(4, h * 12 // 100)

    clusters: List[List[int]] = []  # [première, dernière, effectif]
    for y in range(h):
        if row_ink[y] < min_row or int(row_ink[y]) * 10 < max_row * 4:
            continue
        if clusters and y - clusters[-1][1] <= cluster_gap:
            clusters[-1][1] = y
            clusters[-1][2] += 1
        else:
            clusters.append([y, y, 1])
    if not clusters:
        return None
    best = clusters[0]
    for c in clusters:
        if c[2] > best[2]:
            best = c
    first, last = best[0], best[1]
    if last - first < max(8, h // 10):
        return None
    pad = max(4, (last - first) * 6 // 10)
    mid = w // 2
    return expand_box_by_ink_profile(gray, mid, max(0, first - pad), mid + 1, min(h, last + 1 + pad))


def deskew_staff_crop(crop: np.ndarray) -> Tuple[np.ndarray, float]:
    """Estime l'inclinaison (-4° à +4°, pas de 0,5°) par variance de la projection horizontale puis redresse (bilinéaire).

    Aligné sur `OmrImagePreprocess.deskewStaffCrop` ; l'angle 0 est gardé sauf gain de variance de plus de 1 %.
    """
    img = Image.fromarray(crop)

    def projection_variance(arr: np.ndarray) -> float:
        return float((255.0 - arr.astype(np.float64)).sum(axis=1).var())

    base_var = projection_variance(crop)
    best_var, best_angle, best_arr = base_var, 0.0, crop
    steps = int(round(DESKEW_MAX_DEG / DESKEW_STEP_DEG))
    for k in range(1, steps + 1):
        for sign in (1, -1):
            angle = sign * k * DESKEW_STEP_DEG
            rotated = np.asarray(img.rotate(angle, resample=Image.BILINEAR, fillcolor=255), dtype=np.uint8)
            var = projection_variance(rotated)
            if var > best_var and var > base_var * 1.01:
                best_var, best_angle, best_arr = var, angle, rotated
    return best_arr, best_angle


def run_full_page_inference(
    image_path: Path,
    det_sess: ort.InferenceSession,
    crnn_sess: ort.InferenceSession,
    conf_thresh: float = 0.35,
) -> Tuple[Dict[str, object], Image.Image]:
    """Détecte les portées sur `image_path`, lit chaque portée au CRNN et produit un aperçu annoté."""
    raw_img = Image.open(image_path)
    if raw_img.mode in ("RGBA", "LA") or "transparency" in raw_img.info:
        rgba = raw_img.convert("RGBA")
        white = Image.new("RGBA", rgba.size, (255, 255, 255, 255))
        gray_img = Image.alpha_composite(white, rgba).convert("L")
    else:
        gray_img = raw_img.convert("L")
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

    # Boîtes en pixels de l'image d'origine : (x0, y0, x1, y1, score, repli)
    px_boxes: List[Tuple[int, int, int, int, float, bool]] = []
    for cx, cy, bw, bh, score in boxes:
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
        # La boîte du détecteur est tronquée horizontalement : on rejoint les vrais bords de la portée
        x0, y0, x1, y1 = expand_box_by_ink_profile(arr, x0, y0, x1, y1)
        px_boxes.append((x0, y0, x1, y1, float(score), False))

    if not boxes:
        band = detect_wide_staff_band_fallback(arr, detected_box_count=0)
        if band is not None and band[2] - band[0] >= 24 and band[3] - band[1] >= 12:
            px_boxes.append((*band, 0.0, True))

    for idx, (x0, y0, x1, y1, score, fallback) in enumerate(px_boxes):
        crop, deskew_deg = deskew_staff_crop(arr[y0:y1, x0:x1])
        norm_staff = normalize_staff_image(crop)
        crnn_in = norm_staff[None, None, :, :]
        logits = crnn_sess.run(["logits"], {"staff_image": crnn_in})[0][0]
        tokens = ctc_beam_search_decode(logits)
        decoded = decode_tokens_to_score(tokens)
        notes_preview = [sig[1] for sig in decoded.event_signatures()[:12]]

        draw.rectangle([x0, y0, x1, y1], outline=(210, 40, 40), width=3)
        draw.text((x0 + 4, max(0, y0 - 14)), f"#{idx+1} ({score:.2f}) {' '.join(notes_preview[:6])}", fill=(210, 40, 40))

        staff_results.append({
            "staff_index": idx + 1,
            "score": round(score, 3),
            "bbox_px": [x0, y0, x1, y1],
            "fallback_wide_band": fallback,
            "deskew_deg": deskew_deg,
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
