package fr.fredonne.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Couleurs de la charte (papier ivoire, encre anthracite, sauge, terre cuite) en clair et en sombre.
 * `dark` est un état Compose : le lire dans un dessin ou une composition suffit à les redessiner au changement.
 */
object FredonnePalette {
    var dark by mutableStateOf(false)

    val paper: Color get() = if (dark) Color(0xFF1C1B18) else Color(0xFFFAF8F4)
    val paperTint: Color get() = if (dark) Color(0xFF161513) else Color(0xFFF3EFE6)
    val card: Color get() = if (dark) Color(0xFF262420) else Color(0xFFFFFFFF)
    val surfaceVariant: Color get() = if (dark) Color(0xFF34312B) else Color(0xFFEEECE6)
    val ink: Color get() = if (dark) Color(0xFFECE8DD) else Color(0xFF1E1D1A)
    val muted: Color get() = if (dark) Color(0xFFB0AB9F) else Color(0xFF6B675E)
    val sage: Color get() = if (dark) Color(0xFF8DC2AE) else Color(0xFF285D4D)
    val onSage: Color get() = if (dark) Color(0xFF10231C) else Color(0xFFFFFFFF)
    val warnRed: Color get() = if (dark) Color(0xFFE58A8A) else Color(0xFFB33A3A)
    val warnAmber: Color get() = if (dark) Color(0xFFE0A24F) else Color(0xFFB87018)
    val cursorTeal: Color get() = if (dark) Color(0xFF6CB6D4) else Color(0xFF1F6E8C)

    /** Filet discret (cartes, temps inactifs). */
    val border: Color get() = if (dark) Color(0xFF3F3C35) else Color(0xFFE0DDD5)
    /** Contour d'un contrôle ou d'un champ. */
    val borderStrong: Color get() = if (dark) Color(0xFF7A7569) else Color(0xFFD5D1C7)
    val divider: Color get() = if (dark) Color(0xFF34312B) else Color(0xFFECE9E2)

    /** Clavier : touches blanches grisées en sombre pour ne pas éblouir. */
    val whiteKey: List<Color>
        get() = if (dark) listOf(Color(0xFFBDB9AE), Color(0xFFCBC7BC), Color(0xFFB5B1A6))
        else listOf(Color(0xFFF6F4EE), Color(0xFFFFFFFF), Color(0xFFEDEAE2))
    val whiteKeyPressed: List<Color>
        get() = if (dark) listOf(Color(0xFF9C988D), Color(0xFF908C81), Color(0xFF989489))
        else listOf(Color(0xFFDCD8CC), Color(0xFFD0CCBF), Color(0xFFD8D4C8))
    val blackKey: List<Color> get() = listOf(Color(0xFF34322D), Color(0xFF1A1916))
    val blackKeyPressed: List<Color> get() = listOf(Color(0xFF5A564D), Color(0xFF3A3832))
    val keyBorder: Color get() = if (dark) Color(0xFF8F8B80) else Color(0xFFD8D5CC)
}
