# Documentation (site Docusaurus)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

Site Docusaurus dans `documentation/` (en anglais) : guide de l'app Android, et de l'app Linux dans `docs/linux-app/`
(installation, appairage et synchro, utilisation, notes masquées, sauvegardes, rappels, dépannage). `README.md` et
`Privacy-Policy.md` à la racine. Node par nvm (`~/.nvm`).

```bash
# Vérifier le site : un lien cassé fait échouer le build ; un lien Markdown ou une ancre cassés ne donnent qu'un
# avertissement (à lire dans la sortie). Build seulement : pas de serveur (npm start, serve)
# NO_UPDATE_NOTIFIER=1 : sans elle, l'avertisseur de mise à jour de Docusaurus appelle « yarn --version » (yarn absent) et le
# build échoue
cd documentation && npm ci && NO_UPDATE_NOTIFIER=1 npm run build   # npm ci réécrit yarn.lock : git checkout -- yarn.lock ensuite
```
