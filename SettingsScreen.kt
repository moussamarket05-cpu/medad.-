package com.medad.reader.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.medad.reader.data.preferences.ReadingBackground
import com.medad.reader.data.preferences.ReadingDirection
import com.medad.reader.data.preferences.ThemeMode
import com.medad.reader.ui.components.formatFileSize
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val ocrInfo by viewModel.ocrModelInfo.collectAsStateWithLifecycle()
    val pendingRestore by viewModel.pendingRestorePayload.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.prepareRestoreFromUri(uri)
    }

    val importOcrLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importOcrModel(uri)
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val canAuthenticateBiometric = remember(context) {
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("الإعدادات") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            item {
                SettingsSectionCard(title = "المظهر والقراءة") {
                    Text("مظهر التطبيق", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.labelAr) }
                            )
                        }
                    }

                    Text("خلفية القراءة الافتراضية", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReadingBackground.entries.forEach { bg ->
                            FilterChip(
                                selected = prefs.readingBackground == bg,
                                onClick = { viewModel.setReadingBackground(bg) },
                                label = { Text(bg.labelAr) }
                            )
                        }
                    }

                    Text("اتجاه التصفح الافتراضي", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReadingDirection.entries.forEach { dir ->
                            FilterChip(
                                selected = prefs.defaultReadingDirection == dir,
                                onClick = { viewModel.setDefaultDirection(dir) },
                                label = { Text(dir.labelAr) }
                            )
                        }
                    }

                    Text("حجم الخط الافتراضي: ${prefs.fontSizeSp.roundToInt()} pt")
                    Slider(
                        value = prefs.fontSizeSp,
                        onValueChange = viewModel::setFontSize,
                        valueRange = 12f..32f
                    )

                    Text("تباعد الأسطر: ${String.format("%.1f", prefs.lineSpacing)}")
                    Slider(
                        value = prefs.lineSpacing,
                        onValueChange = viewModel::setLineSpacing,
                        valueRange = 1.1f..2.4f
                    )

                    SwitchRow(
                        label = "عكس الألوان الكامل افتراضياً",
                        checked = prefs.defaultColorInversion,
                        onCheckedChange = viewModel::setDefaultInversion
                    )
                    SwitchRow(
                        label = "منع إطفاء الشاشة أثناء القراءة",
                        checked = prefs.keepScreenOn,
                        onCheckedChange = viewModel::setKeepScreenOn
                    )
                }
            }

            item {
                SettingsSectionCard(title = "التمرير التلقائي المستمر") {
                    val mins = prefs.defaultAutoScrollSeconds / 60
                    val secs = prefs.defaultAutoScrollSeconds % 60
                    Text("الزمن الافتراضي للمعايرة الداخلية: ${String.format("%02d:%02d", mins, secs)}")
                    Slider(
                        value = prefs.defaultAutoScrollSeconds.toFloat(),
                        onValueChange = { viewModel.setDefaultAutoScrollSeconds(it.roundToInt()) },
                        valueRange = 30f..600f
                    )
                }
            }

            item {
                SettingsSectionCard(title = "الخصوصية والأمان") {
                    SwitchRow(
                        label = "قفل التطبيق بالبصمة / قفل الجهاز",
                        checked = prefs.biometricLockEnabled,
                        enabled = canAuthenticateBiometric,
                        onCheckedChange = viewModel::setBiometricLock
                    )
                    if (!canAuthenticateBiometric) {
                        Text(
                            text = "المصادقة الحيوية غير مفعّلة على هذا الجهاز.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "يعمل مِداد محلياً بالكامل دون حسابات أو إعلانات أو تتبع أو رفع سحابي.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SettingsSectionCard(title = "التعرف الضوئي العربي (Offline OCR)") {
                    Text("المحرك: ${ocrInfo.engineName}")
                    Text("النموذج: ${ocrInfo.modelName} (${ocrInfo.licenseName})")
                    Text(
                        text = if (ocrInfo.isAvailable) {
                            "الحالة: جاهز محلياً (${formatFileSize(ocrInfo.modelSizeBytes)})"
                        } else {
                            "الحالة: غير مثبت محلياً — استورد ملف ara.traineddata للعمل أوفلاين"
                        },
                        color = if (ocrInfo.isAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    OutlinedButton(onClick = { importOcrLauncher.launch(arrayOf("*/*")) }) {
                        Text("استيراد نموذج ara.traineddata محلياً")
                    }
                }
            }

            item {
                SettingsSectionCard(title = "النسخ الاحتياطي والاستعادة (SAF)") {
                    Text(
                        text = "يحفظ الإعدادات والمفضلة والإشارات والملاحظات والتظليلات ومواضع القراءة بصيغة JSON (دون تضمين الملفات الأصلية).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { exportBackupLauncher.launch("medad_backup_v1.json") }) {
                            Text("تصدير نسخة احتياطية")
                        }
                        OutlinedButton(onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) }) {
                            Text("استعادة نسخة")
                        }
                    }
                }
            }
        }
    }

    pendingRestore?.let { payload ->
        AlertDialog(
            onDismissRequest = viewModel::cancelRestore,
            title = { Text("تأكيد استعادة النسخة الاحتياطية") },
            text = {
                Text(
                    "سيتم استبدال الإعدادات والإشارات والملاحظات الحالية ببيانات النسخة الاحتياطية " +
                        "(${payload.documentIndex.size} مستند، ${payload.bookmarks.size} إشارة، ${payload.notes.size} ملاحظة). هل تريد المتابعة؟"
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmRestore) { Text("استعادة") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelRestore) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
