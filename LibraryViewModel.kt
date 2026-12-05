package com.medad.reader.ui.screens.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.medad.reader.data.db.DocumentWithDetails
import com.medad.reader.data.db.UserCollectionEntity
import com.medad.reader.data.preferences.AppPreferences
import com.medad.reader.data.preferences.AppPreferencesRepository
import com.medad.reader.data.repository.ImportResult
import com.medad.reader.data.repository.LibraryRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SortOption(val labelAr: String) {
    IMPORT_DATE("تاريخ الإضافة"),
    NAME("الاسم"),
    LAST_OPENED("آخر قراءة"),
    FILE_SIZE("حجم الملف")
}

data class LibraryUiState(
    val documents: List<DocumentWithDetails> = emptyList(),
    val recentDocuments: List<DocumentWithDetails> = emptyList(),
    val favoriteDocuments: List<DocumentWithDetails> = emptyList(),
    val collections: List<UserCollectionEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val sortOption: SortOption = SortOption.IMPORT_DATE,
    val isGridLayout: Boolean = false
)

class LibraryViewModel(
    private val libraryRepo: LibraryRepository,
    private val prefsRepo: AppPreferencesRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<String?>(null)
    private val sortOption = MutableStateFlow(SortOption.IMPORT_DATE)

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<LibraryUiState> = combine(
        libraryRepo.observeAllDocuments(),
        libraryRepo.observeRecent(),
        libraryRepo.observeFavorites(),
        libraryRepo.observeCollections(),
        combine(searchQuery, selectedCategory, sortOption, prefsRepo.preferencesFlow) { q, cat, sort, prefs ->
            FilterParams(q, cat, sort, prefs)
        }
    ) { allDocs, recent, favs, collections, params ->
        val filtered = allDocs
            .filter { doc ->
                val matchesQuery = params.query.isBlank() ||
                    doc.title.contains(params.query, ignoreCase = true)
                val matchesCat = params.category == null ||
                    doc.category == params.category ||
                    doc.folderName == params.category
                matchesQuery && matchesCat
            }
            .let { list ->
                when (params.sort) {
                    SortOption.NAME -> list.sortedWith(compareByDescending<DocumentWithDetails> { it.isPinned }.thenBy { it.title.lowercase() })
                    SortOption.IMPORT_DATE -> list.sortedWith(compareByDescending<DocumentWithDetails> { it.isPinned }.thenByDescending { it.importedAt })
                    SortOption.LAST_OPENED -> list.sortedWith(compareByDescending<DocumentWithDetails> { it.isPinned }.thenByDescending { it.lastOpenedAt ?: 0L })
                    SortOption.FILE_SIZE -> list.sortedWith(compareByDescending<DocumentWithDetails> { it.isPinned }.thenByDescending { it.fileSizeBytes })
                }
            }

        LibraryUiState(
            documents = filtered,
            recentDocuments = recent,
            favoriteDocuments = favs,
            collections = collections,
            searchQuery = params.query,
            selectedCategory = params.category,
            sortOption = params.sort,
            isGridLayout = params.prefs.isGridLayout
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    private data class FilterParams(
        val query: String,
        val category: String?,
        val sort: SortOption,
        val prefs: AppPreferences
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onSelectCategory(category: String?) {
        selectedCategory.value = if (selectedCategory.value == category) null else category
    }

    fun onSelectSort(option: SortOption) {
        sortOption.value = option
    }

    fun toggleGridLayout() {
        viewModelScope.launch {
            val current = uiState.value.isGridLayout
            prefsRepo.setGridLayout(!current)
        }
    }

    fun importUris(uris: List<Uri>, onOpenSingle: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            var successCount = 0
            var lastDocId: String? = null
            var unsupportedCount = 0
            for (uri in uris) {
                when (val res = libraryRepo.importUri(uri)) {
                    is ImportResult.Success -> {
                        successCount++
                        lastDocId = res.document.id
                    }
                    is ImportResult.UnsupportedFormat -> unsupportedCount++
                    is ImportResult.Failure -> _events.emit(res.reason)
                }
            }
            if (successCount == 1 && lastDocId != null && onOpenSingle != null) {
                onOpenSingle(lastDocId)
            } else if (successCount > 0) {
                _events.emit("تمت إضافة $successCount مستند إلى المكتبة.")
            }
            if (unsupportedCount > 0) {
                _events.emit("تم تجاهل $unsupportedCount ملف بصيغة غير مدعومة.")
            }
        }
    }

    fun toggleFavorite(doc: DocumentWithDetails) {
        viewModelScope.launch {
            libraryRepo.toggleFavorite(doc.id, doc.isFavorite)
        }
    }

    fun togglePinned(doc: DocumentWithDetails) {
        viewModelScope.launch {
            libraryRepo.setPinned(doc.id, !doc.isPinned)
        }
    }

    fun updateCategoryAndFolder(docId: String, category: String, folderName: String?) {
        viewModelScope.launch {
            libraryRepo.updateCategoryAndFolder(docId, category, folderName)
        }
    }

    fun createCollection(name: String) {
        viewModelScope.launch {
            libraryRepo.createCollection(name)
        }
    }

    fun removeFromLibrary(docId: String) {
        viewModelScope.launch {
            libraryRepo.removeFromLibrary(docId)
            _events.emit("تمت إزالة المستند من المكتبة (الملف الأصلي لم يُحذف).")
        }
    }

    class Factory(
        private val libraryRepo: LibraryRepository,
        private val prefsRepo: AppPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LibraryViewModel(libraryRepo, prefsRepo) as T
    }
}
