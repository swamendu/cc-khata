package com.swamendu.cckhata

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// The trade-in ledger: what each phone cost, what the vendor says it is worth, and what is still
// sitting in the drawer. Seeded with three phones in three different states, because a screen of
// empty boxes proves nothing.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h1200dp-xxhdpi")
class TradeInScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun seedTradeIns() {
        val ctx = RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("penkhata_data", Context.MODE_PRIVATE).edit().apply {
            putString("sName", "MOBILE MANIA")
            putString("sState", "21")
            putString("defTax", "18")
        }.commit()
        ensureBranch(ctx)

        val day = 86400000L
        val now = System.currentTimeMillis()
        val v1 = saveVendor(ctx, Vendor(0, "CUTTACK MOBILE EXCHANGE", "9437012345", ""))
        val v2 = saveVendor(ctx, Vendor(0, "BBSR USED PHONES", "9938012345", ""))

        // priced by a vendor and still in the drawer
        saveTradeIn(ctx, TradeIn(0, "356289265726685", "SAMSUNG GALAXY S23", 3000.0,
            "SANDHYARANI SAMAL", "9776124931", "Used", true, now - 6 * day, 0, 0.0, v1, 5000.0))
        // in the drawer, no vendor has priced it yet
        saveTradeIn(ctx, TradeIn(0, "350600000000311", "REDMI NOTE 15", 4000.0,
            "AMIT JENA", "9703967419", "Working", true, now - 3 * day, 0, 0.0, 0L, 0.0))
        // already collected, and for more than the customer was given
        saveTradeIn(ctx, TradeIn(0, "352000000000999", "IPHONE 13", 18000.0,
            "ARJUN KAR", "9907439414", "Used", true, now - 40 * day, now - 20 * day, 21000.0, v2, 21000.0))
    }

    @Test
    fun tradeIns() {
        compose.setContent {
            MaterialTheme(colorScheme = AppColorScheme) { TradeInsScreen() }
        }
        compose.waitForIdle()
        Thread.sleep(500)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/7-trade-ins.png")
    }
}
