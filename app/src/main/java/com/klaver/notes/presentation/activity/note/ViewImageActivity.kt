package com.klaver.notes.presentation.activity.note

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.BundleCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.databinding.ActivityViewImageBinding
import com.klaver.notes.presentation.activity.LockedActivity
import com.klaver.notes.presentation.activity.note.EditActivity.Companion.EXTRA_SELECTED_BASE_NOTE
import com.klaver.notes.presentation.add
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.collectIn
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.setEnabledSecureFlag
import com.klaver.notes.presentation.view.note.image.ImageAdapter
import com.klaver.notes.utils.SUBFOLDER_IMAGES
import com.klaver.notes.utils.getCurrentImagesDirectory
import com.klaver.notes.utils.getUriForFile
import com.klaver.notes.utils.log
import com.klaver.notes.utils.resolveAttachmentFile
import com.klaver.notes.utils.wrapWithChooser
import com.klaver.notes.utils.writeWhole
import java.io.FileInputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ViewImageActivity : LockedActivity<ActivityViewImageBinding>() {

    private var currentImage: FileAttachment? = null
    private lateinit var deletedImages: ArrayList<FileAttachment>
    private lateinit var exportFileActivityResultLauncher: ActivityResultLauncher<Intent>

    /** Whether the images are those of a hidden note, see [checkHiddenNotesLock]. */
    private var isOfHiddenNote = false

    override fun showsHiddenNotes() = isOfHiddenNote

    override val hiddenNotesPromptTitle = R.string.unlock_hidden_note

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityViewImageBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configureEdgeToEdgeInsets()

        val savedList = savedInstanceState?.let {
            BundleCompat.getParcelableArrayList(
                it,
                EXTRA_DELETED_IMAGES,
                FileAttachment::class.java,
            )
        }
        deletedImages = savedList ?: ArrayList()

        val resultIntent = Intent()
        resultIntent.putExtra(EXTRA_DELETED_IMAGES, deletedImages)
        setResult(RESULT_OK, resultIntent)

        val savedImage = savedInstanceState?.let {
            BundleCompat.getParcelable(it, CURRENT_IMAGE, FileAttachment::class.java)
        }
        if (savedImage != null) {
            currentImage = savedImage
        }

        binding.MainListView.apply {
            setHasFixedSize(true)
            layoutManager =
                LinearLayoutManager(this@ViewImageActivity, RecyclerView.HORIZONTAL, false)
            PagerSnapHelper().attachToRecyclerView(binding.MainListView)
        }

        val initial = intent.getIntExtra(EXTRA_POSITION, 0)
        binding.MainListView.scrollToPosition(initial)

        val id = intent.getLongExtra(EXTRA_SELECTED_BASE_NOTE, 0)

        NotesDatabase.getDatabase(this.application).collectIn(this@ViewImageActivity) { database ->
            val (json, hidden) =
                database?.let {
                    withContext(Dispatchers.IO) {
                        val dao = database.getBaseNoteDao()
                        dao.getImages(id) to (dao.isHidden(id) == true)
                    }
                } ?: return@collectIn
            // The images of a hidden note are displayed once unlocked, never in the recent apps
            // nor in captures
            if (hidden && !isOfHiddenNote) {
                isOfHiddenNote = true
                setEnabledSecureFlag(true)
                checkHiddenNotesLock()
            }
            val original = Converters.jsonToFiles(json)
            val images = ArrayList<FileAttachment>(original.size)
            original.filterNotTo(images) { image -> deletedImages.contains(image) }

            val mediaRoot = application.getCurrentImagesDirectory()
            val adapter = ImageAdapter(mediaRoot, images)
            binding.MainListView.adapter = adapter
            setupToolbar(binding, adapter)
        }

        exportFileActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == RESULT_OK) {
                    result.data?.data?.let { uri -> writeImageToUri(uri) }
                }
            }
    }

    private fun configureEdgeToEdgeInsets() {
        // 1. Enable edge-to-edge display for the activity window.

        // 2. Apply window insets to specific views to prevent content from being obscured.
        // Use binding to access your views.
        // Set an OnApplyWindowInsetsListener on the root layout.
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBarsInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())

            // Adjust the top margin of the Toolbar to account for the status bar.
            binding.Toolbar.apply {
                (layoutParams as ViewGroup.MarginLayoutParams).topMargin = systemBarsInsets.top
                requestLayout() // Request a layout pass to apply the new margin
            }
            // Apply padding to the RecyclerView to account for the navigation bar and keyboard.
            // Preserve existing padding.
            binding.MainListView.apply {
                setPadding(
                    paddingLeft,
                    paddingTop,
                    paddingRight,
                    systemBarsInsets.bottom + imeInsets.bottom,
                )
            }
            insets
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.apply {
            putParcelable(CURRENT_IMAGE, currentImage)
            putParcelableArrayList(EXTRA_DELETED_IMAGES, deletedImages)
        }
    }

    private fun setupToolbar(binding: ActivityViewImageBinding, adapter: ImageAdapter) {
        binding.Toolbar.setNavigationOnClickListener { finish() }

        val layoutManager = binding.MainListView.layoutManager as LinearLayoutManager
        adapter.registerAdapterDataObserver(
            object : RecyclerView.AdapterDataObserver() {

                override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) {
                    val position = layoutManager.findFirstVisibleItemPosition()
                    binding.Toolbar.title = "${position + 1} / ${adapter.itemCount}"
                }
            }
        )

        binding.MainListView.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {

                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    val position = layoutManager.findFirstVisibleItemPosition()
                    binding.Toolbar.title = "${position + 1} / ${adapter.itemCount}"
                }
            }
        )
        binding.Toolbar.menu.apply {
            add(CommonsR.string.share, R.drawable.share) {
                val position = layoutManager.findFirstCompletelyVisibleItemPosition()
                if (position != -1) {
                    val image = adapter.items[position]
                    share(image)
                }
            }
            add(R.string.save_to_device, R.drawable.save) {
                val position = layoutManager.findFirstCompletelyVisibleItemPosition()
                if (position != -1) {
                    val image = adapter.items[position]
                    saveToDevice(image)
                }
            }
            add(CommonsR.string.delete, R.drawable.delete) {
                val position = layoutManager.findFirstCompletelyVisibleItemPosition()
                if (position != -1) {
                    delete(position, adapter)
                }
            }
        }
    }

    private fun share(image: FileAttachment) {
        val file = application.resolveAttachmentFile(SUBFOLDER_IMAGES, image.localName)
        if (file != null && file.exists()) {
            val uri = getUriForFile(file)
            val intent =
                Intent(Intent.ACTION_SEND)
                    .apply {
                        type = image.mimeType
                        putExtra(Intent.EXTRA_STREAM, uri)

                        // Necessary for sharesheet to show a preview of the image
                        // Check ->
                        // https://commonsware.com/blog/2021/01/07/action_send-share-sheet-clipdata.html
                        clipData = ClipData.newRawUri(null, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    .wrapWithChooser(this@ViewImageActivity)
            startActivity(intent)
        }
    }

    private fun saveToDevice(image: FileAttachment) {
        val file = application.resolveAttachmentFile(SUBFOLDER_IMAGES, image.localName)
        if (file != null && file.exists()) {
            val intent =
                Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .apply {
                        type = image.mimeType
                        addCategory(Intent.CATEGORY_OPENABLE)
                        putExtra(Intent.EXTRA_TITLE, "Notes Image")
                    }
                    .wrapWithChooser(this)
            currentImage = image
            exportFileActivityResultLauncher.launch(intent)
        }
    }

    /**
     * Copies the image to the document chosen. A document that can't be opened or written (a cloud
     * offline, a storage removed or full, a document deleted since) shows a message: "Saved to
     * device" only once the image is written.
     */
    private fun writeImageToUri(uri: Uri) {
        val image = currentImage ?: return
        lifecycleScope.launch {
            val message =
                withContext(Dispatchers.IO) {
                    val file = application.resolveAttachmentFile(SUBFOLDER_IMAGES, image.localName)
                    if (file == null || !file.exists()) return@withContext R.string.cant_load_image
                    fun failed(e: Exception): Int {
                        application.log(
                            TAG,
                            msg = "Saving the image to the device failed",
                            throwable = e,
                        )
                        return R.string.something_went_wrong
                    }
                    try {
                        FileInputStream(file).use { input ->
                            contentResolver.writeWhole(uri) { output -> input.copyTo(output) }
                        }
                        R.string.saved_to_device
                    } catch (e: IOException) {
                        failed(e)
                    } catch (e: SecurityException) {
                        failed(e)
                    } catch (e: IllegalArgumentException) {
                        // A document that is no longer there for its provider
                        failed(e)
                    }
                }
            Toast.makeText(this@ViewImageActivity, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun delete(position: Int, adapter: ImageAdapter) {
        this.alertDialogBuilder()
            .setMessage(R.string.delete_image_forever)
            .setCancelButton()
            .setPositiveButton(CommonsR.string.delete) { _, _ ->
                val image = adapter.items.removeAt(position)
                deletedImages.add(image)
                adapter.notifyItemRemoved(position)
                if (adapter.items.isEmpty()) {
                    finish()
                }
            }
            .show()
    }

    companion object {
        private const val TAG = "ViewImageActivity"
        const val EXTRA_POSITION = "notallyx.intent.extra.POSITION"
        const val CURRENT_IMAGE = "CURRENT_IMAGE"
        const val EXTRA_DELETED_IMAGES = "notallyx.intent.extra.DELETED_IMAGES"
    }
}
