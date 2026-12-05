package com.medad.reader

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.medad.reader.data.repository.ImportResult
import com.medad.reader.ui.screens.bookmarks.BookmarksNotesScreen
import com.medad.reader.ui.screens.favorites.FavoritesScreen
import com.medad.reader.ui.screens.favorites.RecentScreen
import com.medad.reader.ui.screens.library.LibraryScreen
import com.medad.reader.ui.screens.library.LibraryViewModel
import com.medad.reader.ui.screens.reader.ReaderScreen
import com.medad.reader.ui.screens.reader.ReaderViewModel
import com.medad.reader.ui.screens.settings.SettingsScreen
import com.medad.reader.ui.screens.settings.SettingsViewModel
import com.medad.reader.ui.theme.MedadTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private val incomingDocId = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        val appContainer = (application as MedadApplication).container

        setContent {
            val prefs by appContainer.preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = com.medad.reader.data.preferences.AppPreferences()
            )
            var isUnlocked by remember { mutableStateOf(false) }
            var biometricChecked by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                val snapshot = appContainer.preferencesRepository.preferencesFlow.first()
                if (!snapshot.biometricLockEnabled) {
                    isUnlocked = true
                    biometricChecked = true
                } else {
                    biometricChecked = true
                    triggerBiometricPrompt(
                        onSuccess = { isUnlocked = true },
                        onFailure = { isUnlocked = false }
                    )
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MedadTheme(themeMode = prefs.themeMode) {
                    if (!biometricChecked) {
                        Box(modifier = Modifier.fillMaxSize())
                    } else if (!isUnlocked) {
                        LockScreen(
                            onUnlockClick = {
                                triggerBiometricPrompt(
                                    onSuccess = { isUnlocked = true },
                                    onFailure = { isUnlocked = false }
                                )
                            }
                        )
                    } else {
                        MedadRootNavigation(
                            container = appContainer,
                            incomingDocIdFlow = incomingDocId,
                            onConsumedIncomingDoc = { incomingDocId.value = null }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            else -> null
        }
        if (uri != null) {
            val appContainer = (application as MedadApplication).container
            lifecycleScope.launch {
                val res = appContainer.libraryRepository.importUri(uri, persistPermission = intent.action == Intent.ACTION_VIEW)
                if (res is ImportResult.Success) {
                    incomingDocId.value = res.document.id
                }
            }
        }
    }

    private fun triggerBiometricPrompt(onSuccess: () -> Unit, onFailure: () -> Unit) {
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onFailure()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("فتح مِداد")
            .setSubtitle("استخدم البصمة أو قفل الجهاز للمتابعة")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun LockScreen(onUnlockClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("مِداد مقفل", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = onUnlockClick) {
                Text("فتح القفل")
            }
        }
    }
}

@Composable
private fun MedadRootNavigation(
    container: AppContainer,
    incomingDocIdFlow: MutableStateFlow<String?>,
    onConsumedIncomingDoc: () -> Unit
) {
    val navController = rememberNavController()
    val libraryVm: LibraryViewModel = viewModel(
        factory = LibraryViewModel.Factory(container.libraryRepository, container.preferencesRepository)
    )
    val incomingDocId by incomingDocIdFlow.collectAsStateWithLifecycle()

    LaunchedEffect(incomingDocId) {
        incomingDocId?.let { id ->
            navController.navigate("reader/$id")
            onConsumedIncomingDoc()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in setOf("library", "favorites", "recent", "settings")

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == "library",
                        onClick = { navController.navigate("library") { launchSingleTop = true } },
                        icon = { Icon(Icons.Default.LibraryBooks, contentDescription = null) },
                        label = { Text("المكتبة") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == "favorites",
                        onClick = { navController.navigate("favorites") { launchSingleTop = true } },
                        icon = { Icon(Icons.Default.Favorite, contentDescription = null) },
                        label = { Text("المفضلة") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == "recent",
                        onClick = { navController.navigate("recent") { launchSingleTop = true } },
                        icon = { Icon(Icons.Default.History, contentDescription = null) },
                        label = { Text("الأخيرة") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == "settings",
                        onClick = { navController.navigate("settings") { launchSingleTop = true } },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text("الإعدادات") }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "library",
            modifier = Modifier.padding(innerPadding)
        ) {
            composable("library") {
                LibraryScreen(
                    viewModel = libraryVm,
                    onOpenDocument = { docId -> navController.navigate("reader/$docId") },
                    onOpenBookmarksScreen = { navController.navigate("bookmarks") }
                )
            }
            composable("favorites") {
                FavoritesScreen(
                    viewModel = libraryVm,
                    onOpenDocument = { docId -> navController.navigate("reader/$docId") }
                )
            }
            composable("recent") {
                RecentScreen(
                    viewModel = libraryVm,
                    onOpenDocument = { docId -> navController.navigate("reader/$docId") }
                )
            }
            composable("settings") {
                val settingsVm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(
                        container.preferencesRepository,
                        container.backupManager,
                        container.tessDataManager
                    )
                )
                SettingsScreen(viewModel = settingsVm)
            }
            composable("bookmarks") {
                BookmarksNotesScreen(
                    libraryRepo = container.libraryRepository,
                    onBack = { navController.popBackStack() },
                    onNavigateToPage = { docId, page ->
                        navController.navigate("reader/$docId?page=$page")
                    }
                )
            }
            composable(
                route = "reader/{docId}?page={page}",
                arguments = listOf(
                    navArgument("docId") { type = NavType.StringType },
                    navArgument("page") {
                        type = NavType.IntType
                        defaultValue = -1
                    }
                )
            ) { backStackEntry ->
                val docId = backStackEntry.arguments?.getString("docId") ?: return@composable
                val pageArg = backStackEntry.arguments?.getInt("page")?.takeIf { it >= 0 }
                val readerVm: ReaderViewModel = viewModel(
                    key = "reader_${docId}_${pageArg ?: "last"}",
                    factory = ReaderViewModel.Factory(
                        appContext = navController.context.applicationContext,
                        documentId = docId,
                        initialPage = pageArg,
                        libraryRepo = container.libraryRepository,
                        prefsRepo = container.preferencesRepository,
                        tessDataManager = container.tessDataManager
                    )
                )
                ReaderScreen(
                    viewModel = readerVm,
                    onBack = { navController.popBackStack() },
                    onSwitchDocument = { nextId ->
                        navController.navigate("reader/$nextId") {
                            popUpTo("library")
                        }
                    }
                )
            }
        }
    }
}
