package fr.fredonne.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Icônes de la barre d'état claires ou sombres selon le thème du système.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            FredonneTheme {
                FredonneApp()
            }
        }
    }
}
