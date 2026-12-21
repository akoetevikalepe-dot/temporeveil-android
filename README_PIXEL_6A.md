# TempoRéveil — Projet Android Natif (Google Pixel 6a)

Ce dossier contient le code source complet Kotlin / Jetpack Compose prêt à compiler en fichier **.apk** installable sur votre **Google Pixel 6a** (Android 12 à 15).

## Pourquoi ce projet natif ?
Contrairement à une application web (PWA) qui dépend du navigateur Chrome, cet **.apk natif** utilise :
- `AlarmManager.setExactAndAllowWhileIdle()` pour déclencher la playlist **à la seconde exacte**, même **écran éteint** ou en **mode Doze**.
- `ForegroundService` (`foregroundServiceType="mediaPlayback"`) avec `PARTIAL_WAKE_LOCK` pour lire vos morceaux sans interruption.
- `ACTION_OPEN_DOCUMENT` avec `takePersistableUriPermission` pour lire vos fichiers MP3/FLAC/M4A/WAV locaux directement depuis le stockage du téléphone.
- `BootReceiver` (`RECEIVE_BOOT_COMPLETED`) pour reprogrammer automatiquement toutes vos alarmes après un redémarrage du Pixel 6a.

## Option 1 — Compiler l'APK gratuitement via GitHub Actions (sans Android Studio)
Ce projet inclut déjà le workflow `.github/workflows/build-apk.yml`.
1. Créez un dépôt sur GitHub (ex. `temporeveil-android`).
2. Envoyez tous les fichiers de ce dossier à la racine du dépôt, **y compris le dossier caché `.github`**.
3. Allez dans l'onglet **Actions** du dépôt GitHub : la compilation démarre automatiquement (ou lancez-la via **Build Android APK → Run workflow**).
4. Une fois terminé (coche verte), ouvrez la section **Artifacts** en bas de la page et téléchargez **app-debug-apk**.
5. Décompressez le `.zip` téléchargé pour récupérer `app-debug.apk`, transférez-le sur votre **Google Pixel 6a** et appuyez dessus pour l'installer.

## Option 2 — Générer le fichier app-debug.apk avec Android Studio
1. Installez **Android Studio** (gratuit) sur Windows, macOS ou Linux.
2. Ouvrez ce dossier (`TempoReveil-Pixel6a-Android`) dans Android Studio.
3. Laissez Gradle synchroniser les dépendances (connexion Internet requise la 1re fois).
4. Menu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. Récupérez le fichier généré : `app/build/outputs/apk/debug/app-debug.apk`.
6. Transférez `app-debug.apk` sur votre Pixel 6a (câble USB, Drive ou câble direct) et appuyez dessus pour l'installer.

### En ligne de commande (alternative)
```bash
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Réglages recommandés sur Google Pixel 6a
1. **Alarmes et rappels** : *Paramètres → Applications → TempoRéveil → Alarmes et rappels → Autoriser*.
2. **Batterie** : *Paramètres → Applications → TempoRéveil → Utilisation de la batterie de l'application → Non restreinte*.
3. **Notifications** : Autoriser les notifications (indispensable pour afficher le contrôle « Arrêter » sur l'écran verrouillé).
4. **Volume d'alarme** : La lecture utilise le canal `USAGE_ALARM`, vérifiez que le volume *Alarme* est monté.
