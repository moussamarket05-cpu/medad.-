package com.medad.reader.ui.screens.reader

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.medad.reader.data.db.BookmarkEntity
import com.medad.reader.data.db.DocumentEntity
import com.medad.reader.data.db.DocumentPreferenceEntity
import com.medad.reader.data.db.ExtractedPageTextEntity
import com.medad.reader.data.db.HighlightEntity
import com.medad.reader.data.db.NoteEntity
import com.medad.reader.data.db.OcrMetadataEntity
import com.medad.reader.data.model.DocumentFormat
import com.medad.reader.data.preferences.AppPreferences
import com.medad.reader.data.preferences.AppPreferencesRepository
import com.medad.reader.data.preferences.ReadingBackground
import com.medad.reader.data.preferences.ReadingDirection
import com.medad.reader.data.repository.LibraryRepository
import com.medad.reader.engine.common.ChapterInfo
import com.medad.reader.engine.common.DocumentEngine
import com.medad.reader.engine.common.DocumentEngineFactory
import com.medad.reader.engine.common.DocumentOpenResult
import com.medad.reader.engine.common.RenderedPage
import com.medad.reader.engine.pdf.PdfDocumentEngine
import com.medad.reader.ocr.ArabicOcrProcessor
import com.medad.reader.ocr.OcrState
import com.medad.reader.ocr.TessDataManager
import com.medad.reader.search.DocumentSearchEngine
import com.medad.reader.search.SearchMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ReaderUiState(
    val document: DocumentEntity? = null,
    val format: DocumentFormat = DocumentFormat.UNKNOWN,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val isPermissionError: Boolean = false,
    val passwordRequired: Boolean = false,
    val wrongPasswordAttempted: Boolean = false,
    val warningMessage: String? = null,
    val pageCount: Int = 1,
    val currentPage: Int = 0,
    val chapters: List<ChapterInfo> = emptyList(),
    val controlsVisible: Boolean = true,
    val zoomScale: Float = 1f,
    val pageSpacingDp: Int = 12,
    val twoPageMode: Boolean = false,
    val orientationLocked: Boolean = false,
    val isInversionActive: Boolean = false,
    val excludeFromGlobalInversion: Boolean = false,
    val readingDirection: ReadingDirection = ReadingDirection.VERTICAL,
    val readingBackground: ReadingBackground = ReadingBackground.PAPER,
    val fontSizeSp: Float = 18f,
    val lineSpacing: Float = 1.6f,
    val brightnessLevel: Float = -1f,
    val keepScreenOn: Boolean = true,
    val autoScrollDurationSeconds: Int = 180,
    val sessionReadingSeconds: Long = 0L,
    val totalReadingSeconds: Long = 0L,
    val searchQuery: String = "",
    val searchMatches: List<SearchMatch> = emptyList(),
    val activeMatchIndex: Int = -1,
    val isSearching: Boolean = false,
    val scannedPageDetected: Boolean = false,
    val ocrState: OcrState = OcrState.Idle,
    val currentPageExtractedText: String = "",
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val notes: List<NoteEntity> = emptyList(),
    val highlights: List<HighlightEntity> = emptyList(),
    val isFavorite: Boolean = false,
    val recentDocs: List<DocumentEntity> = emptyList()
)

