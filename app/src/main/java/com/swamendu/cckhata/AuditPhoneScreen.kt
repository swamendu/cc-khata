package com.swamendu.cckhata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
 * The rep's audit on the phone: scan a serial, or type one when the camera will not read it.
 *
 * The phone decides nothing. It sends the serial to the PC, which checks it against the brand the
 * rep is assigned and answers with a sentence. A phone that decided for itself would be a phone
 * whose rules could be edited.
 */
@Composable
fun AuditPhoneScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var audits by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var picked by remember { mutableStateOf(0L) }
    var serial by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }

    fun load() {
        if (!HubStore.isPaired(ctx)) { audits = emptyList(); msg = ""; return }
        scope.launch {
            try {
                val c = HubStore.client(ctx) ?: return@launch
                val d = withContext(Dispatchers.IO) { c.getJson("/audits") }
                val list = ArrayList<JSONObject>()
                if (d is JSONArray) for (i in 0 until d.length()) list.add(d.getJSONObject(i))
                audits = list
                if (picked == 0L && list.isNotEmpty()) picked = list[0].optLong("id")
                msg = if (list.isEmpty()) "No audit is open for your brand. Ask the manager to start one." else ""
            } catch (e: Exception) { msg = e.message ?: "The shop PC could not be reached." }
        }
    }

    LaunchedEffect(Unit) { load() }

    fun send(s: String) {
        if (s.isBlank() || picked == 0L) return
        busy = true; msg = ""
        scope.launch {
            try {
                val c = HubStore.client(ctx)!!
                val body = JSONObject().put("auditId", picked).put("serial", s.trim()).toString()
                val r = withContext(Dispatchers.IO) { c.post("/audits/scan", body) }
                msg = r.optString("text")
                if (r.optBoolean("ok")) { serial = ""; load() }
                Diag.note("audit", (if (r.optBoolean("ok")) "found " else "refused ") + s)
            } catch (e: Exception) { msg = e.message ?: "That scan could not be sent." }
            finally { busy = false }
        }
    }

    fun decide(approve: Boolean) {
        if (picked == 0L) return
        busy = true; msg = ""
        scope.launch {
            try {
                val c = HubStore.client(ctx)!!
                val body = JSONObject().put("auditId", picked).put("approve", approve).put("note", note).toString()
                val r = withContext(Dispatchers.IO) { c.post("/audits/verify", body) }
                msg = r.optString("text")
                if (r.optBoolean("ok")) load()
            } catch (e: Exception) { msg = e.message ?: "That could not be sent." }
            finally { busy = false }
        }
    }

    fun closeUnfinished() {
        if (picked == 0L) return
        if (note.isBlank()) { msg = "Say why it is being closed - a shop will ask later."; return }
        busy = true; msg = ""
        scope.launch {
            try {
                val c = HubStore.client(ctx)!!
                val body = JSONObject().put("auditId", picked).put("reason", note).toString()
                val r = withContext(Dispatchers.IO) { c.post("/audits/close", body) }
                msg = r.optString("text")
                if (r.optBoolean("ok")) load()
            } catch (e: Exception) { msg = e.message ?: "That could not be sent." }
            finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Stock audit", style = MaterialTheme.typography.headlineSmall)
        Text("Scan the serial. The shop PC decides whether it belongs to your brand.",
            style = MaterialTheme.typography.bodySmall)

        if (!HubStore.isPaired(ctx)) {
            Text("This phone is not linked to the shop PC.", style = MaterialTheme.typography.titleSmall)
        } else {
            if (audits.isEmpty()) {
                Text(msg.ifBlank { "No audit is open for your brand." })
            } else {
                audits.forEach { a ->
                    val id = a.optLong("id")
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { picked = id },
                            modifier = Modifier.weight(1f).testTag("audit" + id)
                        ) {
                            Text((if (picked == id) "● " else "") + a.optString("brand") +
                                "  ·  " + a.optString("line") +
                                (if (a.optInt("missing") > 0) "  ← " + a.optInt("missing") + " unaccounted" else "  ← nothing missing"))
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(serial, { serial = it.trim() }, label = { Text("Serial / IMEI") },
                        singleLine = true, modifier = Modifier.weight(1f).testTag("auditSerial"))
                    Button(onClick = { send(serial) }, enabled = !busy && serial.isNotBlank(),
                        modifier = Modifier.testTag("auditSend")) { Text("Add") }
                }
                Button(onClick = { scanning = true }, modifier = Modifier.testTag("auditScan")) {
                    Text("Scan with camera")
                }

                // the manager's second signature, from his own phone. The PC decides whether this
                // phone's person is a manager at all, so a rep cannot sign his own work.
                if (HubStore.shell(ctx) == "owner") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(note, { note = it }, label = { Text("Note") },
                            singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { decide(true) },
                            enabled = !busy && picked != 0L,
                            modifier = Modifier.testTag("auditVerify")
                        ) { Text("Verify") }
                        OutlinedButton(
                            onClick = { decide(false) },
                            enabled = !busy && picked != 0L,
                            modifier = Modifier.testTag("auditDispute")
                        ) { Text("Dispute") }
                        OutlinedButton(
                            onClick = { closeUnfinished() },
                            enabled = !busy && picked != 0L,
                            modifier = Modifier.testTag("auditClose")
                        ) { Text("Close unfinished") }
                    }
                }
            }
            if (msg.isNotBlank()) Text(msg)
        }
    }

    if (scanning) {
        BarcodeScannerDialog(
            onValue = { raw -> scanning = false; serial = raw.trim(); send(raw) },
            onClose = { scanning = false }
        )
    }
}
