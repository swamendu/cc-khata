package com.swamendu.cckhata

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The pairing screen says what it is doing, and refuses to try without the three things the PC
 * shows.
 */
@RunWith(RobolectricTestRunner::class)
class PairingScreenTest {

    @get:Rule val compose = createComposeRule()

    private val pin = "0kc5B0vQl4bUOxoAggFzNSyHHYIOD4qk1EYIuI6bQiM"

    @Test fun connectIsClosedUntilAllThreePartsAreGiven() {
        compose.setContent { PairingScreen { } }
        compose.onNodeWithTag("pairConnect").assertIsNotEnabled()
    }

    @Test fun typingTheThreeThingsFromThePcOpensTheButton() {
        compose.setContent { PairingScreen { } }
        compose.onNodeWithTag("pairHost").performTextInput("192.168.1.42:8787")
        compose.onNodeWithTag("pairPin").performTextInput(pin)
        compose.onNodeWithTag("pairCode").performTextInput("847291")
        compose.onNodeWithTag("pairConnect").assertIsEnabled()
    }

    @Test fun aShortFingerprintIsNotEnough() {
        compose.setContent { PairingScreen { } }
        compose.onNodeWithTag("pairHost").performTextInput("192.168.1.42:8787")
        compose.onNodeWithTag("pairPin").performTextInput("abc123")
        compose.onNodeWithTag("pairCode").performTextInput("847291")
        compose.onNodeWithTag("pairConnect").assertIsNotEnabled()
    }

    @Test fun theScreenOffersTheScanFirst() {
        compose.setContent { PairingScreen { } }
        compose.onNodeWithText("Scan the square on the shop PC").assertExists()
        compose.onNodeWithText("Camera not working? Type what the PC shows.").assertExists()
    }

    @Test fun theStoreKeepsNothingWhenCleared() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        HubStore.clear(ctx)
        org.junit.Assert.assertFalse(HubStore.isPaired(ctx))
        val link = PairLink("192.168.1.42", 8787, "S01", pin, "")
        HubStore.save(ctx, link, "tok", WhoAmI("P", "CASHIER", "Cashier", "S01", "Shop", "floor", true, false))
        org.junit.Assert.assertTrue(HubStore.isPaired(ctx))
        org.junit.Assert.assertEquals("floor", HubStore.shell(ctx))
        HubStore.clear(ctx)
        org.junit.Assert.assertFalse(HubStore.isPaired(ctx))
        org.junit.Assert.assertEquals("", HubStore.token(ctx))
    }
}
