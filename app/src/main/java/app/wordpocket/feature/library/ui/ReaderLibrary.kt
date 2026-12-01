package app.wordpocket.feature.library.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import app.wordpocket.R
import app.wordpocket.feature.library.model.LibraryBook
import app.wordpocket.feature.library.model.LibraryBookDetails
import app.wordpocket.feature.reader.model.ReaderState
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.floor

@Composable
internal fun ReaderLibrary(state: ReaderState, onAdd: () -> Unit,
    onOpen: (LibraryBook) -> Unit, onDelete: (LibraryBook) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().widthIn(max = 720.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.library_title), style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = onAdd, enabled = !state.busy) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_add_book))
                }
            }
        }
        if (state.library.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.ic_library), contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                Text(stringResource(R.string.library_empty_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.library_empty_short_help), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(state.library, key = { it.id }) { book ->
            LibraryBookCard(book, state.libraryDetails[book.id], book.id == state.lastBookId,
                !state.busy, { onOpen(book) }, { onDelete(book) })
        }
    }
}

@Composable
private fun LibraryBookCard(book: LibraryBook, details: LibraryBookDetails?, lastOpened: Boolean,
    enabled: Boolean, onOpen: () -> Unit, onDelete: () -> Unit) {
    var menu by remember(book.id) { mutableStateOf(false) }
    val openLabel = stringResource(if (lastOpened) R.string.action_continue_reading else R.string.action_read_book)
    val menuLabel = stringResource(R.string.library_book_menu, book.title)
    val percent = details?.let { floor(it.progress * 100).toInt().coerceIn(0, 100) }
    Card(onClick = onOpen, enabled = enabled, modifier = Modifier.fillMaxWidth()
        .testTag("library-book-${book.id}").semantics { onClick(label = openLabel, action = null) },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 14.dp, bottom = 8.dp)) {
            val compact = maxWidth / LocalDensity.current.fontScale < 260.dp
            Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                LibraryCover(book, details?.coverPath,
                    if (compact) Modifier.size(56.dp, 82.dp) else Modifier.size(72.dp, 106.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (book.author.isNotBlank()) Text(book.author, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (details != null && percent != null) {
                        val context = LocalContext.current
                        val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
                        val count = NumberFormat.getIntegerInstance(locale).format(details.wordCount)
                        val words = context.resources.getQuantityString(R.plurals.library_word_count, details.wordCount, count)
                        val progressLabel = stringResource(R.string.library_reading_position, percent)
                        if (compact) {
                            Text(stringResource(R.string.library_progress_percent, percent), style = MaterialTheme.typography.labelMedium)
                            Text(words, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text(stringResource(R.string.library_book_statistics, percent, words),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        LinearProgressIndicator(progress = { details.progress }, modifier = Modifier.fillMaxWidth().height(4.dp)
                            .testTag("library-progress-${book.id}").semantics { contentDescription = progressLabel },
                            trackColor = MaterialTheme.colorScheme.surfaceVariant)
                    }
                    Box(Modifier.align(Alignment.End)) {
                        IconButton(onClick = { menu = true }, enabled = enabled,
                            modifier = Modifier.size(48.dp).testTag("library-menu-${book.id}")) {
                            Icon(painterResource(R.drawable.ic_more), contentDescription = menuLabel, modifier = Modifier.size(20.dp))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.action_delete_book)) },
                                onClick = { menu = false; onDelete() })
                        }
                    }
                }
            }
        }
    }
}

/** Load the embedded cover's local thumbnail off the UI thread; fallback only if unavailable. */
@Composable
private fun LibraryCover(book: LibraryBook, coverPath: String?, modifier: Modifier) {
    val image by produceState<ImageBitmap?>(null, book.id, coverPath) {
        value = null
        value = coverPath?.let { path -> withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        } }
    }
    val coverModifier = modifier.clip(RoundedCornerShape(topStart = 3.dp, topEnd = 8.dp, bottomEnd = 8.dp, bottomStart = 3.dp))
    image?.let {
        Image(it, contentDescription = null, contentScale = ContentScale.Fit,
            modifier = coverModifier.background(MaterialTheme.colorScheme.surfaceVariant).testTag("library-cover-${book.id}"))
        return
    }
    val colors = listOf(Color(0xFF315B4B), Color(0xFF4B527D), Color(0xFF8A5B43), Color(0xFF37677C), Color(0xFF745269))
    val color = colors[(book.id.hashCode() and Int.MAX_VALUE) % colors.size]
    Box(coverModifier.background(Brush.horizontalGradient(listOf(color.copy(alpha = .8f), color)))
        .clearAndSetSemantics { }) {
        Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(5.dp).background(Color.Black.copy(alpha = .16f)))
        Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.width(18.dp).height(2.dp).background(Color.White.copy(alpha = .6f)))
            Text(book.title, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                color = Color.White, maxLines = 4, overflow = TextOverflow.Ellipsis)
            Box(Modifier.fillMaxWidth(.55f).height(1.dp).background(Color.White.copy(alpha = .3f)))
        }
    }
}
