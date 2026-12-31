package com.swamendu.cckhata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
 * The owner's phone: what the shop has taken, and what is waiting for his decision.
 *
 * A discount is the only thing here that needs him. Everything else he can read at his leisure -
 * but a manager standing in front of a customer cannot wait, so the decision is one tap and the
 * figure he is agreeing to is shown as a rupee amount, with what it costs him underneath.
 */
@Composable
fun OwnerScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var summary by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun refresh() {
        // an unlinked phone has nothing to ask, and asking would print the same sentence twice
        if (!HubStore.isPaired(ctx)) { pending = emptyList(); summary = ""; msg = ""; return }
        scope.launch {
            try {
                val client = HubStore.client(ctx) ?: return@launch
                val d = withContext(Dispatchers.IO) { client.getJson("/discounts") }
                val list = ArrayList<JSONObject>()
                if (d is JSONArray) for (i in 0 until d.length()) list.add(d.getJSONObject(i))
                pending = list
                val s = withContext(Dispatchers.IO) { client.summary() }
                summary = "Sales " + s.optDouble("sales", 0.0) + "  ·  net " + s.optDouble("net", 0.0)
            } catch (e: Exception) {
                msg = e.message ?: "The shop PC could not be reached."
            }
        }
    }

    LaunchedEffect(Unit) {
        refresh()
        // the PC may decide while this phone is open on the same list, and a stale "waiting"
        // would send the owner to answer a question that has already been answered
        while (true) {
            kotlinx.coroutines.delay(10_000)
            if (HubStore.isPaired(ctx) && !busy) refresh()
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(HubStore.shop(ctx).ifBlank { "Shop" }, style = MaterialTheme.typography.headlineSmall)
        Text("Signed in as " + HubStore.role(ctx), style = MaterialTheme.typography.bodySmall)
        if (summary.isNotBlank()) Text(summary, style = MaterialTheme.typography.bodyMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { msg = ""; refresh() }, modifier = Modifier.testTag("ownerRefresh")) { Text("Refresh") }
        }

        if (!HubStore.isPaired(ctx)) {
            Text("This phone is not linked to the shop PC.", style = MaterialTheme.typography.titleSmall)
            Text("Open the menu and choose \"Shop PC - not linked\" to scan the code on the counter PC.",
                style = MaterialTheme.typography.bodyMedium)
        } else if (pending.isEmpty()) {
            Text("Nothing is waiting for you.", style = MaterialTheme.typography.bodyMedium)
        } else {
            Text("Waiting for your decision", style = MaterialTheme.typography.titleMedium)
        }

        pending.forEach { d ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(d.optString("model") + "  ·  " + d.optString("outlet"),
                        style = MaterialTheme.typography.titleSmall)
                    if (d.optString("serial").isNotBlank()) {
                        Text("IMEI " + d.optString("serial"), style = MaterialTheme.typography.bodySmall)
                    }
                    // both figures: what the shelf says, and what the manager is asking for
                    Text("List " + d.optDouble("list", 0.0) + "  ->  asked " + d.optDouble("asked", 0.0))
                    Text("That is " + d.optDouble("effectivePercent", 0.0) + "% off what the customer pays",
                        style = MaterialTheme.typography.bodySmall)
                    Text("Asked by " + d.optString("requestedBy"), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !busy,
                            onClick = {
                                busy = true
                                scope.launch {
                                    try {
                                        val c = HubStore.client(ctx)!!
                                        val body = JSONObject().put("id", d.optLong("id")).put("approve", true).toString()
                                        withContext(Dispatchers.IO) { c.post("/discounts/decide", body) }
                                        msg = "Approved"
                                        refresh()
                                    } catch (e: Exception) { msg = e.message ?: "Could not approve" }
                                    finally { busy = false }
                                }
                            },
                            modifier = Modifier.testTag("approve" + d.optLong("id"))
                        ) { Text("Approve") }
                        OutlinedButton(
                            enabled = !busy,
                            onClick = {
                                busy = true
                                scope.launch {
                                    try {
                                        val c = HubStore.client(ctx)!!
                                        val body = JSONObject().put("id", d.optLong("id")).put("approve", false).toString()
                                        withContext(Dispatchers.IO) { c.post("/discounts/decide", body) }
                                        msg = "Declined - the counter cannot bill at that price"
                                        refresh()
                                    } catch (e: Exception) { msg = e.message ?: "Could not decline" }
                                    finally { busy = false }
                                }
                            },
                            modifier = Modifier.testTag("decline" + d.optLong("id"))
                        ) { Text("Decline") }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        if (msg.isNotBlank()) Text(msg)
    }
}
