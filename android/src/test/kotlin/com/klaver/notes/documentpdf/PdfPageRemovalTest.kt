package com.klaver.notes.documentpdf

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.test.context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A page taken out of an imported PDF on the phone, over pdfbox-android: the tests of both apps
 * (Robolectric for the resources of pdfbox-android).
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class PdfPageRemovalTest : PdfPageRemovalContract() {
    override fun preparePdfBox() {
        PDFBoxResourceLoader.init(context)
    }
}
