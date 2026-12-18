package com.swamendu.cckhata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The auditor's phone: read, and only read.
 *
 * This screen has no button that changes anything - not because the buttons were hidden, but
 * because there is nothing to press. If someone with an auditor's token called a route that writes,
 * the PC would refuse it; the screen simply does not offer the question.
 */
@Composable
fun ViewerScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var bills by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var msg by remember { mutableStateOf("") }

    fun load() {
        if (!HubStore.isPaired(ctx)) { bills = emptyList(); msg = ""; return }
        scope.launch {
            try {
                val c = HubStore.client(ctx) ?: return@launch
                val d = withContext(Dispatchers.IO) { c.getJson("/bills") }
                val list = ArrayList<JSONObject>()
                if (d is JSONArray) for (i in 0 until d.length()) list.add(d.getJSONObject(i))
                bills = list
                msg = ""
            } catch (e: Exception) { msg = e.message ?: "The shop PC could not be reached." }
        }
    }

    LaunchedEffect(Unit) { load() }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(HubStore.shop(ctx).ifBlank { "Shop" }, style = MaterialTheme.typography.headlineSmall)
        Text("Viewing only - this phone cannot change anything", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { load() }, modifier = Modifier.testTag("viewerRefresh")) { Text("Refresh") }

        if (!HubStore.isPaired(ctx)) {
            Text("This phone is not linked to the shop PC.", style = MaterialTheme.typography.titleSmall)
        } else if (msg.isNotBlank()) {
            Text(msg, color = MaterialTheme.colorScheme.error)
        } else if (bills.isEmpty()) {
            Text("No bills to show.", style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(bills) { b ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(b.optString("inv"), style = MaterialTheme.typography.titleSmall)
                            Text(b.optString("date") + "  ·  " + b.optString("buyer"),
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Text(b.optDouble("total", 0.0).toString())
                    }
                }
            }
        }
    }
}
