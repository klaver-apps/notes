# Documentation (site Docusaurus)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

Site Docusaurus dans `documentation/` (en anglais) : guide de l'app Android, et de l'app Linux dans `docs/linux-app/`
(installation, appairage et synchro, utilisation, notes masquées, sauvegardes, rappels, dépannage). Les documents ont leur page,
`docs/features/documents.mdx` (scan, import, partage, texte reconnu, export, PC, synchro, sauvegardes, réseau, crédits de
FairScan), et une section dans les pages du PC et des sauvegardes. `README.md`, `CONTRIBUTORS.md` (crédits ; son tableau
« Components » est écrit depuis `Credits` de `:shared` par `CreditsTest`, ne pas le changer à la main) et `Privacy-Policy.md` à la racine. Node par nvm (`~/.nvm`).

`README.md` (en anglais) présente le produit sans technique ; téléchargement par les Releases du dépôt (liens relatifs
`../../releases/latest`), pas de store ni de F-Droid. Ses images sont des références Roborazzi sur des notes d'exemple en
anglais : `ReadmeScreenshotTests` (Android, `android/src/screenshots/ReadmeScreenshotTests/`) et `ReadmeScreenshotTest` (PC,
`desktop/src/screenshots/Readme_*.png`) ; `recordRoborazziDebug` / `:desktop:recordRoborazziJvm` les mettent à jour. Les
images du PC du README sont ces références mises dans un cadre de fenêtre (barre de titre façon Breeze sombre, fond) par
`python3 -I scripts/readme-desktop-frames.py`, dans `docs/readme/` : relancer le script après les avoir réenregistrées.

```bash
# Vérifier le site : un lien cassé fait échouer le build ; un lien Markdown ou une ancre cassés ne donnent qu'un
# avertissement (à lire dans la sortie). Build seulement : pas de serveur (npm start, serve)
# NO_UPDATE_NOTIFIER=1 : sans elle, l'avertisseur de mise à jour de Docusaurus appelle « yarn --version » (yarn absent) et le
# build échoue
cd documentation && npm ci && NO_UPDATE_NOTIFIER=1 npm run build   # npm ci réécrit yarn.lock : git checkout -- yarn.lock ensuite
```
