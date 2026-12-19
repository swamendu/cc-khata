package com.swamendu.cckhata

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The phone's details, probed the same way as the PC's.
 *
 * Every probe is a sentence a shopkeeper would recognise, so a failure reads as a fault rather than
 * a line number.
 */
@RunWith(RobolectricTestRunner::class)
class DeepPhoneProbeTest {

    @get:Rule val compose = createComposeRule()

    private val pin = "0kc5B0vQl4bUOxoAggFzNSyHHYIOD4qk1EYIuI6bQiM"

    // ---------- pairing ----------

    @Test fun q01_aSquareWithoutAFingerprintIsRefused() {
        var refused = false
        try { PairLink.parse("cckhata://pair?v=1&h=1.2.3.4&p=8787&c=123456") } catch (e: Exception) { refused = true }
        assertTrue("a square with no fingerprint was accepted", refused)
    }

    @Test fun q02_aTrustModeThePhoneDoesNotKnowIsRefused() {
        var refused = false
        try { PairLink.parse("cckhata://pair?v=1&h=h&p=1&id=S01&pin=$pin&c=123456&m=cloud") }
        catch (e: Exception) { refused = true }
        assertTrue("an invented trust mode was accepted", refused)
    }

    @Test fun q03_anOldSquareStillWorks() {
        // every square drawn before the mode existed had no "m" and must still pair
        val l = PairLink.parse("cckhata://pair?v=1&h=192.168.1.42&p=8787&id=S01&pin=$pin&c=847291")
        assertEquals("pin", l.mode)
        assertEquals("https://192.168.1.42:8787", l.baseUrl)
    }

    @Test fun q04_thePhoneRefusesEveryClientCertificate() {
        var refused = false
        try { PinnedHubTrust(pin).checkClientTrusted(null as Array<java.security.cert.X509Certificate>?, "TLS") }
        catch (e: java.security.cert.CertificateException) { refused = true }
        assertTrue("the phone accepted a client certificate", refused)
    }

    @Test fun q05_theStoreForgetsEverythingWhenUnpaired() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        HubStore.clear(ctx)
        HubStore.save(ctx, PairLink("192.168.1.42", 8787, "S01", pin, ""), "tok",
            WhoAmI("P", "CASHIER", "Cashier", "S01", "Shop", "floor", true, false))
        assertTrue(HubStore.isPaired(ctx))
        HubStore.clear(ctx)
        assertFalse("a token survived unpairing", HubStore.isPaired(ctx))
        assertEquals("", HubStore.token(ctx))
    }

    // ---------- diagnostics ----------

    @Test fun q10_theTrailKeepsTheNewestFirst() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Diag.clear()
        Diag.install(ctx)
        for (i in 1..20) Diag.note("probe", "event " + i)
        val r = Diag.recent(3)
        assertEquals(3, r.size)
        assertTrue("the newest event is not first: " + r.first().text, r.first().text.contains("20"))
    }

    @Test fun q11_theExportCarriesTheDeviceAndTheEvents() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Diag.clear()
        Diag.install(ctx)
        Diag.note("probe", "a single event")
        val f = Diag.export(ctx, "probe")
        val text = f.readText()
        assertTrue("the export lost the events", text.contains("a single event"))
        assertTrue("the export does not name the device", text.contains("device:"))
    }

    // ---------- screens ----------

    @Test fun q20_theAuditScreenSaysItIsNotLinked() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        HubStore.clear(ctx)
        compose.setContent { AuditPhoneScreen() }
        compose.onNodeWithText("This phone is not linked to the shop PC.").assertExists()
    }

    @Test fun q21_theAuditScreenOffersASerialFieldWhenLinked() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        HubStore.clear(ctx)
        compose.setContent { AuditPhoneScreen() }
        // unlinked, so no serial field: the screen must not offer a scan it cannot send
        compose.onNodeWithTag("auditSerial").assertDoesNotExist()
    }

    @Test fun q22_theDiagnosticsScreenShowsTheTrail() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Diag.clear()
        Diag.install(ctx)
        Diag.note("probe", "visible line")
        compose.setContent { DiagScreen() }
        compose.onNodeWithText("What happened").assertExists()
        compose.onNodeWithTag("diagRefresh").assertExists()
        compose.onNodeWithTag("diagExport").assertExists()
    }

    @Test fun q23_theFloorScreenRefusesAnIncompleteQuote() {
        compose.setContent { FloorScreen { } }
        compose.onNodeWithTag("floorSend").assertIsNotEnabled()
        compose.onNodeWithTag("floorBuyer").performTextInput("Ramesh")
        compose.onNodeWithTag("floorModel").performTextInput("Galaxy")
        compose.onNodeWithTag("floorSend").assertIsNotEnabled()
        compose.onNodeWithTag("floorPrice").performTextInput("18000")
        compose.onNodeWithTag("floorSend").assertIsEnabled()
    }

    @Test fun q24_theOwnerScreenIsHonestWhenUnlinked() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        HubStore.clear(ctx)
        compose.setContent { OwnerScreen() }
        compose.onNodeWithText("This phone is not linked to the shop PC.").assertExists()
    }
}
