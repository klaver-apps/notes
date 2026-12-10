# Documentation (site Docusaurus)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

Site Docusaurus dans `documentation/` (en anglais) : guide de l'app Android, et de l'app Linux dans `docs/linux-app/`
(installation, appairage et synchro, utilisation, notes masquées, sauvegardes, rappels, dépannage). Les documents ont leur page,
`docs/features/documents.mdx` (scan, import, partage, texte reconnu, export, PC, synchro, sauvegardes, réseau, crédits de
FairScan), et une section dans les pages du PC et des sauvegardes. `README.md`, `CONTRIBUTORS.md` (crédits ; son tableau
« Components » est écrit depuis `Credits` de `:shared` par `CreditsTest`, ne pas le changer à la main) et `Privacy-Policy.md` à la racine. Node par nvm (`~/.nvm`).

`README.md` (en anglais) présente le produit sans technique ; téléchargement par les Releases du dépôt (liens relatifs
`../../releases/latest`), pas de store ni de F-Droid. Ses images sont des références Roborazzi sur des notes d'exemple en
anglais, écrites dans les tests (pas `SampleData`, qui est en français) : `ReadmeScreenshotTests` (Android, 4 images,
`android/src/screenshots/ReadmeScreenshotTests/`) et `ReadmeScreenshotTest` (PC, `desktop/src/screenshots/Readme_*.png` :
note, liste, documents). Les images du PC du README sont ces références mises dans un cadre de fenêtre (barre de titre façon
Breeze sombre, fond) par `scripts/readme-desktop-frames.py` (Pillow, police Noto Sans), dans `docs/readme/`, avec
`docs/readme/sources.sha256` (empreintes des références et des images encadrées).

**Ne jamais les refaire à la main** : une seule commande les enregistre et les encadre, une autre les contrôle.

```bash
# Enregistrer les images du README (Android et PC) et encadrer celles du PC ; puis les regarder une à une avant le commit
./gradlew updatePublishedScreenshots
# Contrôler qu'elles sont ce que les apps dessinent (Roborazzi) et que les images encadrées viennent des références actuelles
./gradlew checkPublishedScreenshots
```

Avec l'une de ces deux tâches dans la ligne de commande, les tests unitaires d'Android et du PC ne lancent que les tests
du README (filtre dans `android/build.gradle.kts` et `desktop/build.gradle.kts`) : ne pas y ajouter d'autres tâches de test.
`:desktop:checkReadmeFrames` (dans `:desktop:check`, sans Python) échoue si une référence `Readme_*` ou une image de
`docs/readme/` ne correspond plus à `sources.sha256` (référence réenregistrée sans relancer le cadre, image retouchée à la
main, nouvelle référence sans cadre) ; une nouvelle image du PC s'ajoute à `IMAGES` dans le script. Cause du contrôle : les
images encadrées du 17/11/2026 sont restées avec l'ancienne épingle (pastille couleur d'accent) et sans l'entrée
« Documents » pendant trois semaines, les références ayant été réenregistrées sans relancer le script.
Les images de `documentation/static/img/phoneScreenshots/` (site) ne passent pas par ce mécanisme (anciennes captures).

```bash
# Vérifier le site : un lien cassé fait échouer le build ; un lien Markdown ou une ancre cassés ne donnent qu'un
# avertissement (à lire dans la sortie). Build seulement : pas de serveur (npm start, serve)
# NO_UPDATE_NOTIFIER=1 : sans elle, l'avertisseur de mise à jour de Docusaurus appelle « yarn --version » (yarn absent) et le
# build échoue
cd documentation && npm ci && NO_UPDATE_NOTIFIER=1 npm run build   # npm ci réécrit yarn.lock : git checkout -- yarn.lock ensuite
```
