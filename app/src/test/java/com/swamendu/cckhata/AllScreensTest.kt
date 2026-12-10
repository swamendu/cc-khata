package com.swamendu.cckhata

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// Every screen in the app, rendered with a shop that has been trading: bills, a trade-in, a
// loan, a scheme, a delivery, a ledger. A screenshot of an empty shop proves nothing.
//
// Bills are inserted directly here rather than through the bill form. That is deliberate: this
// is a fixture for looking at screens, and going through the form would mean seeding stock,
// serials and tax at exactly the right moment in a test that is not about any of that.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h1400dp-xxhdpi")
class AllScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val day = 86400000L
    private var now = 0L

    @Before
    fun seedATradingShop() {
        val ctx = RuntimeEnvironment.getApplication()
        now = System.currentTimeMillis()
        ctx.getSharedPreferences("penkhata_data", Context.MODE_PRIVATE).edit().apply {
            putString("sName", "MOBILE MANIA")
            putString("sState", "21")
            putString("sGst", "21ATOHY8756F1Z5")
            putString("sPincode", "753003")
            putString("sAddr1", "COLLEGE SQUARE")
            putString("sAddr2", "STATION ROAD CUTTACK")
            putString("sPhone", "9776172542")
            putString("defTax", "18")
            putBoolean("multiOutlet", false)
            putBoolean("devUnlocked", true)
        }.commit()
        ensureBranch(ctx)

        saveStock(ctx, listOf(
            StockEntry(1L, "SAMSUNG GALAXY S25 ULTRA", "356289265726685", "8517",
                92000.0, 129999.0, 1, "ACME DISTRIBUTORS", "05-Dec-2026", "SAMSUNG", "mobile", "12/256"),
            StockEntry(2L, "REDMI NOTE 15", "350600000000310\n350600000000311", "8517",
                12000.0, 15999.0, 2, "ACME DISTRIBUTORS", "05-Dec-2026", "REDMI", "mobile", "8/256"),
            StockEntry(3L, "SCREEN GUARD", "", "7007", 30.0, 199.0, 5,
                "LOCAL SUPPLIER", "05-Dec-2026", "LOCAL", "accessories", "")
        ))

        upsertCustomer(ctx, BuyerInfo("SANDHYARANI SAMAL", "KUMARPADA", "NUABAZAR", "NEAR NUA BAZAR",
            "753004", "9776124931", "", "21"), now - 5 * day)
        upsertCustomer(ctx, BuyerInfo("RITESH KAR", "BAJRAKABATI", "", "NEAR HIGH SCHOOL",
            "753002", "9703967413", "21AABCU9603R1ZM", "21"), now - 20 * day)
        upsertCustomer(ctx, BuyerInfo("ARJUN KAR", "CHOUDHURY BAZAR", "", "",
            "753001", "9907439414", "", "21"), now - 500 * day)

        // four bills: a walk-in with an exchange, a B2B sale, a financed sale, and a small one
        insertBill(ctx, now - 3 * day, "MOBMAN/26-27/02051", "SANDHYARANI SAMAL", "9776124931", "21", "",
            22000.0, 18644.07, 1677.97, 1677.97, 0.0, 3355.93, false,
            "REDMI NOTE 15", "350600000000310", 1.0, 22000.0, 18.0, 18644.07, 3355.93,
            "REDMI", 12000.0, 6644.07, 19000.0, 0.0, 19000.0, 0.0, 0.0, "", 3000.0)
        insertBill(ctx, now - 12 * day, "MOBMAN/26-27/02044", "RITESH KAR", "9703967413", "21",
            "21AABCU9603R1ZM", 60833.0, 51553.39, 4639.81, 4639.81, 0.0, 9279.62, false,
            "SAMSUNG GALAXY S25 ULTRA", "356289265726685", 1.0, 60833.0, 18.0, 51553.39, 9279.62,
            "SAMSUNG", 92000.0, -40446.61, 60833.0, 0.0, 0.0, 0.0, 60833.0, "", 0.0)
        insertBill(ctx, now - 20 * day, "MOBMAN/26-27/02038", "ARJUN KAR", "9907439414", "21", "",
            15999.0, 13558.47, 1220.26, 1220.26, 0.0, 2440.53, false,
            "REDMI NOTE 15", "350600000000311", 1.0, 15999.0, 18.0, 13558.47, 2440.53,
            "REDMI", 12000.0, 1558.47, 0.0, 0.0, 0.0, 0.0, 15999.0, "FINANCE|IDFC First Bank|24|1400|15999|40626618", 0.0)

        // a trade-in the vendor has priced but not yet collected, and one already collected
        saveTradeIn(ctx, TradeIn(0, "352000000000999", "APPLE IPHONE 13", 18000.0,
            "RITESH KAR", "9703967413", "Used", true, now - 20 * day, 0, 0.0, 0L, 21000.0))
        saveTradeIn(ctx, TradeIn(0, "351000000000888", "ONEPLUS NORD 4", 9000.0,
            "ARJUN KAR", "9907439414", "Used", true, now - 60 * day, now - 30 * day, 11500.0, 0L, 0.0))
        saveVendor(ctx, Vendor(0, "CUTTACK MOBILE EXCHANGE", "9437012345", ""))
        saveVendor(ctx, Vendor(0, "BBSR USED PHONES", "9938012345", ""))

        val w = db(ctx).writableDatabase
        val fin = android.content.ContentValues()
        fin.put("ms", now - 20 * day); fin.put("inv", "MOBMAN/26-27/02038")
        fin.put("date", "20-Nov-2026"); fin.put("buyer", "ARJUN KAR"); fin.put("phone", "9907439414")
        fin.put("lender", "IDFC First Bank"); fin.put("tenure", 24); fin.put("loanId", "40626618")
        fin.put("financed", 15999.0); fin.put("disbursed", 15999.0); fin.put("status", "PENDING")
        fin.put("createdMs", now - 20 * day)
        w.insert("finance", null, fin)

        val led = android.content.ContentValues()
        led.put("id", now - 2 * day); led.put("date", "06-Dec-2026"); led.put("party", "SANDHYARANI SAMAL")
        led.put("type", "CREDIT"); led.put("amt", 5000.0); led.put("descr", "Paid part of the balance")
        w.insert("ledger", null, led)

        val exp = android.content.ContentValues()
        exp.put("ms", now - 4 * day); exp.put("note", "Shop rent"); exp.put("amount", 12000.0)
        w.insert("expenses", null, exp)

        val grn = android.content.ContentValues()
        grn.put("no", "CH-8842"); grn.put("distributor", "ACME DISTRIBUTORS"); grn.put("brand", "REDMI")
        grn.put("date", "05-Dec-2026"); grn.put("docType", "CHALLAN"); grn.put("paperTotal", 24000.0)
        grn.put("taxable", 20338.98); grn.put("gst", 3661.02); grn.put("total", 24000.0)
        grn.put("creditDays", 30); grn.put("status", "POSTED"); grn.put("createdAt", now - 3 * day)
        w.insert("grn", null, grn)
    }

    private fun insertBill(ctx: Context, ms: Long, inv: String, buyer: String, phone: String,
                           state: String, gst: String, total: Double, taxable: Double,
                           cgst: Double, sgst: Double, igst: Double, tax: Double, inter: Boolean,
                           model: String, serial: String, qty: Double, rate: Double, rateGst: Double,
                           lineTaxable: Double, lineTax: Double, brand: String, cost: Double,
                           profit: Double, paid: Double, balance: Double, cash: Double, upi: Double,
                           card: Double, finance: String, exchange: Double) {
        val lines = JSONArray()
        val o = JSONObject()
        o.put("desc", model); o.put("hsn", "8517"); o.put("qty", qty); o.put("rate", rate)
        o.put("serial", serial); o.put("unit", "pcs"); o.put("discount", 0.0)
        o.put("taxRate", rateGst); o.put("taxable", lineTaxable); o.put("tax", lineTax)
        o.put("cost", cost); o.put("costRate", rateGst); o.put("costExGst", cost / (1 + rateGst / 100))
        o.put("brand", brand); o.put("cls", "New")
        lines.put(o)
        val seller = JSONObject()
        seller.put("name", "MOBILE MANIA"); seller.put("state", "21"); seller.put("gst", "21ATOHY8756F1Z5")
        seller.put("addr", "COLLEGE SQUARE"); seller.put("phone", "9776172542")

        val cv = android.content.ContentValues()
        cv.put("ms", ms); cv.put("quote", 0); cv.put("inv", inv); cv.put("date", "01-Dec-2026")
        cv.put("buyer", buyer); cv.put("bphone", phone); cv.put("bstate", state); cv.put("bgst", gst)
        cv.put("bpin", "753004"); cv.put("baddr1", "KUMARPADA")
        cv.put("total", total); cv.put("taxable", taxable)
        cv.put("cgst", cgst); cv.put("sgst", sgst); cv.put("igst", igst); cv.put("tax", tax)
        cv.put("interState", if (inter) 1 else 0)
        cv.put("cogs", cost); cv.put("profit", profit)
        cv.put("paid", paid); cv.put("balance", balance)
        cv.put("cash", cash); cv.put("upi", upi); cv.put("card", card)
        cv.put("finance", finance); cv.put("exch", exchange); cv.put("bd", 0.0)
        cv.put("lines", lines.toString()); cv.put("seller", seller.toString())
        cv.put("cancelled", 0); cv.put("reported", 0); cv.put("posState", "21")
        cv.put("branch", "MAIN"); cv.put("series", "MOBMAN/26-27/"); cv.put("salesman", "SWAMENDU")
        db(ctx).writableDatabase.insert("bills", null, cv)
    }

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { MaterialTheme(colorScheme = AppColorScheme) { content() } }
        compose.waitForIdle()
        Thread.sleep(600)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/screens/$name.png")
    }

    // ---- the shop's day
    @Test fun s01_billing() = shot("s01-billing") { InvoiceScreen(false) }
    @Test fun s02_bills() = shot("s02-bills") { BillsScreen() }
    @Test fun s03_customers() = shot("s03-customers") { CrmScreen() }
    @Test fun s04_customer_page() {
        val ctx = RuntimeEnvironment.getApplication()
        shot("s04-customer-page") {
            CustomerPage("9776124931", ctx.getSharedPreferences("penkhata_data", Context.MODE_PRIVATE), {}, {})
        }
    }
    @Test fun s05_tradeins() = shot("s05-tradeins") { TradeInsScreen() }
    @Test fun s06_ledger() = shot("s06-ledger") { LedgerScreen() }

    // ---- stock
    @Test fun s07_stock() = shot("s07-stock") { StockScreen() }

    // ---- money and tax
    @Test fun s08_margin() = shot("s08-margin") { MarginScreen() }
    @Test fun s09_gst_returns() = shot("s09-gst-returns") { GstScreen() }
    @Test fun s10_reports() = shot("s10-reports") { GSTReportScreen() }
    @Test fun s11_sales_report() = shot("s11-sales-report") { SalesReportScreen() }
    @Test fun s12_finance() = shot("s12-finance") { FinanceScreen() }
    @Test fun s13_supplier_payments() = shot("s13-supplier-payments") { SupplierPayScreen() }
    @Test fun s14_schemes() = shot("s14-schemes") { SchemeScreen() }

    // ---- catalogues and setup
    @Test fun s15_price_list() = shot("s15-price-list") { PriceListScreen() }
    @Test fun s16_import_register() = shot("s16-import-register") { ImportScreen() }
    @Test fun s17_settings() = shot("s17-settings") { SettingsScreen(false, {}, {}) }
    @Test fun s18_about() = shot("s18-about") { AboutScreen({}, {}) }
    @Test fun s19_developer_options() = shot("s19-developer-options") { DevOptionsScreen({}) }

    // ---- sub-sections: the tabs, the segments, and the screens reached only by a button

    private fun shotAfter(name: String, vararg tags: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { MaterialTheme(colorScheme = AppColorScheme) { content() } }
        compose.waitForIdle()
        Thread.sleep(350)
        for (t in tags) {
            compose.onNodeWithTag(t).performClick()
            compose.waitForIdle()
            Thread.sleep(250)
        }
        Thread.sleep(450)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/screens/$name.png")
    }

    @Test fun s20_customers_segments() = shotAfter("s20-customers-segments", "crmSegment") { CrmScreen() }
    @Test fun s21_ledger_matrix() = shotAfter("s21-ledger-matrix", "tab_matrix") { LedgerScreen() }
    @Test fun s22_ledger_daybook() = shotAfter("s22-ledger-daybook", "tab_daybook") { LedgerScreen() }
    @Test fun s23_tradeins_collected() = shotAfter("s23-tradeins-collected", "sub_collected") { TradeInsScreen() }
    @Test fun s24_tradeins_all() = shotAfter("s24-tradeins-all", "sub_all") { TradeInsScreen() }
    @Test fun s25_sales_brands() = shotAfter("s25-sales-brands", "tab_brands") { SalesReportScreen() }
    @Test fun s26_sales_log() = shotAfter("s26-sales-log", "tab_log") { SalesReportScreen() }
    @Test fun s27_settings_team() = shotAfter("s27-settings-team", "sub_team") { SettingsScreen(false, {}, {}) }
    @Test fun s28_settings_security() = shotAfter("s28-settings-security", "sub_security") { SettingsScreen(false, {}, {}) }
    @Test fun s29_settings_backup() = shotAfter("s29-settings-backup", "sub_backup") { SettingsScreen(false, {}, {}) }

    @Test fun s30_stock_master_models() = shot("s30-stock-master-models") { StockMasterScreen({}) }
    @Test fun s31_stock_master_brands() = shotAfter("s31-stock-master-brands", "tab_brands") { StockMasterScreen({}) }
    @Test fun s32_stock_master_distributors() = shotAfter("s32-stock-master-distributors", "tab_distributors") { StockMasterScreen({}) }
    @Test fun s33_stock_master_vendors() = shotAfter("s33-stock-master-vendors", "tab_vendors") { StockMasterScreen({}) }

    @Test fun s34_goods_receipt() = shot("s34-goods-receipt") { GrnScreen({}) }
    @Test fun s35_stock_audit() = shot("s35-stock-audit") { StockAuditScreen({}) }
    @Test fun s36_purchase_entry() = shot("s36-purchase-entry") { PurchaseScreen({}) }
    // serial entry needs a real challan line to render; the fixture has none, and a picture of
    // an empty screen is worse than no picture. Covered by the goods receipt page instead.
    @Test fun s38_login() {
        val ctx = RuntimeEnvironment.getApplication()
        shot("s38-login") { LoginScreen(ctx.getSharedPreferences("penkhata_data", Context.MODE_PRIVATE), {}) }
    }
    @Test fun s39_onboarding() = shot("s39-onboarding") { OnboardingScreen({ _, _ -> }) }
    @Test fun s41_settlements() {
        val ctx = RuntimeEnvironment.getApplication()
        // a day with card and UPI money in it, so the screen has something to compare
        val cv = android.content.ContentValues()
        cv.put("ms", System.currentTimeMillis()); cv.put("quote", 0)
        cv.put("inv", "STRESS/26-27/00901")
        cv.put("date", java.text.SimpleDateFormat("dd-MMM-yyyy", java.util.Locale.ENGLISH).format(java.util.Date()))
        cv.put("buyer", "CARD CUSTOMER"); cv.put("total", 70000.0); cv.put("taxable", 59322.03)
        cv.put("cgst", 5338.98); cv.put("sgst", 5338.98); cv.put("igst", 0.0); cv.put("tax", 10677.97)
        cv.put("paid", 70000.0); cv.put("balance", 0.0); cv.put("card", 50000.0); cv.put("upi", 20000.0)
        cv.put("cash", 0.0); cv.put("lines", "[]"); cv.put("cancelled", 0); cv.put("seller", "{}")
        db(ctx).writableDatabase.insert("bills", null, cv)
        shot("s41-settlements") { SettlementsScreen() }
    }

    @Test fun s42_gstr2b() {
        val ctx = RuntimeEnvironment.getApplication()
        // a challan in the books that the 2B does not have, and one that it does
        fun grn(no: String, taxable: Double, gst: Double) {
            val cv = android.content.ContentValues()
            cv.put("no", no); cv.put("distributor", "ACME DISTRIBUTORS"); cv.put("brand", "REDMI")
            cv.put("date", "05-Dec-2026"); cv.put("taxable", taxable); cv.put("gst", gst)
            cv.put("total", taxable + gst); cv.put("reversal", "")
            db(ctx).writableDatabase.insert("grn", null, cv)
        }
        grn("INV/26-27/042", 50000.0, 9000.0)
        grn("INV/26-27/044", 30000.0, 5400.0)
        saveGstr2b(ctx, listOf(
            Gstr2bLine("21AABCU9603R1ZM", "ACME DISTRIBUTORS", "INV/26-27/042", "05-12-2026",
                50000.0, 0.0, 4500.0, 4500.0, 0.0, 59000.0, 0L),
            Gstr2bLine("21AABCU9603R1ZM", "ACME DISTRIBUTORS", "INV/26-27/099", "06-12-2026",
                10000.0, 0.0, 900.0, 900.0, 0.0, 11800.0, 0L)
        ))
        shot("s42-gstr2b") { Gstr2bScreen() }
    }

    @Test fun s43_margin_with_expenses() {
        val ctx = RuntimeEnvironment.getApplication()
        saveExpense(ctx, "Shop rent", 25000.0)
        saveExpense(ctx, "Salary", 18000.0)
        shot("s43-margin-expenses") { MarginScreen() }
    }

    @Test fun s40_bill_sheet() {
        val ctx = RuntimeEnvironment.getApplication()
        val ms = db(ctx).readableDatabase.rawQuery("SELECT ms FROM bills ORDER BY ms DESC LIMIT 1", null).use {
            if (it.moveToNext()) it.getLong(0) else 0L
        }
        shot("s40-bill-sheet") { BillSheet(ms, {}, {}) }
    }
}
