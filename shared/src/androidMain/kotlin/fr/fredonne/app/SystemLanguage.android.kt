package fr.fredonne.app

actual fun systemLanguageCode(): String = java.util.Locale.getDefault().language
