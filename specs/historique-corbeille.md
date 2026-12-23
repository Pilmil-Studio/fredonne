# Historique et corbeille

Protéger le travail contre une modification ou une suppression regrettée, hors ligne, dans le stockage privé de l'appli (Android et iOS).

## Stockage

Trois dossiers de documents texte, un document par identifiant : `scores` (bibliothèque, inchangé), `corbeille` (copie exacte du document supprimé) et `historique` (les versions d'une partition dans un seul fichier, la plus récente en tête). Les écritures restent atomiques. Les règles de sauvegarde Android ne changent pas : aucun envoi dans le nuage.

## Versions

- Une version est l'état d'une partition juste avant une modification de son titre, de sa mélodie, de son instrument ou de son tempo. Le curseur, la boucle, la vitesse d'écoute, le diapason et la durée choisie n'en créent pas.
- Au plus une version par tranche de 10 minutes, pour ne pas en garder une par note saisie.
- Exception : si au moins la moitié des notes et silences disparaît (à partir de quatre), l'état précédent est conservé tout de suite.
- 20 versions au plus par partition ; la plus ancienne est retirée.
- Une partition vide ou identique à la dernière version n'est pas ajoutée.
- Un échec de l'historique n'empêche jamais l'enregistrement de la partition en cours.

Limite assumée : entre deux versions espacées, un remplacement de taille comparable (par exemple un fredonnement repris par-dessus) n'est récupérable que par « Annuler » pendant la session.

## Restauration d'une version

Elle ouvre une copie, titrée « … (version restaurée) ». L'original et ses versions restent en place. La partition ouverte est enregistrée avant le changement ; si une écriture échoue, on y reste.

## Corbeille

- Supprimer copie d'abord le document dans la corbeille, puis le retire de la bibliothèque. Si la partition est ouverte, ses dernières notes sont enregistrées avant.
- Restaurer reprend l'identifiant d'origine s'il est libre (l'historique suit), sinon un identifiant neuf. Rien n'est écrasé.
- Aucune purge automatique. « Supprimer définitivement », avec confirmation, efface la partition et son historique.
- Une interruption au milieu d'une opération peut laisser la partition aux deux endroits, jamais à aucun.

## Vérification

```sh
./gradlew :shared:testDebugUnitTest --tests 'fr.fredonne.app.ScoreArchiveTest' --tests 'fr.fredonne.app.SessionPersistenceTest' --tests 'fr.fredonne.app.FileSessionStoreTest'
```

À vérifier sur appareil : écran « Mes partitions » avec grande police et TalkBack, boîte « Historique », corbeille après redémarrage sur Android et iOS.
