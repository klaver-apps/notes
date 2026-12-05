package com.klaver.notes.documentpdf

// The classes of PDFBox that the tests of the PDF of a document name (DocumentPdfWriterContract,
// the same tests for both apps, in scan-core/src/pdfboxTest/): here those of Apache PDFBox 2.0.
// The other app has the same aliases over its own library: a class added here is added there too.

typealias COSStream = org.apache.pdfbox.cos.COSStream

typealias AccessPermission = org.apache.pdfbox.pdmodel.encryption.AccessPermission

typealias StandardProtectionPolicy = org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy

typealias PDActionURI = org.apache.pdfbox.pdmodel.interactive.action.PDActionURI

typealias PDAnnotationLink = org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink

typealias PDPageDestination =
    org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination

typealias PDFTextStripper = org.apache.pdfbox.text.PDFTextStripper

typealias TextPosition = org.apache.pdfbox.text.TextPosition

typealias PDDocumentOutline =
    org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline

typealias PDOutlineItem =
    org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem

typealias PDPageFitDestination =
    org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
