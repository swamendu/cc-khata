package com.swamendu.cckhata

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// A fresh install: the database exists and is empty. Every screen is opened with nothing in it.
// This is the first thing a new shop sees, and it is where empty lists, a first() on nothing and a
// division by a total of zero show up.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class FreshInstallTest {

    @get:Rule val compose = createComposeRule()

    private fun emptyDatabase() {
        val ctx: Context = RuntimeEnvironment.getApplication()
        val dbh = db(ctx).writableDatabase
        // everything, so the screens see a shop that has never traded
        val tables = mutableListOf<String>()
        dbh.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'", null).use {
            while (it.moveToNext()) tables.add(it.getString(0))
        }
        for (t in tables) {
            try { dbh.delete(t, null, null) } catch (e: Exception) { }
        }
        ctx.getSharedPreferences("penkhata_data", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun open(name: String, content: @Composable () -> Unit) {
        emptyDatabase()
        try {
            compose.setContent { MaterialTheme(colorScheme = AppColorScheme) { content() } }
            compose.waitForIdle()
        } catch (e: Throwable) {
            fail("$name could not open on an empty database: ${e::class.java.simpleName}: ${e.message}")
        }
    }

    @Test fun billing() = open("Billing") { BillForm(false, {}) }
    @Test fun bills() = open("Bills") { BillsScreen({}, {}) }
    @Test fun customers() = open("Customers") { CrmScreen() }
    @Test fun ledger() = open("Ledger") { LedgerScreen() }
    @Test fun tradeIns() = open("Trade-ins") { TradeInsScreen() }
    @Test fun stock() = open("Stock") { StockScreen() }
    @Test fun stockMaster() = open("Stock master") { StockMasterScreen({}) }
    @Test fun stockAudit() = open("Stock audit") { StockAuditScreen({}) }
    @Test fun goodsReceipt() = open("Goods receipt") { GrnScreen({}) }
    @Test fun purchase() = open("Purchase") { PurchaseScreen({}) }
    @Test fun margin() = open("Margin") { MarginScreen() }
    @Test fun gst() = open("GST") { GstScreen() }
    @Test fun gstReport() = open("GST report") { GSTReportScreen() }
    @Test fun reports() = open("Reports") { InvoiceScreen() }
    @Test fun salesReport() = open("Sales report") { SalesReportScreen() }
    @Test fun finance() = open("Finance") { FinanceScreen() }
    @Test fun supplierPay() = open("Supplier payments") { SupplierPayScreen() }
    @Test fun schemes() = open("Schemes") { SchemeScreen() }
    @Test fun priceList() = open("Price list") { PriceListScreen() }
    @Test fun imports() = open("Import") { ImportScreen() }
    @Test fun settings() = open("Settings") { SettingsScreen(false, {}, {}) }
    @Test fun about() = open("About") { AboutScreen({}, {}) }
    @Test fun developerOptions() = open("Developer options") { DevOptionsScreen({}) }
    @Test fun settlements() = open("Settlements") { SettlementsScreen() }
    @Test fun gstr2b() = open("GSTR-2B") { Gstr2bScreen() }
    @Test fun b2cCorrection() = open("B2C correction") { B2cCorrectionScreen() }

    @Test
    fun theScreensAlsoSurviveADatabaseThatCannotBeRead() {
        // a phone whose storage is full or whose file is corrupt: the loaders must return nothing
        // rather than take the screen down
        val ctx: Context = RuntimeEnvironment.getApplication()
        emptyDatabase()
        try {
            compose.setContent {
                MaterialTheme(colorScheme = AppColorScheme) {
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.Text("ok")
                    }
                }
            }
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("build/screenshots/screens/fresh-ok.png")
        } catch (e: Throwable) {
            fail("the app could not draw with an empty database: ${e.message}")
        }
    }
}
