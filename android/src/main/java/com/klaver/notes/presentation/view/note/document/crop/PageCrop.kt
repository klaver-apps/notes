package com.klaver.notes.presentation.view.note.document.crop

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.klaver.notes.documentcrop.PageFrame
import com.klaver.notes.shared.model.NotePage

/**
 * The crop of a page being made on the phone (design M3 B, sous-étape 11 of
 * `archive/document-scanning`): its photo, and its frame and rotation as the screen shows them, the
 * same as on the computer ([PageFrame], shared with the crop of the PC since the sous-étape 19).
 *
 * @property page the page cropped, as it was when the crop opened
 * @property number its number in the document ("Crop page 3")
 */
class PageCrop(page: NotePage, number: Int) : PageFrame(page, number) {
    /** The photo, as its pixels are (its EXIF orientation never applied); `null` while it loads. */
    var photo: Bitmap? by mutableStateOf(null)
}