class ReaderViewModel(
    private val appContext: Context,
    private val documentId: String,
    private val initialPage: Int?,
    private val libraryRepo: LibraryRepository,
    private val prefsRepo: AppPreferencesRepository,
    tessDataManager: TessDataManager
) : ViewModel() {

    private var engine: DocumentEngine? = null
    private val ocrProcessor = ArabicOcrProcessor(tessDataManager)
    private var ocrJob: Job? = null
    private var timerJob: Job? = null

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private val pageCache = mutableMapOf<Int, RenderedPage>()
    private val _renderedPagesVersion = MutableStateFlow(0)
    val renderedPagesVersion: StateFlow<Int> = _renderedPagesVersion.asStateFlow()

    init {
        loadDocument(password = null)
        observeMetadata()
        startReadingTimer()
    }

    private fun observeMetadata() {
        viewModelScope.launch {
            combine(
                libraryRepo.observeBookmarksForDoc(documentId),
                libraryRepo.observeNotesForDoc(documentId),
                libraryRepo.observeHighlightsForDoc(documentId),
                libraryRepo.observeIsFavorite(documentId),
                ocrProcessor.state
            ) { bms, nts, hls, fav, ocr ->
                MetadataTuple(bms, nts, hls, fav, ocr)
            }.collect { tuple ->
                _uiState.value = _uiState.value.copy(
                    bookmarks = tuple.bookmarks,
                    notes = tuple.notes,
                    highlights = tuple.highlights,
                    isFavorite = tuple.isFavorite,
                    ocrState = tuple.ocrState
                )
            }
        }
    }

    private data class MetadataTuple(
        val bookmarks: List<BookmarkEntity>,
        val notes: List<NoteEntity>,
        val highlights: List<HighlightEntity>,
        val isFavorite: Boolean,
        val ocrState: OcrState
    )

    private fun startReadingTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            var unsavedSeconds = 0L
            while (isActive) {
                delay(1000L)
                if (!_uiState.value.isLoading && _uiState.value.errorMessage == null && !_uiState.value.passwordRequired) {
                    unsavedSeconds++
                    _uiState.value = _uiState.value.copy(
                        sessionReadingSeconds = _uiState.value.sessionReadingSeconds + 1,
                        totalReadingSeconds = _uiState.value.totalReadingSeconds + 1
                    )
                    if (unsavedSeconds >= 15) {
                        val s = _uiState.value
                        libraryRepo.saveReadingProgress(
                            documentId = documentId,
                            currentPage = s.currentPage,
                            totalPages = s.pageCount,
                            additionalSeconds = unsavedSeconds
                        )
                        unsavedSeconds = 0L
                    }
                }
            }
        }
    }

    fun loadDocument(password: String? = null) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, passwordRequired = false)
            val doc = libraryRepo.getDocumentById(documentId)
            if (doc == null) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "المستند غير موجود في المكتبة.")
                return@launch
            }

            val prefs = prefsRepo.getSnapshot()
            val docPref = libraryRepo.getDocumentPreference(documentId)
            val savedProgress = libraryRepo.getProgress(documentId)
            val format = runCatching { DocumentFormat.valueOf(doc.format) }.getOrDefault(DocumentFormat.UNKNOWN)

            val resolvedInversion = when {
                docPref?.excludeFromGlobalInversion == true -> false
                docPref?.colorInversionOverride != null -> docPref.colorInversionOverride
                else -> prefs.defaultColorInversion
            }
            val resolvedBg = docPref?.readingBackground
                ?.let { runCatching { ReadingBackground.valueOf(it) }.getOrNull() }
                ?: prefs.readingBackground
            val resolvedDir = docPref?.readingDirection
                ?.let { runCatching { ReadingDirection.valueOf(it) }.getOrNull() }
                ?: prefs.defaultReadingDirection

            val recent = libraryRepo.observeRecent()
                .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList()).value
                .map {
                    DocumentEntity(
                        id = it.id, title = it.title, uriString = it.uriString, format = it.format,
                        fileSizeBytes = it.fileSizeBytes, pageCount = it.pageCount, category = it.category,
                        folderName = it.folderName, isPinned = it.isPinned, importedAt = it.importedAt,
                        lastOpenedAt = it.lastOpenedAt, isMissingPermission = it.isMissingPermission
                    )
                }

            val uri = Uri.parse(doc.uriString)
            engine?.close()
            val newEngine = DocumentEngineFactory.create(appContext, documentId, uri, format)
            if (newEngine == null) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "صيغة المستند غير مدعومة.")
                return@launch
            }
            engine = newEngine

            when (val openRes = newEngine.open(password)) {
                is DocumentOpenResult.PasswordRequired -> {
                    _uiState.value = _uiState.value.copy(
                        document = doc,
                        format = format,
                        isLoading = false,
                        passwordRequired = true,
                        wrongPasswordAttempted = openRes.isRetryAfterWrongPassword
                    )
                }
                is DocumentOpenResult.Error -> {
                    if (openRes.isPermissionError) {
                        libraryRepo.markPermissionMissing(documentId, true)
                    }
                    _uiState.value = _uiState.value.copy(
                        document = doc,
                        format = format,
                        isLoading = false,
                        errorMessage = openRes.message,
                        isPermissionError = openRes.isPermissionError
                    )
                }
                is DocumentOpenResult.Success -> {
                    libraryRepo.markDocumentOpened(documentId)
                    libraryRepo.updatePageCount(documentId, openRes.pageCount)

                    val startPage = (initialPage ?: savedProgress?.currentPage ?: 0)
                        .coerceIn(0, (openRes.pageCount - 1).coerceAtLeast(0))

                    pageCache.clear()
                    _uiState.value = _uiState.value.copy(
                        document = doc,
                        format = format,
                        isLoading = false,
                        passwordRequired = false,
                        wrongPasswordAttempted = false,
                        warningMessage = openRes.warningMessage,
                        pageCount = openRes.pageCount,
                        currentPage = startPage,
                        chapters = openRes.chapters,
                        isInversionActive = resolvedInversion,
                        excludeFromGlobalInversion = docPref?.excludeFromGlobalInversion ?: false,
                        readingDirection = resolvedDir,
                        readingBackground = resolvedBg,
                        fontSizeSp = docPref?.fontSizeSp ?: prefs.fontSizeSp,
                        lineSpacing = docPref?.lineSpacing ?: prefs.lineSpacing,
                        twoPageMode = docPref?.twoPageMode ?: false,
                        brightnessLevel = prefs.brightnessLevel,
                        keepScreenOn = prefs.keepScreenOn,
                        autoScrollDurationSeconds = docPref?.autoScrollDurationSeconds ?: prefs.defaultAutoScrollSeconds,
                        totalReadingSeconds = savedProgress?.totalReadingTimeSeconds ?: 0L,
                        recentDocs = recent
                    )
                    // Pre-check current page text / scanned status
                    refreshCurrentPageTextInfo(startPage)
                }
            }
        }
    }

    suspend fun getOrRenderPage(pageIndex: Int, targetWidthPx: Int): RenderedPage? {
        pageCache[pageIndex]?.let { return it }
        val eng = engine ?: return null
        if (pageIndex !in 0 until _uiState.value.pageCount) return null
        return try {
            val rendered = eng.renderPage(pageIndex, targetWidthPx)
            pageCache[pageIndex] = rendered
            // Keep bounded cache of nearby pages (~7 pages) to save memory on large documents
            val keysToDrop = pageCache.keys.filter { kotlin.math.abs(it - pageIndex) > 4 }
            keysToDrop.forEach { pageCache.remove(it) }
            rendered
        } catch (_: Exception) {
            null
        }
    }

    fun onPageChanged(newPageIndex: Int) {
        val clamped = newPageIndex.coerceIn(0, (_uiState.value.pageCount - 1).coerceAtLeast(0))
        if (clamped == _uiState.value.currentPage) return
        _uiState.value = _uiState.value.copy(currentPage = clamped)
        viewModelScope.launch {
            libraryRepo.saveReadingProgress(
                documentId = documentId,
                currentPage = clamped,
                totalPages = _uiState.value.pageCount
            )
            refreshCurrentPageTextInfo(clamped)
        }
    }

    private suspend fun refreshCurrentPageTextInfo(pageIndex: Int) {
        val dbText = libraryRepo.getAllExtractedTexts(documentId).firstOrNull { it.pageNumber == pageIndex }?.text
        val engineText = engine?.extractPageText(pageIndex).orEmpty()
        val combined = dbText?.takeIf { it.isNotBlank() } ?: engineText
        val isPdf = _uiState.value.format == DocumentFormat.PDF
        _uiState.value = _uiState.value.copy(
            currentPageExtractedText = combined,
            scannedPageDetected = isPdf && combined.isBlank()
        )
    }

    fun toggleControls() {
        _uiState.value = _uiState.value.copy(controlsVisible = !_uiState.value.controlsVisible)
    }

    fun setZoom(scale: Float) {
        _uiState.value = _uiState.value.copy(zoomScale = scale.coerceIn(0.8f, 3.5f))
    }

    fun setPageSpacing(dp: Int) {
        _uiState.value = _uiState.value.copy(pageSpacingDp = dp.coerceIn(0, 32))
    }

    fun toggleTwoPageMode() {
        val next = !_uiState.value.twoPageMode
        _uiState.value = _uiState.value.copy(twoPageMode = next)
        saveDocPref { it.copy(twoPageMode = next) }
    }

    fun toggleOrientationLock() {
        _uiState.value = _uiState.value.copy(orientationLocked = !_uiState.value.orientationLocked)
    }

    fun toggleColorInversion() {
        val next = !_uiState.value.isInversionActive
        _uiState.value = _uiState.value.copy(
            isInversionActive = next,
            excludeFromGlobalInversion = if (next) false else _uiState.value.excludeFromGlobalInversion
        )
        saveDocPref {
            it.copy(
                colorInversionOverride = next,
                excludeFromGlobalInversion = if (next) false else it.excludeFromGlobalInversion
            )
        }
    }

    fun toggleExcludeFromGlobalInversion() {
        val nextExclude = !_uiState.value.excludeFromGlobalInversion
        _uiState.value = _uiState.value.copy(
            excludeFromGlobalInversion = nextExclude,
            isInversionActive = if (nextExclude) false else _uiState.value.isInversionActive
        )
        saveDocPref {
            it.copy(
                excludeFromGlobalInversion = nextExclude,
                colorInversionOverride = if (nextExclude) false else it.colorInversionOverride
            )
        }
    }

    fun setReadingDirection(dir: ReadingDirection) {
        _uiState.value = _uiState.value.copy(readingDirection = dir)
        saveDocPref { it.copy(readingDirection = dir.name) }
    }

    fun setReadingBackground(bg: ReadingBackground) {
        _uiState.value = _uiState.value.copy(readingBackground = bg)
        saveDocPref { it.copy(readingBackground = bg.name) }
    }

    fun setFontSize(sizeSp: Float) {
        val clamped = sizeSp.coerceIn(12f, 34f)
        _uiState.value = _uiState.value.copy(fontSizeSp = clamped)
        saveDocPref { it.copy(fontSizeSp = clamped) }
    }

    fun setBrightness(level: Float) {
        _uiState.value = _uiState.value.copy(brightnessLevel = level)
        viewModelScope.launch { prefsRepo.setBrightnessLevel(level) }
    }

    fun saveAutoScrollDuration(seconds: Int) {
        val clamped = seconds.coerceIn(10, 3600)
        _uiState.value = _uiState.value.copy(autoScrollDurationSeconds = clamped)
        saveDocPref { it.copy(autoScrollDurationSeconds = clamped) }
    }

    fun toggleFavorite() {
        viewModelScope.launch {
            libraryRepo.toggleFavorite(documentId, _uiState.value.isFavorite)
        }
    }

    fun addBookmark(label: String) {
        viewModelScope.launch {
            libraryRepo.addBookmark(documentId, _uiState.value.currentPage, label)
        }
    }

    fun addNote(content: String) {
        viewModelScope.launch {
            libraryRepo.addNote(documentId, _uiState.value.currentPage, content)
        }
    }

    fun addHighlight(text: String, colorHex: String) {
        viewModelScope.launch {
            libraryRepo.addHighlight(documentId, _uiState.value.currentPage, text, colorHex)
        }
    }

    fun searchInDocument(query: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(searchQuery = query, isSearching = true)
            if (query.isBlank()) {
                _uiState.value = _uiState.value.copy(searchMatches = emptyList(), activeMatchIndex = -1, isSearching = false)
                return@launch
            }
            val matches = withContext(Dispatchers.IO) {
                val pagesMap = mutableMapOf<Int, String>()
                val dbTexts = libraryRepo.getAllExtractedTexts(documentId).associate { it.pageNumber to it.text }
                val total = _uiState.value.pageCount
                val eng = engine
                for (i in 0 until total) {
                    val text = dbTexts[i]?.takeIf { it.isNotBlank() } ?: eng?.extractPageText(i).orEmpty()
                    if (text.isNotBlank()) {
                        pagesMap[i] = text
                    }
                }
                DocumentSearchEngine.searchAcrossPages(pagesMap, query)
            }
            val firstIdx = if (matches.isNotEmpty()) 0 else -1
            _uiState.value = _uiState.value.copy(
                searchMatches = matches,
                activeMatchIndex = firstIdx,
                isSearching = false
            )
            if (firstIdx >= 0) {
                onPageChanged(matches[firstIdx].pageIndex)
            }
        }
    }

    fun nextSearchMatch() {
        val s = _uiState.value
        val next = DocumentSearchEngine.nextMatchIndex(s.activeMatchIndex, s.searchMatches.size)
        if (next >= 0) {
            _uiState.value = s.copy(activeMatchIndex = next)
            onPageChanged(s.searchMatches[next].pageIndex)
        }
    }

    fun previousSearchMatch() {
        val s = _uiState.value
        val prev = DocumentSearchEngine.previousMatchIndex(s.activeMatchIndex, s.searchMatches.size)
        if (prev >= 0) {
            _uiState.value = s.copy(activeMatchIndex = prev)
            onPageChanged(s.searchMatches[prev].pageIndex)
        }
    }

    fun startArabicOcr(onlyCurrentPage: Boolean) {
        val pdfEngine = engine as? PdfDocumentEngine ?: return
        ocrJob?.cancel()
        ocrJob = viewModelScope.launch {
            val total = _uiState.value.pageCount
            val targetPages = if (onlyCurrentPage) {
                listOf(_uiState.value.currentPage)
            } else {
                (0 until total).toList()
            }

            libraryRepo.saveOcrMetadata(
                OcrMetadataEntity(
                    documentId = documentId,
                    status = "IN_PROGRESS",
                    processedPages = 0,
                    totalPages = targetPages.size,
                    updatedAt = System.currentTimeMillis()
                )
            )

            val result = ocrProcessor.processPages(
                pageIndices = targetPages,
                renderPageBitmap = { idx -> pdfEngine.renderForOcr(idx) },
                onPageRecognized = { idx, text ->
                    libraryRepo.saveExtractedPageText(
                        ExtractedPageTextEntity(
                            documentId = documentId,
                            pageNumber = idx,
                            text = text,
                            sourceType = "OCR",
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            )

            val statusStr = when (result) {
                is OcrState.Completed -> "COMPLETED"
                is OcrState.Cancelled -> "PARTIAL"
                is OcrState.Failed -> "FAILED"
                else -> "NONE"
            }
            libraryRepo.saveOcrMetadata(
                OcrMetadataEntity(
                    documentId = documentId,
                    status = statusStr,
                    processedPages = (result as? OcrState.Completed)?.processedPages ?: 0,
                    totalPages = targetPages.size,
                    lastError = (result as? OcrState.Failed)?.message,
                    updatedAt = System.currentTimeMillis()
                )
            )
            refreshCurrentPageTextInfo(_uiState.value.currentPage)
            _renderedPagesVersion.value++
        }
    }

    fun cancelOcr() {
        ocrProcessor.cancel()
        ocrJob?.cancel()
    }

    private fun saveDocPref(transform: (DocumentPreferenceEntity) -> DocumentPreferenceEntity) {
        viewModelScope.launch {
            val existing = libraryRepo.getDocumentPreference(documentId)
                ?: DocumentPreferenceEntity(documentId = documentId)
            libraryRepo.saveDocumentPreference(transform(existing))
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        ocrJob?.cancel()
        ocrProcessor.cancel()
        viewModelScope.launch {
            val s = _uiState.value
            libraryRepo.saveReadingProgress(
                documentId = documentId,
                currentPage = s.currentPage,
                totalPages = s.pageCount
            )
            engine?.close()
        }
    }

    class Factory(
        private val appContext: Context,
        private val documentId: String,
        private val initialPage: Int?,
        private val libraryRepo: LibraryRepository,
        private val prefsRepo: AppPreferencesRepository,
        private val tessDataManager: TessDataManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ReaderViewModel(appContext, documentId, initialPage, libraryRepo, prefsRepo, tessDataManager) as T
    }
}
