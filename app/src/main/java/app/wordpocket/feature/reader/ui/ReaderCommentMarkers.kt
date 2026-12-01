package app.wordpocket.feature.reader.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import app.wordpocket.R
import app.wordpocket.feature.reader.comments.ReaderComment

internal fun readerCommentHighlight(surface: Color) = if (surface.luminance() < .5f)
    Color(0xFFFFC75F).copy(alpha = .18f) else Color(0xFFFFBE45).copy(alpha = .24f)

/** The paragraph handles pointer taps; inline semantics provide the same action for TalkBack. */
@Composable
internal fun readerNoteInlineContent(text: ReaderParagraphText, visible: Boolean,
    onOpen: ((List<ReaderComment>) -> Unit)?): Map<String, InlineTextContent> {
    val color = if (MaterialTheme.colorScheme.surface.luminance() < .5f) Color(0xFFE7B964) else Color(0xFF94651B)
    return text.notes.associate { marker ->
        marker.key to InlineTextContent(ReaderNotePlaceholder) {
            val description = if (marker.comments.size == 1) stringResource(R.string.reader_open_note, marker.comments.single().excerpt)
                else stringResource(R.string.reader_open_notes_count, marker.comments.size)
            val interaction = if (visible && onOpen != null) Modifier.semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = description) { onOpen(marker.comments); true }
            } else Modifier
            Box(Modifier.fillMaxSize().then(interaction)
                .testTag("reader-note-marker-${marker.comments.first().id}"), contentAlignment = Alignment.CenterEnd) {
                // The placeholder is 1.1em wide: reserve 0.1em on the text side and 1em for the glyph.
                if (visible) {
                    Box(Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true)) {
                        Icon(painterResource(R.drawable.ic_comment), contentDescription = if (onOpen != null) description else null,
                            modifier = Modifier.fillMaxSize().testTag("reader-note-icon-${marker.comments.first().id}"), tint = color)
                    }
                }
            }
        }
    }
}
