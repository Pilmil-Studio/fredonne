"""Rendu synthétique de portées MusicXML (Verovio) et dégradations photographiques."""

import io
import math
import random
from typing import Optional, Sequence, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter
import verovio

try:
    import cairosvg  # type: ignore
except Exception:
    cairosvg = None

try:
    import resvg_py  # type: ignore
except Exception:
    resvg_py = None

TARGET_HEIGHT = 128
VEROVIO_FONTS: Tuple[str, ...] = ("Leipzig", "Bravura", "Gootville", "Petaluma")
_TOOLKIT: Optional["verovio.toolkit"] = None


def _get_toolkit() -> "verovio.toolkit":
    global _TOOLKIT
    if _TOOLKIT is None:
        _TOOLKIT = verovio.toolkit()
    return _TOOLKIT


def render_musicxml_to_grayscale(
    musicxml: str,
    rng: random.Random,
    font_name: Optional[str] = None,
) -> np.ndarray:
    """Rend une portée MusicXML sur une seule ligne via Verovio et renvoie un tableau uint8 (H, W)."""
    chosen_font = font_name or rng.choice(VEROVIO_FONTS)
    tk = _get_toolkit()
    tk.setOptions({
        "pageWidth": 4200,
        "pageHeight": 800,
        "breaks": "none",
        "adjustPageHeight": True,
        "scale": rng.randint(36, 46),
        "header": "none",
        "footer": "none",
        "font": chosen_font,
        "spacingLinear": round(rng.uniform(0.22, 0.34), 3),
        "spacingNonLinear": round(rng.uniform(0.55, 0.68), 3),
        "svgViewBox": True,
    })
    tk.loadData(musicxml)
    svg = tk.renderToSVG(1)
    scale = rng.uniform(1.4, 2.0)
    if cairosvg is not None:
        png_bytes = cairosvg.svg2png(
            bytestring=svg.encode("utf-8"),
            background_color="white",
            scale=scale,
        )
        img = Image.open(io.BytesIO(png_bytes)).convert("L")
    elif resvg_py is not None:
        png_bytes = resvg_py.svg_to_bytes(svg_string=svg)
        rgba = Image.open(io.BytesIO(png_bytes)).convert("RGBA")
        if abs(scale - 1.0) > 0.05:
            new_size = (max(1, int(round(rgba.width * scale))), max(1, int(round(rgba.height * scale))))
            rgba = rgba.resize(new_size, Image.Resampling.BILINEAR)
        white = Image.new("RGBA", rgba.size, (255, 255, 255, 255))
        img = Image.alpha_composite(white, rgba).convert("L")
    else:
        raise RuntimeError("Aucun moteur SVG->PNG disponible (cairosvg ou resvg_py requis).")
    arr = np.asarray(img, dtype=np.uint8)
    return crop_ink_bbox(arr, rng)


def crop_ink_bbox(arr: np.ndarray, rng: random.Random) -> np.ndarray:
    """Recadre autour de l'encre de la portée avec des marges aléatoires."""
    ys, xs = np.where(arr < 240)
    if len(ys) == 0 or len(xs) == 0:
        return arr
    h, w = arr.shape
    y0, y1 = int(ys.min()), int(ys.max()) + 1
    x0, x1 = int(xs.min()), int(xs.max()) + 1
    staff_h = max(y1 - y0, 20)
    pad_top = int(staff_h * rng.uniform(0.10, 0.28))
    pad_bot = int(staff_h * rng.uniform(0.10, 0.28))
    pad_left = rng.randint(12, 34)
    pad_right = rng.randint(12, 34)

    # Si l'image recadrée dépasse le cadre, on complète en blanc proprement.
    crop = arr[max(0, y0 - pad_top):min(h, y1 + pad_bot), max(0, x0 - pad_left):min(w, x1 + pad_right)]
    out_h = crop.shape[0] + max(0, pad_top - y0) + max(0, y1 + pad_bot - h)
    out_w = crop.shape[1] + max(0, pad_left - x0) + max(0, x1 + pad_right - w)
    canvas = np.full((out_h, out_w), 255, dtype=np.uint8)
    oy = max(0, pad_top - y0)
    ox = max(0, pad_left - x0)
    canvas[oy:oy + crop.shape[0], ox:ox + crop.shape[1]] = crop
    return canvas


