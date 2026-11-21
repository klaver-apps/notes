# Tests instrumentés (Android)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

Dans `android/src/androidTest` (Espresso, UI Automator, orchestrateur de tests). Sur le **Pixel 7 seulement**
(`ANDROID_SERIAL=$PIXEL7_SERIAL`, vérifier `adb devices -l` ; jamais le Pixel 9a). Ils **effacent les données de l'app avant
chaque test** (`clearPackageData`) **puis la désinstallent** : réinstaller ensuite. Garder l'écran du téléphone allumé et
déverrouillé (sans code de verrouillage) ; certains tests l'éteignent et le rallument. Animations du téléphone coupées pendant
l'essai (`settings put global window_animation_scale 0`, idem `transition_animation_scale`, `animator_duration_scale`), remises
à `1.0` ensuite.

L'APK ne contient que les bibliothèques natives `arm64-v8a` (`abiFilters`, chantier Documents et scan, D26) : les tests
instrumentés tournent sur un vrai téléphone 64 bits ARM (le Pixel 7). **L'émulateur x86_64 n'est plus pris en charge** (l'installation y
échoue, `INSTALL_FAILED_NO_MATCHING_ABIS`, sauf image avec traduction ARM). Robolectric et les tests JVM ne sont pas concernés.

```bash
# Compiler seulement (APK de test)
./gradlew assembleDebugAndroidTest

# Tous les tests instrumentés (44, environ 8 min), puis remettre l'app
ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest
ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug

# Une classe (ou une méthode : …Test#methode). Avec l'orchestrateur de tests, une liste séparée par des virgules ne
# lance que la première classe : une commande par classe
ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.klaver.notes.utils.WorkersCreatedByWorkManagerTest

# Rapport : android/build/reports/androidTests/connected/debug/index.html
# (résultats bruts : android/build/outputs/androidTest-results/connected/debug/)
```
