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
- Sélection des médias dans un écran de galerie intégré (MediaStore, pour obtenir des URI supprimables ; le Photo Picker ne le permet pas), puis suppression de l'original via `MediaStore.createDeleteRequest` (confirmation demandée par Android 11+).
- Option future : verrouillage par code ou empreinte digitale.

## Fonctionnalités (v0.1)

- **Importer** : écran qui affiche la galerie du téléphone (filtre par album), sélection multiple, choix du dossier de destination. Les fichiers sont copiés dans `filesDir/vault`, la copie est vérifiée (taille), puis Android demande de confirmer le retrait des originaux de la galerie. Si vous refusez, les originaux restent en place et les copies sont gardées dans l'appli.
- **Dossiers** : créer, renommer, supprimer (le contenu passe dans « Non classés »). Appui long sur une vignette pour sélectionner, puis déplacer, remettre dans la galerie ou supprimer définitivement.
- **Liens** : dans un dossier, l'icône de lien de la barre du haut ajoute un site internet. Les liens s'affichent avant les vidéos, avec le favicon du site, et s'ouvrent dans le navigateur. Le favicon et le titre sont lus directement sur le site, sans service tiers ; c'est le seul usage d'internet par l'appli.
- **Visionneuse** : défilement entre les éléments d'un dossier, zoom (pincement / double appui) sur les photos, lecteur vidéo (Media3).
- **Restaurer** : les éléments repartent dans `Pictures/Appli Trieur` ou `Movies/Appli Trieur` et quittent l'appli.
- **Réglages** : espace utilisé, et lien vers l'accès spécial « Gestion des médias » (Android 12+) pour retirer les originaux sans confirmation.

⚠️ Désinstaller l'appli ou effacer ses données supprime définitivement les médias qu'elle contient (la sauvegarde cloud est désactivée exprès). Restaurez-les avant.

## Installer l'APK

- Chaque push construit l'APK sur GitHub Actions : onglet **Actions** → dernier run « Build APK » → artefact `appli-trieur-apk`.
- Ou en local : `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk` (signé avec la clé de debug, pour un usage personnel).
- Sur le téléphone, autorisez l'installation depuis des sources inconnues, puis ouvrez l'APK.

Android 11 (API 30) minimum.

## Structure

- `data/` : base Room (`Folder`, `MediaItem`, qui sert aussi aux liens), lecture de la galerie (`DeviceMediaSource`), coffre (`VaultRepository` : import, déplacement, restauration, suppression).
- `ui/` : écrans Compose (`home`, `folder`, `importer`, `viewer`, `settings`) et navigation.

## Statut

Première version fonctionnelle. Pistes suivantes : verrouillage par code / empreinte, recherche, tri.
