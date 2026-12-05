package com.medad.reader.ui.screens.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.medad.reader.ui.components.DocumentListCard
import com.medad.reader.ui.components.EmptyStateView
import com.medad.reader.ui.screens.library.LibraryViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    viewModel: LibraryViewModel,
    onOpenDocument: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("المفضلة") })
        }
    ) { innerPadding ->
        if (state.favoriteDocuments.isEmpty()) {
            EmptyStateView(
                title = "لا توجد مستندات مفضلة",
                subtitle = "اضغط على أيقونة القلب بجانب أي مستند لإضافته هنا.",
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                items(state.favoriteDocuments, key = { it.id }) { doc ->
                    DocumentListCard(
                        doc = doc,
                        onClick = { onOpenDocument(doc.id) },
                        onToggleFavorite = { viewModel.toggleFavorite(doc) },
                        onMenuClick = { onOpenDocument(doc.id) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentScreen(
    viewModel: LibraryViewModel,
    onOpenDocument: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("الأخيرة") })
        }
    ) { innerPadding ->
        if (state.recentDocuments.isEmpty()) {
            EmptyStateView(
                title = "لا يوجد سجل قراءة حديث",
                subtitle = "ستظهر هنا المستندات التي تفتحها للوصول السريع إليها.",
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                items(state.recentDocuments, key = { it.id }) { doc ->
                    DocumentListCard(
                        doc = doc,
                        onClick = { onOpenDocument(doc.id) },
                        onToggleFavorite = { viewModel.toggleFavorite(doc) },
                        onMenuClick = { onOpenDocument(doc.id) }
                    )
                }
            }
        }
    }
}
