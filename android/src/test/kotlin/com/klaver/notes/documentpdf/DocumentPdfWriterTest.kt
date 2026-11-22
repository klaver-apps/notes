package com.klaver.notes.documentpdf

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.test.context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The PDF of a document on the phone, over pdfbox-android: the tests of both apps (Robolectric for
 * the resources of pdfbox-android; no OpenCV, which Robolectric can't load: every case is in high
 * quality).
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class DocumentPdfWriterTest : DocumentPdfWriterContract() {
    override fun preparePdfBox() {
        PDFBoxResourceLoader.init(context)
    }
}