def augment_photo(arr: np.ndarray, rng: random.Random) -> np.ndarray:
    """Simule les défauts d'une photo prise sur téléphone (inclinaison, ombres, flou, grain, JPEG)."""
    img = Image.fromarray(arr, mode="L")

    # 1. Légère variation d'épaisseur d'encre (impression grasse ou fine)
    if rng.random() < 0.35:
        img = img.filter(ImageFilter.MinFilter(3) if rng.random() < 0.5 else ImageFilter.MaxFilter(3))

    # 2. Rotation légère et léger cisaillement perspectif
    angle = rng.uniform(-2.2, 2.2)
    shear = rng.uniform(-0.025, 0.025)
    w, h = img.size
    rad = math.radians(angle)
    cos_a, sin_a = math.cos(rad), math.sin(rad)
    cx, cy = w / 2.0, h / 2.0
    # Matrice affine autour du centre
    a = cos_a
    b = sin_a + shear
    c = cx - a * cx - b * cy
    d = -sin_a
    e = cos_a
    f = cy - d * cx - e * cy
    img = img.transform((w, h), Image.Transform.AFFINE, (a, b, c, d, e, f), fillcolor=255)

    # 3. Flou optique léger
    if rng.random() < 0.6:
        img = img.filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.2, 0.95)))

    out = np.asarray(img, dtype=np.float32)

    # 4. Papier teinté / contraste réel et gradient d'éclairage / ombre
    bg_level = rng.uniform(205.0, 250.0)
    ink_level = rng.uniform(10.0, 65.0)
    norm_ink = (255.0 - out) / 255.0  # 0 sur papier, 1 sur encre noire
    out = bg_level - norm_ink * (bg_level - ink_level)

    if rng.random() < 0.85:
        gx = np.linspace(rng.uniform(-28.0, 28.0), rng.uniform(-28.0, 28.0), out.shape[1], dtype=np.float32)
        gy = np.linspace(rng.uniform(-18.0, 18.0), rng.uniform(-18.0, 18.0), out.shape[0], dtype=np.float32)
        out = out + gx[None, :] + gy[:, None]

    # 5. Bruit capteur / grain du papier
    noise_std = rng.uniform(2.0, 11.0)
    np_rng = np.random.default_rng(rng.randint(0, 2**31 - 1))
    out = out + np_rng.normal(0.0, noise_std, size=out.shape).astype(np.float32)
    out = np.clip(out, 0, 255).astype(np.uint8)

    # 6. Compression JPEG simulée
    if rng.random() < 0.7:
        buf = io.BytesIO()
        Image.fromarray(out, mode="L").save(buf, format="JPEG", quality=rng.randint(48, 92))
        buf.seek(0)
        out = np.asarray(Image.open(buf).convert("L"), dtype=np.uint8)

    return out


def normalize_staff_image(
    arr: np.ndarray,
    target_height: int = TARGET_HEIGHT,
    min_width: int = 128,
    stride: int = 4,
) -> np.ndarray:
    """
    Redimensionne à `target_height` en gardant le rapport d'aspect et inverse l'intensité
    (0 = papier, 1 = encre) pour qu'un remplissage à droite par 0 soit neutre.
    """
    h, w = arr.shape
    new_w = max(min_width, int(round(w * (target_height / max(h, 1)))))
    new_w = ((new_w + stride - 1) // stride) * stride
    resized = Image.fromarray(arr, mode="L").resize((new_w, target_height), Image.Resampling.BILINEAR)
    gray = np.asarray(resized, dtype=np.float32) / 255.0
    # Normalisation locale robuste aux ombres : ramène le fond clair vers 0 et l'encre vers 1.
    bg = float(np.percentile(gray, 90))
    bg = max(bg, 0.25)
    ink = np.clip((bg - gray) / bg, 0.0, 1.0)
    return ink.astype(np.float32)


def render_sample(
    musicxml: str,
    seed: int,
    augment: bool = True,
    min_width: int = 128,
) -> np.ndarray:
    """Pipeline complet MusicXML -> image normalisée (H=128, W) float32 dans [0, 1]."""
    rng = random.Random(seed)
    raw = render_musicxml_to_grayscale(musicxml, rng)
    if augment:
        raw = augment_photo(raw, rng)
    return normalize_staff_image(raw, target_height=TARGET_HEIGHT, min_width=min_width)


def batch_pad_images(images: Sequence[np.ndarray]) -> Tuple[np.ndarray, np.ndarray]:
    """Assemble des images (H, W_i) en un tenseur (B, 1, H, max_W) et leurs largeurs."""
    max_w = max(img.shape[1] for img in images)
    h = images[0].shape[0]
    batch = np.zeros((len(images), 1, h, max_w), dtype=np.float32)
    widths = np.zeros((len(images),), dtype=np.int64)
    for i, img in enumerate(images):
        w = img.shape[1]
        batch[i, 0, :, :w] = img
        widths[i] = w
    return batch, widths


def save_eval_contact_sheet(
    items: Sequence[Tuple[np.ndarray, str]],
    out_path: str,
) -> None:
    """Enregistre une planche-contact PNG des portées normalisées avec leur légende cible/prédiction."""
    if not items:
        return
    pad = 12
    caption_h = 34
    max_w = max(img.shape[1] for img, _ in items)
    row_h = TARGET_HEIGHT + caption_h + pad
    canvas_w = max_w + pad * 2
    canvas_h = len(items) * row_h + pad
    sheet = Image.new("RGB", (canvas_w, canvas_h), (250, 248, 244))
    draw = ImageDraw.Draw(sheet)

    for idx, (img_arr, caption) in enumerate(items):
        y = pad + idx * row_h
        # Reconvertit [0=papier, 1=encre] en niveaux de gris lisibles [255=papier, 0=encre]
        gray = np.clip((1.0 - img_arr) * 255.0, 0, 255).astype(np.uint8)
        pil_row = Image.fromarray(gray, mode="L").convert("RGB")
        sheet.paste(pil_row, (pad, y))
        draw.rectangle([pad, y, pad + img_arr.shape[1], y + TARGET_HEIGHT], outline=(210, 206, 198))
        draw.text((pad, y + TARGET_HEIGHT + 4), caption[:160], fill=(30, 29, 26))

    sheet.save(out_path)
