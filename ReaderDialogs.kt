package com.medad.reader.ui.screens.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.medad.reader.autoscroll.AutoScrollState
import com.medad.reader.autoscroll.AutoScrollStatus
import com.medad.reader.data.preferences.ReadingBackground
import com.medad.reader.data.preferences.ReadingDirection
import com.medad.reader.ocr.OcrState
import kotlin.math.roundToInt

@Composable
fun PasswordPromptDialog(
    wrongPasswordAttempted: Boolean,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("مستند PDF محمي بكلمة مرور") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (wrongPasswordAttempted) {
                    Text(
                        text = "كلمة المرور غير صحيحة. يرجى المحاولة مجدداً.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("كلمة المرور") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(password) }) { Text("فتح") }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("إلغاء") }
        }
    )
}

@Composable
fun GoToPageDialog(
    currentPage: Int,
    totalPages: Int,
    onJumpToPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf((currentPage + 1).toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("الانتقال إلى صفحة") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.filter { ch -> ch.isDigit() } },
                label = { Text("رقم الصفحة (1 - $totalPages)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val pageNum = input.toIntOrNull()?.minus(1)?.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                if (pageNum != null) onJumpToPage(pageNum)
                onDismiss()
            }) { Text("انتقال") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
fun ReaderSearchBar(
    query: String,
    matchCount: Int,
    activeMatchIndex: Int,
    onQueryChange: (String) -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("بحث داخل المستند…") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (matchCount > 0) "${activeMatchIndex + 1}/$matchCount" else "0",
                style = MaterialTheme.typography.labelMedium
            )
            IconButton(onClick = onPrev, enabled = matchCount > 0) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "النتيجة السابقة")
            }
            IconButton(onClick = onNext, enabled = matchCount > 0) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "النتيجة التالية")
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "إغلاق البحث")
            }
        }
    }
}

