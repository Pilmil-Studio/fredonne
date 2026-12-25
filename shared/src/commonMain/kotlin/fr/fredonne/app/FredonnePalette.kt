package fr.fredonne.app

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

internal val LocalFredonnePalette = staticCompositionLocalOf { FredonnePalette(dark = false) }

@Immutable
internal data class FredonnePalette(
    val dark: Boolean,
    val nocturnal: Boolean = false,
) {
    val paper: Color
        get() = when {
            nocturnal -> Color(0xFF0D0D0C)
            dark -> Color(0xFF1C1B18)
            else -> Color(0xFFFAF8F4)
        }
    val paperTint: Color
        get() = when {
            nocturnal -> Color(0xFF141412)
            dark -> Color(0xFF161513)
            else -> Color(0xFFF3EFE6)
        }
    val card: Color
        get() = when {
            nocturnal -> Color(0xFF161614)
            dark -> Color(0xFF262420)
            else -> Color(0xFFFFFFFF)
        }
    val surfaceVariant: Color
        get() = when {
            nocturnal -> Color(0xFF23221F)
            dark -> Color(0xFF34312B)
            else -> Color(0xFFEEECE6)
        }
    val ink: Color
        get() = when {
            nocturnal -> Color(0xFFEAE3D2)
            dark -> Color(0xFFECE8DD)
            else -> Color(0xFF1E1D1A)
        }
    val muted: Color
        get() = when {
            nocturnal -> Color(0xFFABA596)
            dark -> Color(0xFFB4AFA3)
            else -> Color(0xFF5D5950)
        }
    val sage: Color
        get() = when {
            nocturnal -> Color(0xFF8DC2AE)
            dark -> Color(0xFF8DC2AE)
            else -> Color(0xFF285D4D)
        }
    val sageContainer: Color
        get() = when {
            nocturnal -> Color(0xFF1D332B)
            dark -> Color(0xFF213A31)
            else -> Color(0xFFDCEAE4)
        }
    val onSageContainer: Color
        get() = when {
            nocturnal -> Color(0xFFCDE9DD)
            dark -> Color(0xFFCBE7DB)
            else -> Color(0xFF133328)
        }
    val onSage: Color
        get() = when {
            nocturnal -> Color(0xFF0B1B15)
            dark -> Color(0xFF10231C)
            else -> Color(0xFFFFFFFF)
        }
    val amberAccent: Color
        get() = when {
            nocturnal -> Color(0xFFF5B041)
            dark -> Color(0xFFF5B041)
            else -> Color(0xFF9A4E04)
        }
    val amberContainer: Color
        get() = when {
            nocturnal -> Color(0xFF3B280D)
            dark -> Color(0xFF3F2B11)
            else -> Color(0xFFFAE8CE)
        }
    val onAmberContainer: Color
        get() = when {
            nocturnal -> Color(0xFFFBE0B8)
            dark -> Color(0xFFFBE0B8)
            else -> Color(0xFF472503)
        }
    val onAmber: Color
        get() = when {
            nocturnal -> Color(0xFF2B1700)
            dark -> Color(0xFF2B1700)
            else -> Color(0xFFFFFFFF)
        }
    val warnRed: Color
        get() = when {
            nocturnal -> Color(0xFFED9696)
            dark -> Color(0xFFEA9292)
            else -> Color(0xFFB33A3A)
        }
    val warnRedContainer: Color
        get() = when {
            nocturnal -> Color(0xFF421C1C)
            dark -> Color(0xFF441E1E)
            else -> Color(0xFFF8DFDF)
        }
    val onWarnRedContainer: Color
        get() = when {
            nocturnal -> Color(0xFFFCDADA)
            dark -> Color(0xFFFBD9D9)
            else -> Color(0xFF5A1616)
        }
    val warnAmber: Color
        get() = when {
            nocturnal -> Color(0xFFE3A752)
            dark -> Color(0xFFE0A24F)
            else -> Color(0xFF8F510B)
        }
    /** Indice doux de note hors gamme (jamais rouge, façon soulignement de correcteur). */
    val scaleHint: Color
        get() = when {
            nocturnal -> Color(0xFF8CB4DF)
            dark -> Color(0xFF8CB4DF)
            else -> Color(0xFF35557A)
        }
    val scaleHintContainer: Color
        get() = when {
            nocturnal -> Color(0xFF1A293A)
            dark -> Color(0xFF1F3044)
            else -> Color(0xFFE4ECF4)
        }
    val cursorTeal: Color
        get() = when {
            nocturnal -> Color(0xFF6EC0DF)
            dark -> Color(0xFF6CB6D4)
            else -> Color(0xFF1F6E8C)
        }

    /** Filet décoratif discret (cartes, séparateurs, temps inactifs). */
    val border: Color
        get() = when {
            nocturnal -> Color(0xFF302E29)
            dark -> Color(0xFF3F3C35)
            else -> Color(0xFFDAD6CC)
        }
    /** Contour de contrôle actif (contraste WCAG 1.4.11 >= 3:1). */
    val borderStrong: Color
        get() = when {
            nocturnal -> Color(0xFF7F7A6E)
            dark -> Color(0xFF827D71)
            else -> Color(0xFF767166)
        }
    val divider: Color
        get() = when {
            nocturnal -> Color(0xFF282722)
            dark -> Color(0xFF34312B)
            else -> Color(0xFFE6E2D8)
        }

    /** Clavier : touches blanches assombries en sombre/nocturne pour éviter l'éblouissement. */
    val whiteKey: List<Color>
        get() = when {
            nocturnal -> listOf(Color(0xFFABA69B), Color(0xFFB8B3A7), Color(0xFFA29D92))
            dark -> listOf(Color(0xFFBDB9AE), Color(0xFFCBC7BC), Color(0xFFB5B1A6))
            else -> listOf(Color(0xFFF6F4EE), Color(0xFFFFFFFF), Color(0xFFEDEAE2))
        }
    val whiteKeyPressed: List<Color>
        get() = when {
            nocturnal -> listOf(Color(0xFF8A857A), Color(0xFF7E7A6F), Color(0xFF868277))
            dark -> listOf(Color(0xFF9C988D), Color(0xFF908C81), Color(0xFF989489))
            else -> listOf(Color(0xFFDCD8CC), Color(0xFFD0CCBF), Color(0xFFD8D4C8))
        }
    val blackKey: List<Color> get() = listOf(Color(0xFF34322D), Color(0xFF1A1916))
    val blackKeyPressed: List<Color> get() = listOf(Color(0xFF5A564D), Color(0xFF3A3832))
    val keyBorder: Color
        get() = when {
            nocturnal -> Color(0xFF736E64)
            dark -> Color(0xFF8F8B80)
            else -> Color(0xFF9D988C)
        }

    companion object {
        fun nocturnal(): FredonnePalette = FredonnePalette(dark = true, nocturnal = true)
    }
}
