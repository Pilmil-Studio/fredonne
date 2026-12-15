"""Rendu synthétique de portées MusicXML (Verovio) et dégradations photographiques."""

import io
import math
import os
import random
import re
import shutil
import subprocess
import tempfile
from typing import List, Optional, Sequence, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont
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

# Part des échantillons rendus par LilyPond (second graveur) quand il est installé.
LILYPOND_PROB = 0.27
# Part des échantillons recevant des distracteurs typographiques hors portée.
DISTRACTOR_PROB = 0.30
LILYPOND_TIMEOUT_S = 60
_LYRIC_SYLLABLES: Tuple[str, ...] = (
    "la", "lu", "mi", "do", "ré", "sol", "ve", "na", "ne", "ci", "ma", "lo", "ter", "ra", "ni", "pour",
)
_DYNAMICS: Tuple[str, ...] = ("p", "mf", "f", "mp", "pp", "ff")


def _get_toolkit() -> "verovio.toolkit":
    global _TOOLKIT
    if _TOOLKIT is None:
        _TOOLKIT = verovio.toolkit()
    return _TOOLKIT


def render_musicxml_to_grayscale(
    musicxml: str,
    rng: random.Random,
    font_name: Optional[str] = None,
    use_lilypond: bool = False,
) -> np.ndarray:
    """
    Rend une portée MusicXML sur une seule ligne et renvoie un tableau uint8 (H, W).

    Verovio par défaut ; avec `use_lilypond=True`, tente LilyPond d'abord et retombe
    silencieusement sur Verovio en cas d'absence ou d'erreur.
    """
    if use_lilypond:
        arr_ly = render_musicxml_lilypond(musicxml, rng)
        if arr_ly is not None:
            return arr_ly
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


def lilypond_available() -> bool:
    """Vrai si `lilypond` et `musicxml2ly` sont dans le PATH."""
    return shutil.which("lilypond") is not None and shutil.which("musicxml2ly") is not None


def _prepare_lilypond_source(ly_source: str, staff_size: float) -> str:
    """Force une seule ligne sans marge ni titre ; le bloc est inséré après `\\version`."""
    block = (
        "\\paper {\n"
        "  indent = 0\\mm\n"
        "  page-breaking = #ly:one-line-breaking\n"
        "  oddHeaderMarkup = ##f\n  evenHeaderMarkup = ##f\n"
        "  oddFooterMarkup = ##f\n  evenFooterMarkup = ##f\n"
        "}\n"
        f"#(set-global-staff-size {staff_size:.1f})\n"
    )
    m = re.search(r"^\\version\s+\"[^\"]*\"\s*$", ly_source, flags=re.MULTILINE)
    if m is None:
        return block + ly_source
    return ly_source[:m.end()] + "\n" + block + ly_source[m.end():]


def render_musicxml_lilypond(musicxml: str, rng: random.Random) -> Optional[np.ndarray]:
    """
    Rend la portée via `musicxml2ly` + `lilypond --png` et renvoie un uint8 (H, W) recadré,
    ou None si LilyPond est absent, échoue, dépasse le délai ou produit une image vide.
    """
    if not lilypond_available():
        return None
    staff_size = rng.uniform(18.0, 26.0)
    resolution = rng.choice((110, 130, 150))
    try:
        with tempfile.TemporaryDirectory(prefix="omr_ly_") as tmp:
            xml_path = os.path.join(tmp, "in.musicxml")
            ly_path = os.path.join(tmp, "in.ly")
            with open(xml_path, "w", encoding="utf-8") as fh:
                fh.write(musicxml)
            run_kw = dict(cwd=tmp, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=LILYPOND_TIMEOUT_S, check=True)
            subprocess.run(["musicxml2ly", "-o", ly_path, xml_path], **run_kw)
            with open(ly_path, "r", encoding="utf-8") as fh:
                ly_source = fh.read()
            with open(ly_path, "w", encoding="utf-8") as fh:
                fh.write(_prepare_lilypond_source(ly_source, staff_size))
            out_base = os.path.join(tmp, "out")
            subprocess.run(
                ["lilypond", "--png", f"-dresolution={resolution}", "-dno-point-and-click", "-o", out_base, ly_path],
                **run_kw,
            )
            png_path = out_base + ".png"
            if not os.path.exists(png_path):
                return None
            rgba = Image.open(png_path).convert("RGBA")
            white = Image.new("RGBA", rgba.size, (255, 255, 255, 255))
            img = Image.alpha_composite(white, rgba).convert("L")
        arr = np.asarray(img, dtype=np.uint8)
        if not np.any(arr < 200):
            return None
        return crop_ink_bbox(arr, rng)
    except Exception:
        return None


