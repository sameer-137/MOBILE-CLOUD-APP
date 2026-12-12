package com.example.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.utils.Validators

@Composable
fun PostEditorDialog(
    dialogTitle: String,
    confirmLabel: String,
    initialTitle: String = "",
    initialBody: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var body by remember { mutableStateOf(initialBody) }
    var titleError by remember { mutableStateOf<String?>(null) }
    var bodyError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = dialogTitle,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        titleError = null
                    },
                    label = { Text("Headline (max ${Validators.MAX_TITLE_LEN})") },
                    isError = titleError != null,
                    supportingText = titleError?.let { err -> { Text(err) } },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("post_title_input")
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = {
                        body = it
                        bodyError = null
                    },
                    label = { Text("Story content") },
                    isError = bodyError != null,
                    supportingText = bodyError?.let { err -> { Text(err) } },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("post_body_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val tResult = Validators.validatePostTitle(title)
                    val bResult = Validators.validatePostBody(body)
                    titleError = tResult.errorMessage
                    bodyError = bResult.errorMessage
                    if (tResult.isValid && bResult.isValid) {
                        onConfirm(title.trim(), body.trim())
                    }
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("post_submit_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}
