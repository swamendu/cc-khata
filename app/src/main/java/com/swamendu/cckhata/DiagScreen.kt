package com.swamendu.cckhata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * The last things this phone did, newest first.
 *
 * A rep standing in front of a customer cannot describe a failure the way a technician would; this
 * screen is what they can point at, and the one button turns it into a file they can send.
 */
@Composable
fun DiagScreen() {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    var msg by remember { mutableStateOf("") }
    // a path on a phone is not a file anyone can send; a share sheet is
    var lastFile by remember { mutableStateOf<java.io.File?>(null) }
    val events = remember(tick) { Diag.recent(150) }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("What happened", style = MaterialTheme.typography.headlineSmall)
        Text("The last " + events.size + " event(s) on this phone.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { tick++ }, modifier = Modifier.testTag("diagRefresh")) { Text("Refresh") }
            Button(
                onClick = {
                    try {
                        val f = Diag.export(ctx, "1.0.0-b61")
                        lastFile = f
                        msg = "Saved to " + f.absolutePath
                    } catch (e: Exception) {
                        msg = "Could not write the file: " + (e.message ?: e.toString())
                    }
                },
                modifier = Modifier.testTag("diagExport")
            ) { Text("Save what happened") }
            OutlinedButton(onClick = { Diag.clear(); tick++ }) { Text("Clear") }
            lastFile?.let { f ->
                OutlinedButton(
                    onClick = {
                        try {
                            val uri = androidx.core.content.FileProvider.getUriForFile(
                                ctx, ctx.packageName + ".provider", f)
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_SUBJECT, "cc khata diagnostics")
                                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            ctx.startActivity(android.content.Intent.createChooser(send, "Send what happened"))
                        } catch (e: Exception) {
                            msg = "Could not share: " + (e.message ?: e.toString())
                        }
                    },
                    modifier = Modifier.testTag("diagShare")
                ) { Text("Share") }
            }
        }
        if (msg.isNotBlank()) Text(msg, style = MaterialTheme.typography.bodySmall)

        if (events.isEmpty()) {
            Text("Nothing has been recorded yet.", style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(events) { e ->
                    Text(e.line(), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