def _load_text_font(size: int, bold_italic: bool = False) -> "ImageFont.ImageFont":
    names = ("DejaVuSerif-BoldItalic.ttf", "DejaVuSans-BoldOblique.ttf") if bold_italic else ("DejaVuSerif.ttf", "DejaVuSans.ttf")
    for name in names:
        try:
            return ImageFont.truetype(name, size)
        except Exception:
            continue
    try:
        return ImageFont.load_default(size=size)  # type: ignore[call-arg]
    except Exception:
        return ImageFont.load_default()


def _staff_geometry(arr: np.ndarray) -> Tuple[int, int, int, int]:
    """Renvoie (haut_ligne, bas_ligne, haut_encre, bas_encre) ; les lignes de portée sont les rangées très encrées."""
    dark = arr < 160
    ys = np.where(dark.any(axis=1))[0]
    if len(ys) == 0:
        return 0, arr.shape[0] - 1, 0, arr.shape[0] - 1
    ink_top, ink_bot = int(ys.min()), int(ys.max())
    frac = dark.mean(axis=1)
    rows = np.where(frac >= max(0.35 * float(frac.max()), 0.05))[0]
    if len(rows) < 2:
        return ink_top, ink_bot, ink_top, ink_bot
    return int(rows.min()), int(rows.max()), ink_top, ink_bot