@Composable
fun OcrBannerAndProgress(
    scannedDetected: Boolean,
    ocrState: OcrState,
    onRunCurrentPage: () -> Unit,
    onRunAllPages: () -> Unit,
    onCancel: () -> Unit
) {
    when (ocrState) {
        is OcrState.Running -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "التعرف الضوئي العربي (أوفلاين): صفحة ${ocrState.currentPage} (${ocrState.completedPages + 1}/${ocrState.totalPages})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = onCancel) { Text("إلغاء") }
                    }
                    LinearProgressIndicator(
                        progress = {
                            if (ocrState.totalPages > 0) {
                                ocrState.completedPages.toFloat() / ocrState.totalPages.toFloat()
                            } else 0f
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        is OcrState.Failed -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = ocrState.message,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        else -> {
            if (scannedDetected) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DocumentScanner, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "هذه الصفحة ممسوحة ضوئياً بدون طبقة نصية قابلة للبحث.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onRunCurrentPage) {
                                Text("OCR لهذه الصفحة")
                            }
                            OutlinedButton(onClick = onRunAllPages) {
                                Text("OCR لكل الصفحات")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AutoScrollControlBar(
    autoScrollState: AutoScrollState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onAdjustDuration: (Int) -> Unit,
    onClose: () -> Unit
) {
    val minutes = autoScrollState.durationSeconds / 60
    val seconds = autoScrollState.durationSeconds % 60
    val formattedTime = String.format("%02d:%02d", minutes, seconds)

    Surface(
        tonalElevation = 6.dp,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "التمرير التلقائي المستمر",
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "إخفاء")
                }
            }
            Text(
                text = "الزمن المرجعي: $formattedTime (وحدة معايرة ثابتة داخلية دون توقف)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onAdjustDuration(-15) }) {
                        Icon(Icons.Default.Remove, contentDescription = "تسريع (-15 ثانية)")
                    }
                    Text(formattedTime, style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { onAdjustDuration(15) }) {
                        Icon(Icons.Default.Add, contentDescription = "تبطيء (+15 ثانية)")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (autoScrollState.status) {
                        AutoScrollStatus.STOPPED -> {
                            Button(onClick = onStart) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("بدء")
                            }
                        }
                        AutoScrollStatus.RUNNING -> {
                            OutlinedButton(onClick = onPause) {
                                Icon(Icons.Default.Pause, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("إيقاف مؤقت")
                            }
                            IconButton(onClick = onStop) {
                                Icon(Icons.Default.Stop, contentDescription = "إيقاف")
                            }
                        }
                        AutoScrollStatus.PAUSED -> {
                            Button(onClick = onResume) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("استئناف")
                            }
                            IconButton(onClick = onStop) {
                                Icon(Icons.Default.Stop, contentDescription = "إيقاف")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
    state: ReaderUiState,
    onDismiss: () -> Unit,
    onToggleInversion: () -> Unit,
    onToggleExcludeInversion: () -> Unit,
    onSelectBackground: (ReadingBackground) -> Unit,
    onSelectDirection: (ReadingDirection) -> Unit,
    onToggleTwoPage: () -> Unit,
    onToggleOrientationLock: () -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onSpacingChange: (Int) -> Unit,
    onBrightnessChange: (Float) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("إعدادات القراءة", style = MaterialTheme.typography.titleMedium)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("عكس الألوان الكامل (للصفحات والصور)")
                Switch(checked = state.isInversionActive, onCheckedChange = { onToggleInversion() })
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("استثناء هذا المستند من العكس العام")
                Switch(checked = state.excludeFromGlobalInversion, onCheckedChange = { onToggleExcludeInversion() })
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("قفل اتجاه الشاشة")
                Switch(checked = state.orientationLocked, onCheckedChange = { onToggleOrientationLock() })
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("عرض صفحتين (في الوضع الأفقي)")
                Switch(checked = state.twoPageMode, onCheckedChange = { onToggleTwoPage() })
            }

            Text("خلفية القراءة", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReadingBackground.entries.forEach { bg ->
                    FilterChip(
                        selected = state.readingBackground == bg,
                        onClick = { onSelectBackground(bg) },
                        label = { Text(bg.labelAr) }
                    )
                }
            }

            Text("اتجاه التصفح", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReadingDirection.entries.forEach { dir ->
                    FilterChip(
                        selected = state.readingDirection == dir,
                        onClick = { onSelectDirection(dir) },
                        label = { Text(dir.labelAr) }
                    )
                }
            }

            Text("حجم الخط (للنصوص): ${state.fontSizeSp.roundToInt()} pt")
            Slider(
                value = state.fontSizeSp,
                onValueChange = onFontSizeChange,
                valueRange = 12f..32f
            )

            Text("التباعد بين الصفحات: ${state.pageSpacingDp} dp")
            Slider(
                value = state.pageSpacingDp.toFloat(),
                onValueChange = { onSpacingChange(it.roundToInt()) },
                valueRange = 0f..32f
            )

            val brightnessVal = if (state.brightnessLevel < 0f) 0.5f else state.brightnessLevel
            Text("سطوع القارئ: ${(brightnessVal * 100).roundToInt()}%")
            Slider(
                value = brightnessVal,
                onValueChange = onBrightnessChange,
                valueRange = 0.05f..1f
            )

            Text(
                text = "إحصائية الجلسة: ${state.sessionReadingSeconds / 60} د • الإجمالي: ${state.totalReadingSeconds / 60} د",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnotationsSheet(
    state: ReaderUiState,
    onDismiss: () -> Unit,
    onAddBookmark: (String) -> Unit,
    onAddNote: (String) -> Unit,
    onAddHighlight: (String, String) -> Unit,
    onCopyPageText: (String) -> Unit,
    onSharePageText: (String) -> Unit,
    onJumpToPage: (Int) -> Unit
) {
    var noteText by remember { mutableStateOf("") }
    var highlightText by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf("#FFF59D") }
    val highlightPalette = listOf("#FFF59D", "#A5D6A7", "#90CAF9", "#FFAB91")

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            item {
                Text("الإشارات والملاحظات والتظليل (صفحة ${state.currentPage + 1})", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onAddBookmark("صفحة ${state.currentPage + 1}") }) {
                        Text("إضافة إشارة")
                    }
                    if (state.currentPageExtractedText.isNotBlank()) {
                        OutlinedButton(onClick = { onCopyPageText(state.currentPageExtractedText) }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("نسخ النص")
                        }
                        OutlinedButton(onClick = { onSharePageText(state.currentPageExtractedText) }) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("ملاحظة جديدة لهذه الصفحة") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        onAddNote(noteText)
                        noteText = ""
                    },
                    enabled = noteText.isNotBlank()
                ) { Text("حفظ الملاحظة") }
            }

            item {
                OutlinedTextField(
                    value = highlightText,
                    onValueChange = { highlightText = it },
                    label = { Text("نص للتظليل (تظليل مُدار بالتطبيق)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    highlightPalette.forEach { hex ->
                        val c = Color(android.graphics.Color.parseColor(hex))
                        Box(
                            modifier = Modifier
                                .size(if (selectedColor == hex) 30.dp else 24.dp)
                                .background(c, CircleShape)
                                .clickable { selectedColor = hex }
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Button(
                        onClick = {
                            onAddHighlight(highlightText, selectedColor)
                            highlightText = ""
                        },
                        enabled = highlightText.isNotBlank()
                    ) { Text("تظليل") }
                }
            }

            if (state.bookmarks.isNotEmpty()) {
                item { Text("الإشارات (${state.bookmarks.size})", fontWeight = FontWeight.SemiBold) }
                items(state.bookmarks, key = { "bm_${it.id}" }) { bm ->
                    Surface(
                        onClick = {
                            onJumpToPage(bm.pageNumber)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(8.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${bm.label} — صفحة ${bm.pageNumber + 1}",
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            if (state.notes.isNotEmpty()) {
                item { Text("الملاحظات (${state.notes.size})", fontWeight = FontWeight.SemiBold) }
                items(state.notes, key = { "nt_${it.id}" }) { nt ->
                    Surface(
                        onClick = {
                            onJumpToPage(nt.pageNumber)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(8.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(nt.content)
                            Text("صفحة ${nt.pageNumber + 1}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}
