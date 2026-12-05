package com.medad.reader.ui.screens.library

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.medad.reader.data.db.DocumentWithDetails
import com.medad.reader.data.model.DocumentFormat
import com.medad.reader.ui.components.DocumentGridCard
import com.medad.reader.ui.components.DocumentListCard
import com.medad.reader.ui.components.EmptyStateView
import com.medad.reader.ui.components.formatFileSize

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenDocument: (String) -> Unit,
    onOpenBookmarksScreen: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showSortMenu by remember { mutableStateOf(false) }
    var selectedDocForMenu by remember { mutableStateOf<DocumentWithDetails?>(null) }
    var showCreateCollectionDialog by remember { mutableStateOf(false) }
    var docForFolderEdit by remember { mutableStateOf<DocumentWithDetails?>(null) }
    var docForInfo by remember { mutableStateOf<DocumentWithDetails?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importUris(uris) { singleId ->
                if (uris.size == 1) onOpenDocument(singleId)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "مِداد",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "MEDAD • قارئ المستندات",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenBookmarksScreen) {
                        Icon(Icons.Default.Bookmarks, contentDescription = "الإشارات والملاحظات")
                    }
                    IconButton(onClick = { showCreateCollectionDialog = true }) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = "إنشاء مجلد")
                    }
                    IconButton(onClick = { viewModel.toggleGridLayout() }) {
                        Icon(
                            imageVector = if (state.isGridLayout) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                            contentDescription = "تبديل العرض"
                        )
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "ترتيب")
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            SortOption.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (opt == state.sortOption) "✓ ${opt.labelAr}" else opt.labelAr
                                        )
                                    },
                                    onClick = {
                                        viewModel.onSelectSort(opt)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { importLauncher.launch(DocumentFormat.supportedMimeTypes) }
            ) {
                Icon(Icons.Default.Add, contentDescription = "استيراد مستندات")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                placeholder = { Text("ابحث في المكتبة باسم الملف…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "مسح البحث")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            // Categories / Collections chips
            val defaultCategories = listOf("كتب", "دراسة", "عمل", "عام")
            val allChips = (defaultCategories + state.collections.map { it.name }).distinct()
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.selectedCategory == null,
                    onClick = { viewModel.onSelectCategory(null) },
                    label = { Text("الكل (${state.documents.size})") }
                )
                allChips.forEach { cat ->
                    FilterChip(
                        selected = state.selectedCategory == cat,
                        onClick = { viewModel.onSelectCategory(cat) },
                        label = { Text(cat) }
                    )
                }
            }

            if (state.documents.isEmpty()) {
                EmptyStateView(
                    title = "المكتبة فارغة",
                    subtitle = "اضغط على زر (+) لاستيراد ملفات PDF أو DOCX أو EPUB أو TXT من جهازك."
                )
            } else if (state.isGridLayout) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(160.dp),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.documents, key = { it.id }) { doc ->
                        DocumentGridCard(
                            doc = doc,
                            onClick = { onOpenDocument(doc.id) },
                            onToggleFavorite = { viewModel.toggleFavorite(doc) },
                            onMenuClick = { selectedDocForMenu = doc }
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 88.dp, start = 16.dp, end = 16.dp, top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (state.recentDocuments.isNotEmpty() && state.searchQuery.isBlank() && state.selectedCategory == null) {
                        item {
                            Text(
                                text = "متابعة القراءة",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(state.recentDocuments.take(6), key = { "recent_${it.id}" }) { recentDoc ->
                                    Surface(
                                        onClick = { onOpenDocument(recentDoc.id) },
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.width(170.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = recentDoc.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "صفحة ${(recentDoc.currentPage ?: 0) + 1} من ${recentDoc.pageCount}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }

                    items(state.documents, key = { it.id }) { doc ->
                        DocumentListCard(
                            doc = doc,
                            onClick = { onOpenDocument(doc.id) },
                            onToggleFavorite = { viewModel.toggleFavorite(doc) },
                            onMenuClick = { selectedDocForMenu = doc }
                        )
                    }
                }
            }
        }
    }

    // Document options bottom sheet
    selectedDocForMenu?.let { doc ->
        ModalBottomSheet(onDismissRequest = { selectedDocForMenu = null }) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                SheetActionItem(if (doc.isPinned) "إلغاء التثبيت" else "تثبيت في الأعلى") {
                    viewModel.togglePinned(doc)
                    selectedDocForMenu = null
                }
                SheetActionItem("تصنيف / مجلد") {
                    docForFolderEdit = doc
                    selectedDocForMenu = null
                }
                SheetActionItem("معلومات الملف") {
                    docForInfo = doc
                    selectedDocForMenu = null
                }
                SheetActionItem("مشاركة المستند") {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "*/*"
                        putExtra(Intent.EXTRA_STREAM, doc.uriString.toUri())
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(shareIntent, "مشاركة المستند"))
                    }
                    selectedDocForMenu = null
                }
                SheetActionItem("إزالة من المكتبة (دون حذف الملف الأصلي)") {
                    viewModel.removeFromLibrary(doc.id)
                    selectedDocForMenu = null
                }
            }
        }
    }

    if (showCreateCollectionDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateCollectionDialog = false },
            title = { Text("إنشاء مجموعة جديدة") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم المجموعة أو المجلد") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.createCollection(name)
                    showCreateCollectionDialog = false
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateCollectionDialog = false }) { Text("إلغاء") }
            }
        )
    }

    docForFolderEdit?.let { doc ->
        var category by remember { mutableStateOf(doc.category) }
        var folder by remember { mutableStateOf(doc.folderName.orEmpty()) }
        AlertDialog(
            onDismissRequest = { docForFolderEdit = null },
            title = { Text("تنظيم المستند") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("التصنيف") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = folder,
                        onValueChange = { folder = it },
                        label = { Text("اسم المجلد (اختياري)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updateCategoryAndFolder(doc.id, category.ifBlank { "عام" }, folder)
                    docForFolderEdit = null
                }) { Text("تطبيق") }
            },
            dismissButton = {
                TextButton(onClick = { docForFolderEdit = null }) { Text("إلغاء") }
            }
        )
    }

    docForInfo?.let { doc ->
        val fmt = runCatching { DocumentFormat.valueOf(doc.format) }.getOrDefault(DocumentFormat.UNKNOWN)
        AlertDialog(
            onDismissRequest = { docForInfo = null },
            title = { Text("تفاصيل المستند") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("الاسم: ${doc.title}")
                    Text("الصيغة: ${fmt.displayNameAr}")
                    Text("الحجم: ${formatFileSize(doc.fileSizeBytes)}")
                    Text("عدد الصفحات: ${doc.pageCount}")
                    Text("التصنيف: ${doc.category}")
                    if (!doc.folderName.isNullOrBlank()) {
                        Text("المجلد: ${doc.folderName}")
                    }
                    Text("إجمالي وقت القراءة: ${(doc.totalReadingTimeSeconds ?: 0L) / 60} دقيقة")
                }
            },
            confirmButton = {
                TextButton(onClick = { docForInfo = null }) { Text("إغلاق") }
            }
        )
    }
}

@Composable
private fun SheetActionItem(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
        )
    }
}