def add_typographic_distractors(arr: np.ndarray, rng: random.Random) -> np.ndarray:
    """
    Ajoute hors portée des éléments typographiques que le modèle doit ignorer :
    paroles factices sous la portée, nuance ou numéro de mesure discret au-dessus.
    L'image est agrandie en blanc si la place manque ; la portée elle-même n'est pas modifiée.
    """
    line_top, line_bot, ink_top, ink_bot = _staff_geometry(arr)
    space = max((line_bot - line_top) / 4.0, 4.0)
    h, w = arr.shape
    want_lyrics = rng.random() < 0.55
    want_above = rng.random() < 0.6 or not want_lyrics
    font_px = max(8, int(round(space * rng.uniform(1.3, 1.9))))
    font = _load_text_font(font_px)
    dyn_font = _load_text_font(font_px + 2, bold_italic=True)
    pad = int(font_px * 2.2)
    top_pad = pad if want_above else 0
    bot_pad = pad + int(space * 2) if want_lyrics else 0
    if top_pad == 0 and bot_pad == 0:
        return arr
    canvas = Image.new("L", (w, h + top_pad + bot_pad), 255)
    canvas.paste(Image.fromarray(arr, mode="L"), (0, top_pad))
    draw = ImageDraw.Draw(canvas)
    ink = rng.randint(15, 90)

    if want_above:
        label_gap = int(0.3 * space)
        if rng.random() < 0.5:
            text, txt_font, x = str(rng.randint(2, 48)), font, rng.randint(2, 12)
        else:
            text, txt_font = rng.choice(_DYNAMICS), dyn_font
            x = rng.randint(max(8, w // 10), max(9, w // 2))
        bb = draw.textbbox((0, 0), text, font=txt_font)
        y = max(0, top_pad + min(line_top, ink_top) - label_gap - bb[3])
        draw.text((x, y), text, fill=ink, font=txt_font)

    if want_lyrics:
        y = int(top_pad + max(line_bot + 1.6 * space, ink_bot + 0.4 * space))
        x = rng.randint(6, max(7, w // 8))
        while x < w - font_px * 2:
            syl = rng.choice(_LYRIC_SYLLABLES)
            if rng.random() < 0.3:
                syl += "-"
            draw.text((x, y), syl, fill=ink, font=font)
            x += int(font_px * rng.uniform(2.2, 5.5))
    return np.asarray(canvas, dtype=np.uint8)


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


def _perspective_coeffs(
    src_pts: Sequence[Tuple[float, float]],
    dst_pts: Sequence[Tuple[float, float]],
) -> Tuple[float, ...]:
    """Calcule les 8 coefficients PIL Image.Transform.PERSPECTIVE (dst -> src)."""
    matrix: List[List[float]] = []
    rhs: List[float] = []
    for (x, y), (u, v) in zip(dst_pts, src_pts):
        matrix.append([x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y])
        rhs.append(u)
        matrix.append([0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y])
        rhs.append(v)
    coeffs = np.linalg.solve(np.asarray(matrix, dtype=np.float64), np.asarray(rhs, dtype=np.float64))
    return tuple(float(c) for c in coeffs)


def augment_photo(arr: np.ndarray, rng: random.Random, distractor_prob: float = DISTRACTOR_PROB) -> np.ndarray:
    """Simule les défauts d'une photo prise sur téléphone (perspective, ombres, parasites, flou, grain, JPEG)."""
    # 0. Distracteurs typographiques hors portée (paroles, nuance, numéro de mesure), avant la perspective
    if distractor_prob > 0 and rng.random() < distractor_prob:
        arr = add_typographic_distractors(arr, rng)
    img = Image.fromarray(arr, mode="L")

    # 1. Légère variation d'épaisseur d'encre (impression grasse sans effacer les lignes fines de portée)
    if rng.random() < 0.25:
        img = img.filter(ImageFilter.MinFilter(3))

    # 1b. Parasites légers hors portée (bord d'une portée voisine ou numéro de page en haut/bas)
    if rng.random() < 0.25:
        draw = ImageDraw.Draw(img)
        w, h = img.size
        if rng.random() < 0.5:
            y_edge = rng.randint(1, 5)
            draw.line([(0, y_edge), (w, y_edge)], fill=rng.randint(120, 190), width=1)
        else:
            y_edge = max(0, h - rng.randint(2, 6))
            draw.line([(0, y_edge), (w, y_edge)], fill=rng.randint(120, 190), width=1)

    # 2. Rotation légère et homographie projective 4 points (téléphone incliné)
    w, h = img.size
    angle = rng.uniform(-2.4, 2.4)
    rad = math.radians(angle)
    cos_a, sin_a = math.cos(rad), math.sin(rad)
    cx, cy = w / 2.0, h / 2.0
    dx_max = w * 0.015
    dy_max = h * 0.045
    src_corners = [(0.0, 0.0), (float(w), 0.0), (float(w), float(h)), (0.0, float(h))]
    dst_corners: List[Tuple[float, float]] = []
    for sx, sy in src_corners:
        rx = (sx - cx) * cos_a - (sy - cy) * sin_a + cx + rng.uniform(-dx_max, dx_max)
        ry = (sx - cx) * sin_a + (sy - cy) * cos_a + cy + rng.uniform(-dy_max, dy_max)
        dst_corners.append((rx, ry))
    coeffs = _perspective_coeffs(src_corners, dst_corners)
    img = img.transform((w, h), Image.Transform.PERSPECTIVE, coeffs, resample=Image.Resampling.BILINEAR, fillcolor=255)

    # 3. Flou optique léger
    if rng.random() < 0.6:
        img = img.filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.2, 0.95)))

    out = np.asarray(img, dtype=np.float32)

    # 4. Papier teinté / contraste réel et gradient d'éclairage / ombre locale (pli ou main)
    bg_level = rng.uniform(200.0, 250.0)
    ink_level = rng.uniform(10.0, 68.0)
    norm_ink = (255.0 - out) / 255.0  # 0 sur papier, 1 sur encre noire
    out = bg_level - norm_ink * (bg_level - ink_level)

    if rng.random() < 0.85:
        gx = np.linspace(rng.uniform(-32.0, 32.0), rng.uniform(-32.0, 32.0), out.shape[1], dtype=np.float32)
        gy = np.linspace(rng.uniform(-22.0, 22.0), rng.uniform(-22.0, 22.0), out.shape[0], dtype=np.float32)
        out = out + gx[None, :] + gy[:, None]

    if rng.random() < 0.35:
        # Ombre portée douce (pli central d'un cahier ou ombre de la main)
        xs = np.linspace(0.0, 1.0, out.shape[1], dtype=np.float32)[None, :]
        center = rng.uniform(0.15, 0.85)
        sigma = rng.uniform(0.08, 0.22)
        depth = rng.uniform(18.0, 48.0)
        out = out - depth * np.exp(-0.5 * ((xs - center) / sigma) ** 2)

    if rng.random() < 0.18:
        # Léger effet moiré (photo prise sur écran)
        xs = np.arange(out.shape[1], dtype=np.float32)[None, :]
        ys = np.arange(out.shape[0], dtype=np.float32)[:, None]
        freq = rng.uniform(0.35, 0.85)
        amp = rng.uniform(3.0, 8.0)
        out = out + amp * np.sin(freq * (xs + 0.3 * ys))

    # 5. Bruit capteur / grain du papier
    noise_std = rng.uniform(2.0, 11.5)
    np_rng = np.random.default_rng(rng.randint(0, 2**31 - 1))
    out = out + np_rng.normal(0.0, noise_std, size=out.shape).astype(np.float32)
    out = np.clip(out, 0, 255).astype(np.uint8)

    # 6. Compression JPEG simulée
    if rng.random() < 0.7:
        buf = io.BytesIO()
        Image.fromarray(out, mode="L").save(buf, format="JPEG", quality=rng.randint(45, 92))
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
    use_lilypond: Optional[bool] = None,
) -> np.ndarray:
    """
    Pipeline complet MusicXML -> image normalisée (H=128, W) float32 dans [0, 1].

    `use_lilypond` : True force l'essai LilyPond, False l'interdit ; None (défaut) l'active
    sur ~27 % des échantillons en mode `augment` si LilyPond est installé.
    Le tirage utilise un générateur séparé : le flux `rng` de Verovio/augmentation reste inchangé.
    """
    rng = random.Random(seed)
    if use_lilypond is None:
        use_lilypond = augment and lilypond_available() and random.Random(seed * 7919 + 13).random() < LILYPOND_PROB
    raw = render_musicxml_to_grayscale(musicxml, rng, use_lilypond=bool(use_lilypond))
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
