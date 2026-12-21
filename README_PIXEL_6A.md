# TempoRéveil — Projet Android Natif (Google Pixel 6a)

Ce projet Kotlin / Jetpack Compose reproduit fidèlement l'interface et les fonctionnalités de la version web **TempoRéveil**, avec un véritable réveil audio natif en arrière-plan compatible **Google Pixel 6a** (Android 12 à 15).

## Fonctionnalités incluses
- **Navigation en bas à 3 onglets** : *Alarmes*, *Playlists* et *Audio*.
- **Écran Alarmes** : date du jour et grande horloge en direct (`HH:mm:ss`), compte à rebours du prochain déclenchement, bouton **+ Nouvelle alarme**, raccourci rapide **+30s**, bouton **Arrêter**, encart d'autorisations Pixel 6a et liste de toutes les playlists avec interrupteur actif/inactif.
- **Écran Playlists** : sélecteur de playlists, édition complète des horaires exacts (**date, heure, minute, seconde** de début et d'arrêt automatique), modes **Dans l'ordre / Aléatoire / En boucle**, option **Répéter jusqu'à l'arrêt**, import local de fichiers audio, doublons autorisés, réorganisation par **appui long (glisser-déposer)** ou flèches **↑/↓**, et feuille d'action au clic (**Préécouter, Déplacer, Position exacte, Dupliquer, Retirer**).
- **Écran Audio** : bibliothèque locale persistante des fichiers audio importés depuis le téléphone, préécoute directe, ajout rapide vers n'importe quelle playlist (doublons autorisés) et suppression.
- **Lecture & alarme fiables écran éteint** : `AlarmManager.setExactAndAllowWhileIdle()`, `ForegroundService` (`mediaPlayback`) avec notification persistante (*Pause/Lecture*, *Arrêter*), `WakeLock`, canal audio `USAGE_ALARM` et reprogrammation automatique après redémarrage (`BootReceiver`).

## Compiler l'APK automatiquement via GitHub Actions
Ce projet inclut déjà `.github/workflows/build-apk.yml`.
1. Créez un dépôt sur GitHub (ex. `temporeveil-android`).
2. Envoyez tous les fichiers de ce dossier à la racine du dépôt, **y compris le dossier caché `.github`**.
3. Ouvrez l'onglet **Actions** : la compilation démarre automatiquement (ou via **Build Android APK → Run workflow**).
4. Téléchargez l'artefact **app-debug-apk**, décompressez-le et installez `app-debug.apk` sur votre **Google Pixel 6a**.

## Compiler avec Android Studio (alternative)
1. Ouvrez ce dossier dans **Android Studio**.
2. Cliquez sur **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
3. Récupérez `app/build/outputs/apk/debug/app-debug.apk`.

## Réglages recommandés sur Google Pixel 6a
1. **Alarmes et rappels** : *Paramètres → Applications → TempoRéveil → Alarmes et rappels → Autoriser*.
2. **Batterie** : *Paramètres → Applications → TempoRéveil → Utilisation de la batterie → Non restreinte*.
3. **Notifications** : Autoriser pour afficher les contrôles *Pause / Arrêter* sur l'écran verrouillé.
