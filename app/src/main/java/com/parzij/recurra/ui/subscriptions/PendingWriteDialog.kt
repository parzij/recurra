package com.parzij.recurra.ui.subscriptions

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.parzij.recurra.R

@Composable
internal fun PendingWriteDialog(onDismiss: () -> Unit, onLeave: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.leave_pending_title)) },
        text = { Text(stringResource(R.string.leave_pending_message)) },
        confirmButton = {
            TextButton(onClick = onLeave) { Text(stringResource(R.string.leave_pending_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.leave_pending_stay)) }
        },
    )
}
