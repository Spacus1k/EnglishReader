package app.wordpocket.feature.reader.ui

import app.wordpocket.R
import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.wordpocket.feature.reader.comments.ReaderComment
import androidx.annotation.StringRes

@Composable
internal fun ReaderCommentEditor(excerpt: String, draft: String, saving: Boolean, existing: Boolean, error: String?,
    onDraft: (String) -> Unit, onDismiss: () -> Unit, onSave: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(if (existing) R.string.comment_edit_title else R.string.action_comment)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(excerpt, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("comment-excerpt"))
            OutlinedTextField(draft, onValueChange = { if (it.length <= 4000) onDraft(it) }, enabled = !saving,
                label = { Text(stringResource(R.string.comment_note_label)) }, minLines = 3, modifier = Modifier.fillMaxWidth().testTag("comment-draft"))
            Text(stringResource(R.string.comment_storage_help), style = MaterialTheme.typography.bodySmall)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (existing) TextButton(onClick = onDelete, enabled = !saving, modifier = Modifier.testTag("comment-delete")) { Text(stringResource(R.string.action_delete_comment)) }
        } },
        confirmButton = { TextButton(onClick = onSave, enabled = draft.isNotBlank() && !saving,
            modifier = Modifier.testTag("comment-save")) { Text(stringResource(if (saving) R.string.saving else R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable
internal fun ReaderCommentsDialog(comments: List<ReaderComment>, onDismiss: () -> Unit, onOpen: (ReaderComment) -> Unit,
    @StringRes titleResource: Int = R.string.comments_title, enabled: Boolean = true) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(titleResource)) }, text = {
        if (comments.isEmpty()) Text(stringResource(R.string.comments_empty_help))
        else LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(comments, key = { it.id }) { comment -> Card(onClick = { onOpen(comment) }, enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("reader-comment-${comment.id}")) {
                Column(Modifier.padding(12.dp)) {
                    Text(stringResource(R.string.comment_chapter, comment.chapter + 1), style = MaterialTheme.typography.labelMedium)
                    Text(comment.excerpt, maxLines = 4, style = MaterialTheme.typography.bodyMedium)
                    Text(comment.note, maxLines = 5)
                }
            } }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } })
}
