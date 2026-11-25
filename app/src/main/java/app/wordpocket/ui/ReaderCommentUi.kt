package app.wordpocket.ui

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
import app.wordpocket.reader.ReaderComment

@Composable
internal fun ReaderCommentEditor(excerpt: String, draft: String, saving: Boolean, existing: Boolean, error: String?,
    onDraft: (String) -> Unit, onDismiss: () -> Unit, onSave: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing) "Изменить комментарий" else "Комментарий") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(excerpt, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("comment-excerpt"))
            OutlinedTextField(draft, onValueChange = { if (it.length <= 4000) onDraft(it) }, enabled = !saving,
                label = { Text("Ваша заметка") }, minLines = 3, modifier = Modifier.fillMaxWidth().testTag("comment-draft"))
            Text("Хранится только на устройстве, вместе с фрагментом книги.", style = MaterialTheme.typography.bodySmall)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (existing) TextButton(onClick = onDelete, enabled = !saving, modifier = Modifier.testTag("comment-delete")) { Text("Удалить комментарий") }
        } },
        confirmButton = { TextButton(onClick = onSave, enabled = draft.isNotBlank() && !saving,
            modifier = Modifier.testTag("comment-save")) { Text(if (saving) "Сохраняем…" else "Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Отмена") } })
}

@Composable
internal fun ReaderCommentsDialog(comments: List<ReaderComment>, onDismiss: () -> Unit, onEdit: (ReaderComment) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Комментарии к книге") }, text = {
        if (comments.isEmpty()) Text("Выделите фрагмент книги и нажмите «Комментарий».")
        else LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(comments, key = { it.id }) { comment -> Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("Раздел ${comment.chapter + 1}", style = MaterialTheme.typography.labelMedium)
                    Text(comment.excerpt, maxLines = 4, style = MaterialTheme.typography.bodyMedium)
                    Text(comment.note, maxLines = 5)
                    TextButton(onClick = { onEdit(comment) }, modifier = Modifier.testTag("comment-edit-${comment.id}")) { Text("Открыть / изменить") }
                }
            } }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } })
}
