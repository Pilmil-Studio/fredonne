"""Générateur synthétique de pages complètes multi-portées avec boîtes englobantes exactes."""

import io
import math
import random
from typing import Dict, List, Optional, Sequence, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from render_synth import _perspective_coeffs, render_musicxml_to_grayscale
from score_generator import generate_synthetic_score

PAGE_INPUT_SIZE = 640


def _transform_point(coeffs: Tuple[float, ...], x: float, y: float) -> Tuple[float, float]:
    """Applique la transformation inverse (src -> dst non triviale via résolution 2x2) ou forward."""
    # Note: PIL PERSPECTIVE utilise coeffs (dst -> src) : u = (a*x + b*y + c) / (g*x + h*y + 1).
    # Pour transformer les boîtes, on calcule directement l'homographie forward src -> dst.
    a, b, c, d, e, f, g, h = coeffs
    denom = g * x + h * y + 1.0
    if abs(denom) < 1e-8:
        return x, y
    return (a * x + b * y + c) / denom, (d * x + e * y + f) / denom


def letterbox_page(
    arr: np.ndarray,
    target_size: int = PAGE_INPUT_SIZE,
) -> Tuple[np.ndarray, float, int, int]:
    """
    Redimensionne une page en niveaux de gris vers `(target_size, target_size)` en gardant le ratio.

    Retourne `(canvas_u8, scale, pad_x, pad_y)`.
    """
    h, w = arr.shape
    scale = min(target_size / max(w, 1), target_size / max(h, 1))
    new_w = max(1, int(round(w * scale)))
    new_h = max(1, int(round(h * scale)))
    resized = Image.fromarray(arr, mode="L").resize((new_w, new_h), Image.Resampling.BILINEAR)
    pad_x = (target_size - new_w) // 2
    pad_y = (target_size - new_h) // 2
    canvas = np.full((target_size, target_size), 245, dtype=np.uint8)
    canvas[pad_y:pad_y + new_h, pad_x:pad_x + new_w] = np.asarray(resized, dtype=np.uint8)
    return canvas, scale, pad_x, pad_y


