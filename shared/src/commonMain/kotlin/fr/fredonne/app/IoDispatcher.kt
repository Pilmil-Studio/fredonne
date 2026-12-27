package fr.fredonne.app

import kotlinx.coroutines.CoroutineDispatcher

/** Dispatcher pour les accès disque : `Dispatchers.IO` n'est pas accessible depuis le code commun sur iOS. */
expect val ioDispatcher: CoroutineDispatcher
