package mx.ixtlan.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import mx.ixtlan.tv.AppScreen
import mx.ixtlan.tv.data.model.Category
import mx.ixtlan.tv.data.model.ContentKind
import mx.ixtlan.tv.data.model.Episode
import mx.ixtlan.tv.data.model.MediaEntry
import mx.ixtlan.tv.ui.components.ChannelLogo
import mx.ixtlan.tv.ui.components.FocusRow

private sealed interface CategoryRow {
    data class Header(val title: String) : CategoryRow
    data class Item(val category: Category) : CategoryRow
}

@Composable
fun BrowseScreen(
    state: AppScreen.Browse,
    onCategory: (Category) -> Unit,
    onEntry: (MediaEntry) -> Unit,
    onEpisode: (Episode) -> Unit,
    onCloseEpisodes: () -> Unit,
    onRefresh: () -> Unit,
    onUnlink: () -> Unit,
) {
    BackHandler(enabled = state.episodesOf != null, onBack = onCloseEpisodes)

    val categoryFocus = remember { FocusRequester() }
    val entryFocus = remember { FocusRequester() }
    val episodeFocus = remember { FocusRequester() }

    // Restaurar foco: al entrar, al volver del reproductor y al abrir/cerrar episodios.
    LaunchedEffect(state.episodesOf?.id, state.episodes.isNotEmpty()) {
        delay(100)
        runCatching {
            when {
                state.episodesOf != null && state.episodes.isNotEmpty() -> episodeFocus.requestFocus()
                state.lastEntryId != null && state.items.any { it.id == state.lastEntryId } -> entryFocus.requestFocus()
                else -> categoryFocus.requestFocus()
            }
        }
    }

    Row(modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp)) {
        CategoryPane(
            state = state,
            focusRequester = categoryFocus,
            onCategory = onCategory,
            onRefresh = onRefresh,
            onUnlink = onUnlink,
            modifier = Modifier.width(340.dp).fillMaxHeight(),
        )
        Spacer(Modifier.width(24.dp))
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            if (state.episodesOf != null) {
                EpisodesPane(state, episodeFocus, onEpisode)
            } else {
                ItemsPane(state, entryFocus, onEntry)
            }
        }
    }
}

@Composable
private fun CategoryPane(
    state: AppScreen.Browse,
    focusRequester: FocusRequester,
    onCategory: (Category) -> Unit,
    onRefresh: () -> Unit,
    onUnlink: () -> Unit,
    modifier: Modifier,
) {
    val rows = remember(state.categories) {
        buildList {
            var lastHeader: String? = null
            state.categories.forEach { c ->
                val header = "${c.kind.label} · ${c.sourceName}"
                if (header != lastHeader) {
                    add(CategoryRow.Header(header)); lastHeader = header
                }
                add(CategoryRow.Item(c))
            }
        }
    }
    val selectedIndex = rows.indexOfFirst { it is CategoryRow.Item && it.category.key == state.selected?.key }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceAtLeast(0))

    Column(modifier) {
        Text("Ixtlán TV", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRefresh) { Text("Actualizar") }
            OutlinedButton(onClick = onUnlink) { Text("Desvincular") }
        }
        if (state.warnings.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "⚠ " + state.warnings.joinToString(" · "),
                color = MaterialTheme.colorScheme.secondary,
                fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            items(rows, key = { r -> if (r is CategoryRow.Item) r.category.key else "h:" + (r as CategoryRow.Header).title }) { row ->
                when (row) {
                    is CategoryRow.Header -> Text(
                        row.title.uppercase(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp),
                    )
                    is CategoryRow.Item -> {
                        val isSelected = row.category.key == state.selected?.key
                        FocusRow(
                            onClick = { onCategory(row.category) },
                            selected = isSelected,
                            focusRequester = if (isSelected) focusRequester else null,
                        ) {
                            Text(row.category.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 17.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemsPane(state: AppScreen.Browse, focusRequester: FocusRequester, onEntry: (MediaEntry) -> Unit) {
    val focusIndex = state.items.indexOfFirst { it.id == state.lastEntryId }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = focusIndex.coerceAtLeast(0))

    Column(Modifier.fillMaxSize()) {
        Text(
            state.selected?.name ?: "",
            fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (state.loadingItems) "Cargando…" else "${state.items.size} elementos",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        when {
            state.loadingItems -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No hay contenido en esta categoría.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(state.items, key = { it.id }) { entry ->
                    FocusRow(
                        onClick = { onEntry(entry) },
                        focusRequester = if (entry.id == state.lastEntryId) focusRequester else null,
                    ) {
                        ChannelLogo(entry.logo, entry.name)
                        Spacer(Modifier.width(16.dp))
                        Text(
                            entry.name, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (entry.kind == ContentKind.SERIES && entry.streamUrl == null) {
                            Text("Episodios ›", fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodesPane(state: AppScreen.Browse, focusRequester: FocusRequester, onEpisode: (Episode) -> Unit) {
    val targetId = state.lastEpisodeId ?: state.episodes.firstOrNull()?.id
    val focusIndex = state.episodes.indexOfFirst { it.id == targetId }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = focusIndex.coerceAtLeast(0))

    Column(Modifier.fillMaxSize()) {
        Text(state.episodesOf?.name ?: "", fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text("Atrás para volver a la lista", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        when {
            state.loadingEpisodes -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.episodes.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Esta serie no tiene episodios disponibles.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(state.episodes, key = { it.id }) { ep ->
                    FocusRow(
                        onClick = { onEpisode(ep) },
                        focusRequester = if (ep.id == targetId) focusRequester else null,
                    ) {
                        ChannelLogo(ep.logo, ep.title, width = 96.dp, height = 54.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text("T${ep.season} · E${ep.number}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(ep.title, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
