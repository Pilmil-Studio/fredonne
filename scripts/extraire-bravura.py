"""Extraire les tracés SMuFL avec fontTools depuis redist/otf/Bravura.otf."""
import hashlib
import sys
from pathlib import Path

from fontTools.pens.recordingPen import RecordingPen
from fontTools.ttLib import TTFont

# https://github.com/steinbergmedia/bravura
source = Path(sys.argv[1])
if hashlib.sha256(source.read_bytes()).hexdigest() != "cdf0f893ee1fdb64b7f6713d71ee0dcfc349c0ac01429a8e451b01a9e79f5f3b":
    raise ValueError("Vérifier la version de Bravura et sa licence avant mise à jour")
font = TTFont(source)
assert font["head"].unitsPerEm == 1000
symbols = dict(TREBLE=0xE050, TREBLE_8VB=0xE052, ALTO=0xE05C, BASS=0xE062,
               FLAT=0xE260, SHARP=0xE262, NATURAL=0xE261, DOUBLE_SHARP=0xE263,
               DOUBLE_FLAT=0xE264, WHOLE_REST=0xE4E3, HALF_REST=0xE4E4,
               QUARTER_REST=0xE4E5, EIGHTH_REST=0xE4E6, SIXTEENTH_REST=0xE4E7,
               THIRTY_SECOND_REST=0xE4E8)
lines = [
    "// Contours de Bravura, © Steinberg Media Technologies GmbH, SIL OFL 1.1.",
    "// Voir core/music/licenses/Bravura-OFL.txt et scripts/extraire-bravura.py.",
    "package fr.fredonne.core.music",
    "",
    "internal fun StaffOutline.trace(symbol: StaffSymbol) {",
    "    when (symbol) {",
]
for name, code in symbols.items():
    pen = RecordingPen()
    font.getGlyphSet()[font.getBestCmap()[code]].draw(pen)
    lines.append(f"        StaffSymbol.{name} -> {{")
    for op, points in pen.value:
        args = ", ".join(str(int(v)) for pt in points for v in pt)
        lines.append(f"            {op}({args})")
    lines.append("        }")
lines.extend(["    }", "}", ""])
root = Path(__file__).resolve().parents[1]
notice = (root / "core/music/licenses/Bravura-OFL.txt").read_text(encoding="utf-8")
lines.append('const val BRAVURA_LICENSE = """' + notice + '"""\n')
output = root / "core/music/src/main/kotlin/fr/fredonne/core/music/StaffContours.kt"
output.write_text("\n".join(lines), encoding="utf-8")
