package com.medad.reader.ui.screens.reader

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.BitmapFactory
import android.view.WindowManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.medad.reader.autoscroll.AutoScrollCalculator
import com.medad.reader.autoscroll.AutoScrollController
import com.medad.reader.autoscroll.AutoScrollStatus
import com.medad.reader.data.preferences.ReadingDirection
import com.medad.reader.engine.common.RenderedPage
import com.medad.reader.ui.components.FullInversionColorFilter
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onBack: () -> Unit,
    onSwitchDocument: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pagesVersion by viewModel.renderedPagesVersion.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    var showSearchBar by remember { mutableStateOf(false) }
    var showGoToPage by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showAnnotationsSheet by remember { mutableStateOf(false) }
    var showAutoScrollBar by remember { mutableStateOf(false) }
    var showChaptersAndDocsSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.currentPage)
    val pagerState = rememberPagerState(initialPage = state.currentPage) { state.pageCount.coerceAtLeast(1) }

    // Sync window flags: keepScreenOn, brightness, and orientation lock
    DisposableEffect(state.keepScreenOn, state.brightnessLevel, state.orientationLocked) {
        val window = activity?.window
        if (window != null) {
            if (state.keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            val lp = window.attributes
            lp.screenBrightness = state.brightnessLevel
            window.attributes = lp
        }
        if (activity != null) {
            activity.requestedOrientation = if (state.orientationLocked) {
                ActivityInfo.SCREEN_ORIENTATION_LOCKED
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.let { act ->
                val lp = act.window.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                act.window.attributes = lp
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // Continuous Auto-Scroll Controller with internal 5-page calibration window
    val autoScrollController = remember(listState) {
        AutoScrollController(
            scope = scope,
            measureFivePageWindowPx = {
                val visible = listState.layoutInfo.visibleItemsInfo
                if (visible.isEmpty()) {
                    3200f to AutoScrollCalculator.INTERNAL_CALIBRATION_PAGES
                } else {
                    val sample = visible.take(AutoScrollCalculator.INTERNAL_CALIBRATION_PAGES)
                    val avgItemHeight = sample.sumOf { it.size }.toFloat() / sample.size.toFloat()
                    val spacingPx = listState.layoutInfo.mainAxisItemSpacing.toFloat()
                    val fivePageWindowPx = (avgItemHeight + spacingPx) * AutoScrollCalculator.INTERNAL_CALIBRATION_PAGES
                    fivePageWindowPx to AutoScrollCalculator.INTERNAL_CALIBRATION_PAGES
                }
            },
            scrollByPx = { delta -> listState.scrollBy(delta) },
            canScrollForward = { listState.canScrollForward }
        )
    }
    val autoScrollState by autoScrollController.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.autoScrollDurationSeconds) {
        autoScrollController.setDurationSeconds(state.autoScrollDurationSeconds)
    }

    // Track current page from vertical list
    LaunchedEffect(listState, state.readingDirection) {
        if (state.readingDirection == ReadingDirection.VERTICAL) {
            snapshotFlow { listState.firstVisibleItemIndex }
                .distinctUntilChanged()
                .collect { idx -> viewModel.onPageChanged(idx) }
        }
    }

    // Track current page from horizontal pager
    LaunchedEffect(pagerState, state.readingDirection) {
        if (state.readingDirection == ReadingDirection.HORIZONTAL) {
            snapshotFlow { pagerState.currentPage }
                .distinctUntilChanged()
                .collect { idx -> viewModel.onPageChanged(idx) }
        }
    }

    // Jump when currentPage changes programmatically (e.g. search match, go-to-page, restored position)
    LaunchedEffect(state.currentPage, state.isLoading) {
        if (!state.isLoading) {
            if (state.readingDirection == ReadingDirection.VERTICAL &&
                kotlin.math.abs(listState.firstVisibleItemIndex - state.currentPage) > 0 &&
                autoScrollState.status != AutoScrollStatus.RUNNING
            ) {
                listState.scrollToItem(state.currentPage)
            } else if (state.readingDirection == ReadingDirection.HORIZONTAL &&
                pagerState.currentPage != state.currentPage
            ) {
                pagerState.scrollToPage(state.currentPage)
            }
        }
    }

    val bgColor = if (state.isInversionActive) {
        Color(0xFF101214)
    } else {
        Color(state.readingBackground.colorHex)
    }
    val textColor = if (state.isInversionActive) {
        Color(0xFFEAE6DF)
    } else {
        Color(state.readingBackground.textColorHex)
    }

    Scaffold(
        containerColor = bgColor,
        topBar = {
            AnimatedVisibility(visible = state.controlsVisible) {
                Column {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = state.document?.title ?: "مِداد",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "صفحة ${state.currentPage + 1} من ${state.pageCount}",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.clickable { showGoToPage = true }
                                )
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                            }
                        },
                        actions = {
                            IconButton(onClick = { showSearchBar = !showSearchBar }) {
                                Icon(Icons.Default.Search, contentDescription = "بحث")
                            }
                            IconButton(onClick = { viewModel.toggleColorInversion() }) {
                                Icon(Icons.Default.InvertColors, contentDescription = "عكس الألوان")
                            }
                            IconButton(onClick = { viewModel.toggleFavorite() }) {
                                Icon(
                                    imageVector = if (state.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "مفضلة"
                                )
                            }
                            IconButton(onClick = { showChaptersAndDocsSheet = true }) {
                                Icon(Icons.Default.List, contentDescription = "الفصول والمستندات")
                            }
                        }
                    )
                    if (showSearchBar) {
                        ReaderSearchBar(
                            query = state.searchQuery,
                            matchCount = state.searchMatches.size,
                            activeMatchIndex = state.activeMatchIndex,
                            onQueryChange = viewModel::searchInDocument,
                            onNext = viewModel::nextSearchMatch,
                            onPrev = viewModel::previousSearchMatch,
                            onClose = { showSearchBar = false }
                        )
                    }
                }
            }
        },
        bottomBar = {
            Column {
                if (showAutoScrollBar) {
                    AutoScrollControlBar(
                        autoScrollState = autoScrollState,
                        onStart = {
                            if (state.readingDirection != ReadingDirection.VERTICAL) {
                                viewModel.setReadingDirection(ReadingDirection.VERTICAL)
                            }
                            autoScrollController.start(state.autoScrollDurationSeconds)
                        },
                        onPause = { autoScrollController.pause() },
                        onResume = { autoScrollController.resume() },
                        onStop = { autoScrollController.stop() },
                        onAdjustDuration = { delta ->
                            autoScrollController.adjustDurationBy(delta)
                            viewModel.saveAutoScrollDuration(autoScrollController.state.value.durationSeconds)
                        },
                        onClose = { showAutoScrollBar = false }
                    )
                }
                AnimatedVisibility(visible = state.controlsVisible) {
                    BottomAppBar {
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(onClick = { showAnnotationsSheet = true }) {
                                Icon(Icons.Default.BookmarkAdd, contentDescription = "إشارة وملاحظة")
                            }
                            IconButton(onClick = { showAutoScrollBar = !showAutoScrollBar }) {
                                Icon(Icons.Default.PlayCircleOutline, contentDescription = "تمرير تلقائي")
                            }
                            IconButton(onClick = { viewModel.setZoom(state.zoomScale - 0.2f) }) {
                                Icon(Icons.Default.ZoomOut, contentDescription = "تصغير")
                            }
                            TextButton(onClick = { showGoToPage = true }) {
                                Text("${state.currentPage + 1}/${state.pageCount}")
                            }
                            IconButton(onClick = { viewModel.setZoom(state.zoomScale + 0.2f) }) {
                                Icon(Icons.Default.ZoomIn, contentDescription = "تكبير")
                            }
                            IconButton(onClick = { showSettingsSheet = true }) {
                                Icon(Icons.Default.Tune, contentDescription = "إعدادات القراءة")
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { viewModel.toggleControls() })
                }
        ) {
            when {
                state.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.errorMessage != null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                    ) {
                        Text(state.errorMessage.orEmpty(), color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(onClick = onBack) { Text("العودة إلى المكتبة") }
                    }
                }
                else -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        state.warningMessage?.let { warn ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = warn,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        OcrBannerAndProgress(
                            scannedDetected = state.scannedPageDetected,
                            ocrState = state.ocrState,
                            onRunCurrentPage = { viewModel.startArabicOcr(onlyCurrentPage = true) },
                            onRunAllPages = { viewModel.startArabicOcr(onlyCurrentPage = false) },
                            onCancel = viewModel::cancelOcr
                        )

                        val screenWidthPx = with(LocalDensity.current) {
                            LocalConfiguration.current.screenWidthDp.dp.roundToPx()
                        }

                        if (state.readingDirection == ReadingDirection.VERTICAL) {
                            LazyColumn(
                                state = listState,
                                verticalArrangement = Arrangement.spacedBy(state.pageSpacingDp.dp),
                                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(
                                        scaleX = state.zoomScale,
                                        scaleY = state.zoomScale
                                    )
                            ) {
                                items(state.pageCount, key = { "${it}_$pagesVersion" }) { pageIdx ->
                                    PageRendererItem(
                                        pageIndex = pageIdx,
                                        targetWidthPx = screenWidthPx,
                                        state = state,
                                        viewModel = viewModel,
                                        bgColor = bgColor,
                                        textColor = textColor,
                                        onToggleControls = { viewModel.toggleControls() }
                                    )
                                }
                            }
                        } else {
                            val isLandscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
                            val spreadTwoPages = state.twoPageMode && isLandscape && state.pageCount > 1
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(
                                        scaleX = state.zoomScale,
                                        scaleY = state.zoomScale
                                    )
                            ) { pageIdx ->
                                if (spreadTwoPages && pageIdx + 1 < state.pageCount) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(state.pageSpacingDp.dp),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(8.dp)
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            PageRendererItem(pageIdx, screenWidthPx / 2, state, viewModel, bgColor, textColor) {
                                                viewModel.toggleControls()
                                            }
                                        }
                                        Box(modifier = Modifier.weight(1f)) {
                                            PageRendererItem(pageIdx + 1, screenWidthPx / 2, state, viewModel, bgColor, textColor) {
                                                viewModel.toggleControls()
                                            }
                                        }
                                    }
                                } else {
                                    Box(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                                        PageRendererItem(pageIdx, screenWidthPx, state, viewModel, bgColor, textColor) {
                                            viewModel.toggleControls()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.passwordRequired) {
        PasswordPromptDialog(
            wrongPasswordAttempted = state.wrongPasswordAttempted,
            onSubmit = { pwd -> viewModel.loadDocument(pwd) },
            onCancel = onBack
        )
    }

    if (showGoToPage) {
        GoToPageDialog(
            currentPage = state.currentPage,
            totalPages = state.pageCount,
            onJumpToPage = { target ->
                viewModel.onPageChanged(target)
                scope.launch {
                    if (state.readingDirection == ReadingDirection.VERTICAL) {
                        listState.scrollToItem(target)
                    } else {
                        pagerState.scrollToPage(target)
                    }
                }
            },
            onDismiss = { showGoToPage = false }
        )
    }

    if (showSettingsSheet) {
        ReaderSettingsSheet(
            state = state,
            onDismiss = { showSettingsSheet = false },
            onToggleInversion = viewModel::toggleColorInversion,
            onToggleExcludeInversion = viewModel::toggleExcludeFromGlobalInversion,
            onSelectBackground = viewModel::setReadingBackground,
            onSelectDirection = viewModel::setReadingDirection,
            onToggleTwoPage = viewModel::toggleTwoPageMode,
            onToggleOrientationLock = viewModel::toggleOrientationLock,
            onFontSizeChange = viewModel::setFontSize,
            onSpacingChange = viewModel::setPageSpacing,
            onBrightnessChange = viewModel::setBrightness
        )
    }

    if (showAnnotationsSheet) {
        AnnotationsSheet(
            state = state,
            onDismiss = { showAnnotationsSheet = false },
            onAddBookmark = viewModel::addBookmark,
            onAddNote = viewModel::addNote,
            onAddHighlight = viewModel::addHighlight,
            onCopyPageText = { txt ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("MEDAD Text", txt))
                Toast.makeText(context, "تم نسخ النص", Toast.LENGTH_SHORT).show()
            },
            onSharePageText = { txt ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, txt)
                }
                runCatching { context.startActivity(Intent.createChooser(intent, "مشاركة النص")) }
            },
            onJumpToPage = { page -> viewModel.onPageChanged(page) }
        )
    }

    if (showChaptersAndDocsSheet) {
        ModalBottomSheet(onDismissRequest = { showChaptersAndDocsSheet = false }) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.chapters.isNotEmpty()) {
                    item { Text("فصول الكتاب", style = MaterialTheme.typography.titleMedium) }
                    items(state.chapters, key = { "ch_${it.index}" }) { ch ->
                        Surface(
                            onClick = {
                                viewModel.onPageChanged(ch.pageIndex)
                                showChaptersAndDocsSheet = false
                            },
                            shape = RoundedCornerShape(8.dp),
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(ch.title, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
                if (state.recentDocs.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("التبديل بين المستندات المفتوحة", style = MaterialTheme.typography.titleMedium)
                    }
                    items(state.recentDocs, key = { "doc_${it.id}" }) { doc ->
                        Surface(
                            onClick = {
                                showChaptersAndDocsSheet = false
                                onSwitchDocument(doc.id)
                            },
                            shape = RoundedCornerShape(8.dp),
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(doc.title, modifier = Modifier.padding(12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PageRendererItem(
    pageIndex: Int,
    targetWidthPx: Int,
    state: ReaderUiState,
    viewModel: ReaderViewModel,
    bgColor: Color,
    textColor: Color,
    onToggleControls: () -> Unit
) {
    val renderedPage by produceState<RenderedPage?>(
        initialValue = null,
        key1 = pageIndex,
        key2 = targetWidthPx
    ) {
        value = viewModel.getOrRenderPage(pageIndex, targetWidthPx)
    }

    when (val page = renderedPage) {
        null -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        is RenderedPage.BitmapPage -> {
            val ratio = if (page.heightPx > 0) page.widthPx.toFloat() / page.heightPx.toFloat() else 0.707f
            Card(
                shape = RoundedCornerShape(6.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    bitmap = page.bitmap.asImageBitmap(),
                    contentDescription = "صفحة ${pageIndex + 1}",
                    contentScale = ContentScale.FillWidth,
                    colorFilter = if (state.isInversionActive) FullInversionColorFilter else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onToggleControls
                        )
                )
            }
        }
        is RenderedPage.TextPage -> {
            Surface(
                color = bgColor,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            ) {
                SelectionContainer {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        page.paragraphs.forEach { para ->
                            if (para.imagePath != null) {
                                val bmp = remember(para.imagePath) {
                                    runCatching { BitmapFactory.decodeFile(para.imagePath) }.getOrNull()
                                }
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "صورة مضمنة",
                                        contentScale = ContentScale.FillWidth,
                                        colorFilter = if (state.isInversionActive) FullInversionColorFilter else null,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else if (para.text.isNotBlank()) {
                                val dir = if (para.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                                CompositionLocalProvider(LocalLayoutDirection provides dir) {
                                    Text(
                                        text = para.text,
                                        color = textColor,
                                        fontSize = if (para.isHeading) (state.fontSizeSp + 4).sp else state.fontSizeSp.sp,
                                        lineHeight = (state.fontSizeSp * state.lineSpacing).sp,
                                        fontWeight = if (para.isHeading || para.isBold) FontWeight.Bold else FontWeight.Normal,
                                        fontStyle = if (para.isItalic) FontStyle.Italic else FontStyle.Normal,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        is RenderedPage.HtmlPage -> {
            val cssInversion = if (state.isInversionActive) {
                "html { filter: invert(1) hue-rotate(180deg); background: #101214; } img { filter: none; }"
            } else {
                ""
            }
            val bgHex = String.format("#%06X", 0xFFFFFF and state.readingBackground.colorHex.toInt())
            val fgHex = String.format("#%06X", 0xFFFFFF and state.readingBackground.textColorHex.toInt())
            val styledHtml = page.sanitizedHtml.replace(
                "</style>",
                "body { background-color: $bgHex; color: $fgHex; font-size: ${state.fontSizeSp}px; line-height: ${state.lineSpacing}; } $cssInversion </style>"
            )

            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = false
                        settings.allowFileAccess = true
                        settings.allowContentAccess = false
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val url = request?.url?.toString()?.lowercase().orEmpty()
                                if (url.startsWith("http://") || url.startsWith("https://")) {
                                    return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                                }
                                return super.shouldInterceptRequest(view, request)
                            }
                        }
                    }
                },
                update = { webView ->
                    webView.loadDataWithBaseURL(
                        page.baseUrl ?: "about:blank",
                        styledHtml,
                        "text/html",
                        "UTF-8",
                        null
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(620.dp)
            )
        }
    }
}
