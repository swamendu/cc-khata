package com.swamendu.cckhata

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// Looking at screens the emulator cannot reach. Robolectric gives a real Context and a real
// SQLite database, so a screen that reads stock and prefs renders as it does on the phone.
//
// Two things this harness got wrong once and must not again:
//  - an empty shop, which renders a page of empty boxes. The data is seeded first.
//  - a bare MaterialTheme, which drew purple buttons where the phone shows green. Both the app
//    and these tests now use AppColorScheme, so they cannot drift.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun seedAShop() {
        val ctx = RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("penkhata_data", Context.MODE_PRIVATE).edit().apply {
            putString("sName", "MOBILE MANIA")
            putString("sState", "21")
            putString("sGst", "21ATOHY8756F1Z5")
            putString("sPincode", "753003")
            putString("sAddr1", "COLLEGE SQUARE")
            putString("sAddr2", "STATION ROAD CUTTACK")
            putString("sLandmark", "INFRONT OF RAVENSHAW UNIVERSITY")
            putString("sPhone", "9776172542")
            putString("sEmail", "mobilemanias...@gmail.com")
            putString("defTax", "18")
            putBoolean("multiOutlet", false)
        }.commit()
        ensureBranch(ctx)
        // one handset and one accessory, so the stock screens have something to show.
        // Deliberately NO HSN rates: that is what the fallback warning is for.
        saveStock(ctx, listOf(
            StockEntry(1L, "REDMI NOTE 15", "350600000000310\n350600000000311", "8517",
                12000.0, 15999.0, 2, "DISTRIBUTOR", "05-Dec-2026", "REDMI", "mobile", "8/256"),
            StockEntry(2L, "SCREEN GUARD", "", "7007", 30.0, 199.0, 5,
                "DISTRIBUTOR", "05-Dec-2026", "LOCAL", "accessories", "")
        ))
    }

    // The whole form, not just the top of it: a taller viewport is the only way to see the
    // District and State boxes and the place-of-supply line in one picture.
    @Test
    @Config(qualifiers = "w411dp-h1600dp-xxhdpi")
    fun billForm() {
        compose.setContent {
            MaterialTheme(colorScheme = AppColorScheme) { BillForm(isQuote = false, onNewBill = { }) }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/1-bill-form.png")
    }

    // A filled buyer. Typing a pincode must fill District and State, and the place of supply
    // must say so once - not twice, which is what the first screenshots caught.
    @Test
    @Config(qualifiers = "w411dp-h1600dp-xxhdpi")
    fun billFormWithBuyer() {
        compose.setContent {
            MaterialTheme(colorScheme = AppColorScheme) { BillForm(isQuote = false, onNewBill = { }) }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("buyerName").performTextInput("SANDHYARANI SAMAL")
        compose.onNodeWithTag("buyerPincode").performTextInput("753004")
        compose.waitForIdle()
        Thread.sleep(500)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/1b-bill-form-with-buyer.png")
    }

    // The fallback made visible: an HSN with no rate on record must say so, instead of
    // quietly using the default 18%.
    @Test
    @Config(qualifiers = "w411dp-h1600dp-xxhdpi")
    fun hsnWithNoRateSaysSo() {
        compose.setContent {
            MaterialTheme(colorScheme = AppColorScheme) { BillForm(isQuote = false, onNewBill = { }) }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("itemHsn").performTextInput("7007")
        compose.waitForIdle()
        Thread.sleep(500)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/1c-hsn-with-no-rate.png")
    }

    @Test
    fun settings() {
        compose.setContent {
            MaterialTheme(colorScheme = AppColorScheme) { SettingsScreen(hasPinSet = true, onDataChanged = { }, onPinSave = { }, startTab = "business") }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/2-settings.png")
    }

    @Test
    fun stock() {
        compose.setContent {
            MaterialTheme(colorScheme = AppColorScheme) { StockScreen() }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/3-stock.png")
    }

    @Test
    fun bills() {
        compose.setContent {
            MaterialTheme(colorScheme = AppColorScheme) { BillsScreen() }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/4-bills.png")
    }
}
