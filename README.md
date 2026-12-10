# Appli Trieur

Application Android pour mettre à l'abri ses photos et vidéos et les ranger.

## Objectif

- **Importer** des photos et vidéos depuis le téléphone dans l'application.
- **Les retirer de la galerie** : une fois importés, les fichiers n'apparaissent plus dans la galerie du téléphone (ils sont stockés dans l'espace privé de l'appli).
- **Les ranger** dans des dossiers ou catégories créés par l'utilisateur (créer, renommer, supprimer, déplacer des éléments).
- **Les consulter** dans l'appli (visionneuse photo et lecteur vidéo).
- **Les restaurer** dans la galerie si besoin.

## Pistes techniques

- Langage : Kotlin, interface en Jetpack Compose.
- Stockage : fichiers copiés dans le stockage interne de l'appli (`filesDir`), invisible pour la galerie et les autres applis.
- Base de données locale (Room) pour les dossiers/catégories et les métadonnées.
- Sélection des médias via le Photo Picker Android, puis suppression de l'original via `MediaStore.createDeleteRequest` (confirmation demandée par Android 11+).
- Option future : verrouillage par code ou empreinte digitale.

## Statut

Projet en démarrage.