def generate_full_page_sample(
    seed: int,
    openscore_fragments: Optional[Sequence[Tuple[str, List[str], Dict[str, object]]]] = None,
    augment: bool = True,
    target_size: int = PAGE_INPUT_SIZE,
) -> Tuple[np.ndarray, List[Tuple[float, float, float, float]]]:
    """
    Génère une page complète `(1, target_size, target_size)` float32 dans `[0, 1]`
    et ses boîtes normalisées `(cx, cy, w, h)` dans `[0, 1]`, triées de haut en bas.
    """
    rng = random.Random(seed)
    page_w = rng.randint(820, 1180)
    if rng.random() < 0.28:
        page_h = int(round(page_w * rng.uniform(0.35, 0.85)))
        num_staves = rng.randint(1, 4)
    else:
        page_h = int(round(page_w * rng.uniform(1.15, 1.48)))  # Format A4 / Letter / cahier
        num_staves = rng.randint(3, 8)

    page = Image.new("L", (page_w, page_h), 255)
    draw = ImageDraw.Draw(page)

    margin_x = int(page_w * rng.uniform(0.05, 0.11))
    usable_w = page_w - 2 * margin_x
    cursor_y = int(page_h * rng.uniform(0.04, 0.10))

    # Titre / numéro de page optionnels (comme une vraie partition)
    if rng.random() < 0.75:
        title_y = max(8, cursor_y - rng.randint(18, 36))
        draw.text((page_w // 2 - 40, title_y), f"Piece {rng.randint(1, 99)}", fill=rng.randint(20, 70))
        cursor_y += rng.randint(12, 28)
    if rng.random() < 0.5:
        draw.text((page_w - margin_x - 20, rng.randint(8, 22)), str(rng.randint(1, 48)), fill=rng.randint(40, 100))

    raw_boxes: List[Tuple[float, float, float, float]] = []
    frags = list(openscore_fragments) if openscore_fragments else []

    for s_idx in range(num_staves):
        if frags and rng.random() < 0.5:
            xml_str, _, _ = rng.choice(frags)
        else:
            xml_str, _, _ = generate_synthetic_score(
                seed=seed * 31 + s_idx + 1,
                min_measures=3,
                max_measures=5,
            )

        staff_arr = render_musicxml_to_grayscale(xml_str, rng)
        sh, sw = staff_arr.shape
        # Adapte la largeur de la portée à la largeur utile de la page (ou un peu moins pour la dernière ligne)
        width_ratio = rng.uniform(0.55, 0.98) if s_idx == num_staves - 1 else rng.uniform(0.92, 1.0)
        target_sw = max(120, int(round(usable_w * width_ratio)))
        target_sh = max(28, int(round(sh * (target_sw / max(sw, 1)))))

        gap = int(target_sh * rng.uniform(0.45, 1.05))
        if cursor_y + target_sh + int(page_h * 0.04) > page_h:
            break

        staff_img = Image.fromarray(staff_arr, mode="L").resize((target_sw, target_sh), Image.Resampling.BILINEAR)
        paste_x = margin_x + rng.randint(-4, 4)
        paste_y = cursor_y
        page.paste(staff_img, (paste_x, paste_y))
        raw_boxes.append((float(paste_x), float(paste_y), float(paste_x + target_sw), float(paste_y + target_sh)))
        cursor_y += target_sh + gap

    # Dégradations photographiques de page entière + transformation des boîtes
    if augment:
        angle = rng.uniform(-4.5, 4.5)
        rad = math.radians(angle)
        cos_a, sin_a = math.cos(rad), math.sin(rad)
        cx, cy = page_w / 2.0, page_h / 2.0
        dx_max = page_w * 0.035
        dy_max = page_h * 0.035
        src_corners = [(0.0, 0.0), (float(page_w), 0.0), (float(page_w), float(page_h)), (0.0, float(page_h))]
        dst_corners: List[Tuple[float, float]] = []
        for sx, sy in src_corners:
            rx = (sx - cx) * cos_a - (sy - cy) * sin_a + cx + rng.uniform(-dx_max, dx_max)
            ry = (sx - cx) * sin_a + (sy - cy) * cos_a + cy + rng.uniform(-dy_max, dy_max)
            dst_corners.append((rx, ry))

        # PIL attend coeffs (dst -> src), donc on passe (src_corners, dst_corners) à _perspective_coeffs
        inv_coeffs = _perspective_coeffs(src_corners, dst_corners)
        fwd_coeffs = _perspective_coeffs(dst_corners, src_corners)
        page = page.transform(
            (page_w, page_h),
            Image.Transform.PERSPECTIVE,
            inv_coeffs,
            resample=Image.Resampling.BILINEAR,
            fillcolor=255,
        )

        warped_boxes: List[Tuple[float, float, float, float]] = []
        for x0, y0, x1, y1 in raw_boxes:
            pts = [
                _transform_point(fwd_coeffs, x0, y0),
                _transform_point(fwd_coeffs, x1, y0),
                _transform_point(fwd_coeffs, x1, y1),
                _transform_point(fwd_coeffs, x0, y1),
            ]
            nx0 = max(0.0, min(p[0] for p in pts))
            ny0 = max(0.0, min(p[1] for p in pts))
            nx1 = min(float(page_w), max(p[0] for p in pts))
            ny1 = min(float(page_h), max(p[1] for p in pts))
            if nx1 - nx0 > 20.0 and ny1 - ny0 > 10.0:
                warped_boxes.append((nx0, ny0, nx1, ny1))
        raw_boxes = warped_boxes

        if rng.random() < 0.55:
            page = page.filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.2, 0.9)))

    arr = np.asarray(page, dtype=np.float32)
    if augment:
        bg_level = rng.uniform(195.0, 248.0)
        ink_level = rng.uniform(12.0, 72.0)
        norm_ink = (255.0 - arr) / 255.0
        arr = bg_level - norm_ink * (bg_level - ink_level)
        if rng.random() < 0.85:
            gx = np.linspace(rng.uniform(-35.0, 35.0), rng.uniform(-35.0, 35.0), page_w, dtype=np.float32)
            gy = np.linspace(rng.uniform(-30.0, 30.0), rng.uniform(-30.0, 30.0), page_h, dtype=np.float32)
            arr = arr + gx[None, :] + gy[:, None]
        if rng.random() < 0.4:
            xs = np.linspace(0.0, 1.0, page_w, dtype=np.float32)[None, :]
            center = rng.uniform(0.15, 0.85)
            sigma = rng.uniform(0.08, 0.25)
            depth = rng.uniform(18.0, 50.0)
            arr = arr - depth * np.exp(-0.5 * ((xs - center) / sigma) ** 2)
        np_rng = np.random.default_rng(rng.randint(0, 2**31 - 1))
        arr = arr + np_rng.normal(0.0, rng.uniform(2.0, 10.0), size=arr.shape).astype(np.float32)

    arr_u8 = np.clip(arr, 0, 255).astype(np.uint8)
    if augment and rng.random() < 0.7:
        buf = io.BytesIO()
        Image.fromarray(arr_u8, mode="L").save(buf, format="JPEG", quality=rng.randint(48, 92))
        buf.seek(0)
        arr_u8 = np.asarray(Image.open(buf).convert("L"), dtype=np.uint8)

    lb_u8, scale, pad_x, pad_y = letterbox_page(arr_u8, target_size=target_size)

    # Normalise les boîtes dans le repère [0, 1] de l'image letterboxée (target_size x target_size)
    norm_boxes: List[Tuple[float, float, float, float]] = []
    for x0, y0, x1, y1 in raw_boxes:
        bx0 = (x0 * scale + pad_x) / target_size
        by0 = (y0 * scale + pad_y) / target_size
        bx1 = (x1 * scale + pad_x) / target_size
        by1 = (y1 * scale + pad_y) / target_size
        cx_n = max(0.0, min(1.0, (bx0 + bx1) * 0.5))
        cy_n = max(0.0, min(1.0, (by0 + by1) * 0.5))
        bw_n = max(0.01, min(1.0, bx1 - bx0))
        bh_n = max(0.01, min(1.0, by1 - by0))
        norm_boxes.append((cx_n, cy_n, bw_n, bh_n))

    norm_boxes.sort(key=lambda b: b[1])
    # Normalisation inverse [0=papier, 1=encre] cohérente avec normalize_staff_image
    gray = lb_u8.astype(np.float32) / 255.0
    bg = max(float(np.percentile(gray, 90)), 0.25)
    ink = np.clip((bg - gray) / bg, 0.0, 1.0).astype(np.float32)
    return ink, norm_boxes
