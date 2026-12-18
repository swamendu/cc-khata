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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

/**
 * Linking this phone to the shop's PC.
 *
 * The square on the PC carries the address and the fingerprint of its key, and this phone keeps the
 * fingerprint. When the camera will not open, the three things the PC already shows on its screen
 * can be typed instead - address, fingerprint and the six digits. **The fingerprint must be read
 * off the PC's own screen**, never taken from the network: a phone that accepts an address and a
 * code without a fingerprint will happily pair with a machine that is only pretending to be the
 * shop.
 */
@Composable
fun PairingScreen(onPaired: (WhoAmI) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(false) }
    var host by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<WhoAmI?>(null) }

    fun pairWith(link: PairLink) {
        busy = true; err = ""
        scope.launch {
            try {
                val (me, token) = withContext(Dispatchers.IO) { HubClient(link).pair() }
                HubStore.save(ctx, link, token, me)
                done = me
                onPaired(me)
            } catch (e: Exception) {
                err = when {
                    e.message?.contains("HubIdentityChanged") == true ->
                        "This is not the shop's PC. Its security code has changed. Scan the code on the shop PC again."
                    e.message?.contains("refused", true) == true || e.message?.contains("403") == true ->
                        "The shop PC refused this phone."
                    else -> "Could not reach the shop PC. Check you are on the shop's Wi-Fi."
                }
            } finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Link this phone to the shop PC", style = MaterialTheme.typography.headlineSmall)
        Text("On the shop PC open Hub and scan the square it shows. The square carries the address and the PC's security code, so this phone knows exactly which machine it is trusting.",
            style = MaterialTheme.typography.bodyMedium)

        Button(onClick = { scanning = true }, modifier = Modifier.fillMaxWidth().testTag("pairScan")) {
            Text("Scan the square on the shop PC")
        }

        Spacer(Modifier.height(6.dp))
        Text("Camera not working? Type what the PC shows.", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(host, { host = it },
            label = { Text("Address, like 192.168.1.42:8787") },
            singleLine = true, modifier = Modifier.fillMaxWidth().testTag("pairHost"))
        OutlinedTextField(pin, { pin = it.trim() },
            label = { Text("Security code from the PC screen") },
            singleLine = true, modifier = Modifier.fillMaxWidth().testTag("pairPin"))
        OutlinedTextField(code, { code = it.filter { c -> c.isDigit() }.take(6) },
            label = { Text("Six pairing digits") },
            singleLine = true, modifier = Modifier.fillMaxWidth().testTag("pairCode"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !busy && host.isNotBlank() && pin.length == 43 && code.length == 6,
                onClick = {
                    val h = host.trim()
                    val port = h.substringAfter(':', "8787").toIntOrNull() ?: 8787
                    val name = h.substringBefore(':')
                    pairWith(PairLink(name, port, "", pin, code))
                },
                modifier = Modifier.testTag("pairConnect")
            ) { Text(if (busy) "Connecting..." else "Connect") }
            OutlinedButton(onClick = { host = ""; pin = ""; code = ""; err = "" }) { Text("Clear") }
        }

        if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
        done?.let {
            Text("Linked to " + it.shop + " as " + it.roleLabel, style = MaterialTheme.typography.titleMedium)
            Text("This phone opens the " + it.shell + " screen.")
        }
    }

    if (scanning) {
        BarcodeScannerDialog(
            onValue = { raw ->
                scanning = false
                try {
                    val link = PairLink.parse(raw.trim())
                    host = link.host + ":" + link.port
                    pin = link.pin
                    code = link.code
                    pairWith(link)
                } catch (e: Exception) {
                    err = e.message ?: "That square is not a cc khata pairing code."
                }
            },
            onClose = { scanning = false }
        )
    }
}
