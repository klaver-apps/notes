package com.klaver.notes.shared.model

/** The extensions of the files a document is made of: PDFs and images (lower case). */
private val DOCUMENT_FILE_EXTENSIONS =
    setOf(
        "pdf",
        "jpg",
        "jpeg",
        "jpe",
        "png",
        "webp",
        "gif",
        "bmp",
        "heic",
        "heif",
        "avif",
        "tif",
        "tiff",
    )

/**
 * The title of a document made of the file named [fileName] (a file shared to the phone, imported
 * on the computer): the name without the extension of a PDF or an image, the same on both apps
 * ("essai13-quittance.jpg" gives "essai13-quittance", whose PDF is "essai13-quittance.pdf", not
 * "essai13-quittance.jpg.pdf": A14 of 21b). Any other text stays as it is (a subject that is no
 * name of a file, "Contrat v2.0"), as does a name that is only an extension (".pdf").
 */
fun documentTitleOf(fileName: String): String {
    val name = fileName.trim()
    val dot = name.lastIndexOf('.')
    if (dot <= 0) return name
    if (name.substring(dot + 1).lowercase() !in DOCUMENT_FILE_EXTENSIONS) return name
    return name.substring(0, dot).trimEnd()
}
