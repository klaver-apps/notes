# CLAUDE.md

Voir aussi `AGENTS.md` pour les conventions du projet.

## Commandes

Compiler avec le JBR d'Android Studio (le JDK 25 système n'a pas de compilateur Java utilisable par Gradle) :

```bash
export JAVA_HOME=~/android-studio/jbr
```

Il n'y a pas de flavor `foss` : les tâches sont `assembleDebug`, `installDebug`, etc. (pas `assembleFossDebug`).

```bash
# Compiler l'APK debug
./gradlew assembleDebug

# Compiler et installer le debug sur le téléphone connecté (adb)
./gradlew installDebug

# Tests unitaires / Robolectric
./gradlew testDebugUnitTest

# Tests de captures Roborazzi
./gradlew recordRoborazziDebug   # enregistrer les références
./gradlew verifyRoborazziDebug   # vérifier

# Formatage ktfmt
./gradlew ktfmtFormat
./gradlew ktfmtCheck

# Régénérer les schémas Room (après migration)
./gradlew kspDebugKotlin
```
