package com.swamendu.cckhata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import org.json.JSONObject

/**
 * The floor's job: put together what the customer is being offered, and send it to the counter.
 *
 * This screen never bills. It has no invoice number, it charges nobody, and it takes no stock off
 * the shelf - a quotation promises nothing. The manager at the counter decides the price and raises
 * the bill, which is the only moment the shop's GST series is touched.
 */
@Composable
fun FloorScreen(onSent: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var buyer by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var serial by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var ok by remember { mutableStateOf(true) }

    val priceValue = price.toDoubleOrNull() ?: 0.0
    val ready = buyer.isNotBlank() && model.isNotBlank() && priceValue > 0.0 && !busy

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Send a quote to the counter", style = MaterialTheme.typography.headlineSmall)
        Text("The manager decides the price and raises the bill. Nothing is charged here, and no invoice number is used.",
            style = MaterialTheme.typography.bodyMedium)

        OutlinedTextField(buyer, { buyer = it }, label = { Text("Customer name") },
            singleLine = true, modifier = Modifier.fillMaxWidth().testTag("floorBuyer"))
        OutlinedTextField(phone, { phone = it.filter { c -> c.isDigit() } }, label = { Text("Phone") },
            singleLine = true, modifier = Modifier.fillMaxWidth().testTag("floorPhone"))
        OutlinedTextField(model, { model = it }, label = { Text("Model") },
            singleLine = true, modifier = Modifier.fillMaxWidth().testTag("floorModel"))
        OutlinedTextField(serial, { serial = it.trim() }, label = { Text("IMEI or serial") },
            singleLine = true, modifier = Modifier.fillMaxWidth().testTag("floorSerial"))
        OutlinedTextField(price, { price = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Price the customer was quoted") },
            singleLine = true, modifier = Modifier.fillMaxWidth().testTag("floorPrice"))

        Spacer(Modifier.height(4.dp))
        Button(
            enabled = ready,
            onClick = {
                busy = true; msg = ""
                scope.launch {
                    try {
                        val client = HubStore.client(ctx) ?: throw IllegalStateException(
                            "This phone is not linked to the shop PC yet.")
                        val body = JSONObject()
                            .put("buyer", buyer.trim())
                            .put("phone", phone.trim())
                            .put("model", model.trim())
                            .put("serial", serial.trim())
                            .put("price", priceValue)
                            .toString()
                        val answer = withContext(Dispatchers.IO) { client.post("/quotes", body) }
                        ok = true
                        msg = "Sent to the counter"
                        onSent(answer.optString("id"))
                        buyer = ""; phone = ""; model = ""; serial = ""; price = ""
                    } catch (e: Exception) {
                        ok = false
                        msg = e.message ?: "The shop PC could not be reached."
                    } finally { busy = false }
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("floorSend")
        ) { Text(if (busy) "Sending..." else "Send to the counter") }

        if (msg.isNotBlank()) {
            Text(msg, color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }
    }
}
