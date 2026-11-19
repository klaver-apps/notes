# Translations

All translations are crowd sourced.
To contribute:
1. Generate the `translations.xlsx` of this repository with `./gradlew :android:exportTranslationsToExcel` (written to
   `android/translations.xlsx`; it is not committed, every build regenerates it). Do not use the one of NotallyX: the texts of
   this fork differ
2. Open in Excel/LibreOffice and add missing translations
   Notes:
    - Missing translations are marked in red
    - You can filter by key or any language column values
    - Non-Translatable strings are hidden and marked in gray, do not add translations for them
    - For plurals, some languages need/have more quantity strings than others, if a quantity string in the default language (english) is not needed the row is highlighted in yellow. If your language does not need that quantity string either, ignore them.
3. Send the updated file in an issue or a pull request on this repository (the translation issues of NotallyX are for NotallyX)

See [Android Translations Converter](https://github.com/Crustack/android-translations-converter-plugin) for more details

# Coverage

<!-- translations:start -->
| Language | Coverage |
|----------|----------|
| 🇺🇸 English | 100% (387/387) |
| 🏳️ ar | 98% (382/387) |
| 🇪🇸 Catalan | 98% (382/387) |
| 🇨🇿 Czech | 98% (382/387) |
| 🇩🇰 Danish | 98% (382/387) |
| 🇩🇪 German | 98% (382/387) |
| 🇬🇷 Greek | 98% (382/387) |
| 🇪🇸 Spanish | 98% (382/387) |
| 🇫🇷 French | 98% (382/387) |
| 🇭🇺 Hungarian | 98% (382/387) |
| 🇮🇩 Indonesian | 98% (382/387) |
| 🇮🇹 Italian | 98% (382/387) |
| 🇯🇵 Japanese | 98% (382/387) |
| 🇲🇲 Burmese | 98% (382/387) |
| 🇳🇴 Norwegian Bokmål | 98% (382/387) |
| 🇳🇱 Dutch | 98% (382/387) |
| 🇳🇴 Norwegian Nynorsk | 27% (107/387) |
| 🇵🇱 Polish | 98% (382/387) |
| 🇧🇷 Portuguese (Brazil) | 98% (382/387) |
| 🇵🇹 Portuguese (Portugal) | 98% (382/387) |
| 🇷🇴 Romanian | 98% (382/387) |
| 🇷🇺 Russian | 98% (382/387) |
| 🇸🇰 Slovak | 98% (382/387) |
| 🇸🇮 Slovenian | 98% (382/387) |
| 🇸🇪 Swedish | 98% (382/387) |
| 🇵🇭 Tagalog | 16% (65/387) |
| 🇹🇷 Turkish | 98% (382/387) |
| 🇺🇦 Ukrainian | 98% (382/387) |
| 🇻🇳 Vietnamese | 98% (382/387) |
| 🇨🇳 Chinese (Simplified) | 98% (382/387) |
| 🇹🇼 Chinese (Traditional) | 98% (382/387) |
<!-- translations:end -->