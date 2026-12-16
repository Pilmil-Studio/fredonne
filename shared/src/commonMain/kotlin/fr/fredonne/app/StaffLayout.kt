package fr.fredonne.app

/** Place réservée au-dessus et en dessous des cinq lignes d'une portée (numéros, notes hautes, paroles, avertissements). */
internal data class StaffBand(val above: Float, val below: Float)

/** Largeur d'une mesure : le max des deux voix, pour que les barres de mesure coïncident. */
internal fun commonMeasureWidth(upper: Float, lower: Float?): Float =
    if (lower == null) upper else maxOf(upper, lower)

/** Hauteur d'un système : une seule portée sans voix 2, deux portées empilées avec. */
internal fun systemHeight(lineSpacing: Float, upper: StaffBand, lower: StaffBand?): Float {
    val upperHeight = upper.above + lineSpacing * 4f + upper.below
    return if (lower == null) upperHeight else upperHeight + lower.above + lineSpacing * 4f + lower.below
}

/** Distance entre le haut d'un système et le haut du bloc de la portée de la voix 2. */
internal fun lowerBlockOffset(lineSpacing: Float, upper: StaffBand): Float =
    upper.above + lineSpacing * 4f + upper.below
