package com.klaver.notes.di

import android.content.ContextWrapper
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.document.export.AndroidPageJpegs
import com.klaver.notes.data.document.export.DocumentExports
import com.klaver.notes.data.document.imports.AndroidPdfPageRenderer
import com.klaver.notes.data.document.imports.PdfBoxReader
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.data.document.ocr.OcrLanguageDownloader
import com.klaver.notes.data.document.ocr.OcrLanguages
import com.klaver.notes.data.document.ocr.PageTextReader
import com.klaver.notes.data.document.ocr.PageTextWorker
import com.klaver.notes.data.document.ocr.TesseractTextRecognizer
import com.klaver.notes.data.document.ocr.TextRecognizer
import com.klaver.notes.data.document.pdf.DocumentPdfs
import com.klaver.notes.data.document.scan.DocumentScanner
import com.klaver.notes.data.document.scan.FrameAnalyzer
import com.klaver.notes.data.document.scan.ImageSegmentationService
import com.klaver.notes.data.document.scan.OpenCvCaptureProcessor
import com.klaver.notes.data.document.scan.OpenCvFrameAnalyzer
import com.klaver.notes.data.document.scan.OpenCvPageReworker
import com.klaver.notes.data.document.scan.PageSegmenter
import com.klaver.notes.data.sync.SyncManager
import com.klaver.notes.data.sync.transport.AndroidKeystoreIdentityStore
import com.klaver.notes.data.sync.transport.DeviceDiscovery
import com.klaver.notes.data.sync.transport.NsdDeviceDiscovery
import com.klaver.notes.data.sync.transport.SyncDevices
import com.klaver.notes.presentation.view.note.document.scan.CameraModel
import com.klaver.notes.presentation.view.note.document.scan.CameraXScanCamera
import com.klaver.notes.presentation.view.note.document.scan.ScanCamera
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.edit.NoteModel
import com.klaver.notes.presentation.viewmodel.main.MainActivityViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.ArchivedViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.DeletedViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.DevicesViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.DisplayLabelViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.LabelsViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesFragmentViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.OcrLanguagesViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.RemindersViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.SettingsViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.UnlabeledViewModel
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.shared.transport.IdentityStore
import com.klaver.notes.utils.AutoRemoveDeletedNotesWorker
import com.klaver.notes.utils.backup.AutoBackupWorker
import com.klaver.notes.utils.backup.CleanupMissingAttachmentsWorker
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.worker
import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

val storageModule = module {
    single { NotesPreferences.getInstance(androidContext() as ContextWrapper) }
    single { NotesDatabase.getDatabase(androidContext() as ContextWrapper) }
}

/**
 * Synchronisation between devices: the identity of this phone (Android Keystore), the discovery of
 * the devices on the local network, and the devices it is paired with.
 */
val syncModule = module {
    single<IdentityStore> { AndroidKeystoreIdentityStore() }
    single<DeviceDiscovery> { NsdDeviceDiscovery(androidContext()) }
    single { SyncDevices(androidContext(), get(), get()) }
    single { SyncManager(androidContext() as ContextWrapper, get()) }
}

private const val LEGACY_PACKAGE = "com.philkes.notallyx"

/**
 * WorkManager persists the fully qualified worker class name of every enqueued work. Works enqueued
 * before the package was renamed from `com.philkes.notallyx` to `com.klaver.notes` still reference
 * the old class names, so they are mapped to the current workers here (KoinWorkerFactory resolves
 * workers by `named(workerClassName)`). Without this, existing periodic works would fail with a
 * ClassNotFoundException instead of running.
 */
val workerModule = module {
    workerOf(::AutoRemoveDeletedNotesWorker)
    workerOf(::PageTextWorker)
    worker(named("$LEGACY_PACKAGE.utils.AutoRemoveDeletedNotesWorker")) { params ->
        AutoRemoveDeletedNotesWorker(androidContext(), params.get(), get())
    }
    worker(named("$LEGACY_PACKAGE.utils.backup.AutoBackupWorker")) { params ->
        AutoBackupWorker(androidContext(), params.get())
    }
    worker(named("$LEGACY_PACKAGE.utils.backup.CleanupMissingAttachmentsWorker")) { params ->
        CleanupMissingAttachmentsWorker(androidContext(), params.get())
    }
}

val viewModelModule = module {
    viewModelOf(::MainActivityViewModel)
    viewModelOf(::NotesFragmentViewModel)
    viewModelOf(::NotesViewModel)
    viewModelOf(::ArchivedViewModel)
    viewModelOf(::DeletedViewModel)
    viewModelOf(::DisplayLabelViewModel)
    viewModelOf(::LabelsViewModel)
    viewModelOf(::RemindersViewModel)
    viewModelOf(::SettingsViewModel)
    viewModelOf(::UnlabeledViewModel)
    viewModelOf(::NoteModel)
    viewModelOf(::EditActivityViewModel)
    viewModel { DevicesViewModel(get(), manager = get()) }
}

/**
 * The scan of the documents (archive/document-scanning, sous-étape 10): the segmentation (LiteRT),
 * the pages taken and processed in the background, the camera of the phone, the reading of their
 * text (12). The tests replace the natives (LiteRT, OpenCV, CameraX, Tesseract) with fakes.
 */
val scanModule = module {
    single { ImageSegmentationService(androidContext()) } bind PageSegmenter::class
    single<FrameAnalyzer> { OpenCvFrameAnalyzer(get()) }
    single {
        DocumentScanner(
            androidContext() as ContextWrapper,
            NotesDatabase.getDatabase(androidContext() as ContextWrapper),
            OpenCvCaptureProcessor(get()),
            reworker = OpenCvPageReworker(get()),
            pdfReader = PdfBoxReader(androidContext()),
        )
    }
    // The pages of the imported PDFs drawn (sous-étape 13): editor, cards
    single<PdfPageRenderer> { AndroidPdfPageRenderer }
    // The exports of a document (sous-étape 15): its PDF, the JPEG of its pages
    single {
        val context = androidContext() as ContextWrapper
        DocumentExports(context, DocumentPdfs(context), AndroidPageJpegs(context, get()))
    }
    single<ScanCamera> { CameraXScanCamera }
    viewModel { CameraModel(get(), get()) }
    // The reading of the text of the pages (sous-étape 12): Tesseract, French and English
    // embedded; in the background of the app, and by a job when it is not on screen
    single { OcrLanguages(androidContext()) }
    // The languages downloaded on demand (sous-étape 16): only from their screen
    single { OcrLanguageDownloader(get()) }
    viewModel { OcrLanguagesViewModel(get(), get()) }
    single<TextRecognizer> { TesseractTextRecognizer(get()) }
    single {
        val context = androidContext() as ContextWrapper
        val languages: OcrLanguages = get()
        PageTextReader(
            context,
            NotesDatabase.getDatabase(context),
            get(),
            languages = { languages.active() },
            busy = get<DocumentScanner>().processing,
            scheduleBackground = { PageTextWorker.enqueue(context) },
        )
    }
}

val appModules = listOf(storageModule, syncModule, workerModule, viewModelModule, scanModule)
