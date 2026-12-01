package fr.fredonne.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Barres système transparentes, icônes claires ou sombres selon le thème du système.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            FredonneTheme {
                // De bord à bord, la fenêtre ne se redimensionne plus : le contenu remonte au-dessus du clavier.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .imePadding(),
                ) {
                    FredonneApp()
                }
            }
        }
    }
}
