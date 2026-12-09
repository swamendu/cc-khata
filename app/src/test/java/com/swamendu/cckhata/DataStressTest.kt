package com.swamendu.cckhata

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// A year of trading thrown at the real loaders, then the screens checked against each other.
// Every screen computes its own total from its own query, so the question is not whether one
// number is right but whether they all agree.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class DataStressTest {

    private val day = 86400000L
    private var now = 0L
    private val monthStart = LongArray(12)
    private val monthEnd = LongArray(12)
    private var billsMade = 0

    private fun near(what: String, got: Double, want: Double) =
        assertEquals(what, want, got, 0.05)

    private fun timed(what: String, block: () -> Unit): Long {
        val t0 = System.currentTimeMillis()
        block()
        val ms = System.currentTimeMillis() - t0
        println("  %-28s %5d ms".format(what, ms))
        assertTrue(what + " took " + ms + " ms", ms < 4000)
        return ms
    }

    @Before
    fun seedAYear() {
        val ctx = RuntimeEnvironment.getApplication()
        now = System.currentTimeMillis()
        // The database is not reset between tests in a class, so bills piled up and the summary
        // table went stale against them. Each test gets its own shop, emptied first.
        listOf("bills", "stock", "customers", "sales_day", "trade_ins", "ledger", "grn",
               "finance", "expenses", "units", "credit_notes", "vendors").forEach { t ->
            try { db(ctx).writableDatabase.delete(t, null, null) } catch (e: Exception) { }
        }
        ctx.getSharedPreferences("penkhata_data", Context.MODE_PRIVATE).edit().apply {
            putString("sName", "STRESS SHOP")
            putString("sState", "21")
            putString("sGst", "21ATOHY8756F1Z5")
            putString("sPincode", "753003")
            putString("defTax", "18")
        }.commit()
        ensureBranch(ctx)

        // twelve months back from this one, so every month has bills on both sides of it
        val cal = Calendar.getInstance()
        for (m in 0 until 12) {
            cal.timeInMillis = now
            cal.set(Calendar.DAY_OF_MONTH, 1); cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            cal.add(Calendar.MONTH, -m)
            monthStart[m] = cal.timeInMillis
            cal.add(Calendar.MONTH, 1)
            monthEnd[m] = cal.timeInMillis
        }

        val stock = mutableListOf<StockEntry>()
        var serial = 356000000000000L
        for (i in 0 until 60) {
            stock.add(StockEntry(1000L + i, "MODEL " + (i % 12), (serial++).toString(), "8517",
                8000.0 + i * 500, 12000.0 + i * 700, 1, "DIST " + (i % 4), "01-Apr-2026",
                "BRAND" + (i % 5), "mobile", "8/256"))
        }
        saveStock(ctx, stock)

        var phone = 9000000000L
        for (i in 0 until 120) {
            upsertCustomer(ctx, BuyerInfo("CUSTOMER " + i, "ADDR", "", "", "753004",
                (phone++).toString(), if (i % 5 == 0) "21AABCU9603R1ZM" else "", "21"),
                now - (i % 400) * day)
        }

        // 20 bills a month for 12 months
        val w = db(ctx).writableDatabase
        var inv = 1
        for (m in 0 until 12) {
            val span = (monthEnd[m] - monthStart[m])
            for (b in 0 until 20) {
                val ms = monthStart[m] + (span * (b + 1)) / 21
                val qty = 1.0 + (b % 3)
                val rate = 9000.0 + (b % 7) * 4000
                val gross = qty * rate
                val taxable = gross / 1.18
                val tax = gross - taxable
                val cogs = (rate * 0.82) * qty
                val exchange = if (b % 9 == 0) 2000.0 else 0.0
                val financed = if (b % 11 == 0) gross else 0.0
                val paid = gross - exchange - financed
                val customer = "CUSTOMER " + ((m * 7 + b) % 120)
                val custPhone = (9000000000L + ((m * 7 + b) % 120)).toString()

                val lines = JSONArray()
                val o = JSONObject()
                o.put("desc", "MODEL " + (b % 12)); o.put("hsn", "8517"); o.put("qty", qty)
                o.put("rate", rate); o.put("taxRate", 18.0); o.put("discount", 0.0)
                o.put("taxable", taxable); o.put("tax", tax)
                o.put("cost", cogs); o.put("costRate", 18.0); o.put("costExGst", cogs / 1.18)
                o.put("brand", "BRAND" + (b % 5)); o.put("cls", "New")
                lines.put(o)

                val cv = android.content.ContentValues()
                cv.put("ms", ms); cv.put("quote", 0)
                cv.put("inv", "STRESS/26-27/%05d".format(inv++))
                cv.put("date", SimpleDateFormat("dd-MMM-yyyy", Locale.ENGLISH).format(Date(ms)))
                cv.put("buyer", customer); cv.put("bphone", custPhone); cv.put("bstate", "21")
                cv.put("bgst", if ((m * 7 + b) % 5 == 0) "21AABCU9603R1ZM" else "")
                cv.put("total", gross); cv.put("taxable", taxable)
                cv.put("cgst", tax / 2); cv.put("sgst", tax / 2); cv.put("igst", 0.0); cv.put("tax", tax)
                cv.put("interState", 0); cv.put("cogs", cogs); cv.put("profit", taxable - cogs / 1.18)
                cv.put("paid", paid); cv.put("balance", 0.0)
                cv.put("cash", paid); cv.put("upi", 0.0); cv.put("card", 0.0)
                cv.put("finance", if (financed > 0) "FINANCE|HDFC Bank|12|1000|" + financed.toInt() + "|1" else "")
                cv.put("exch", exchange)
                cv.put("lines", lines.toString())
                cv.put("seller", "{}")
                cv.put("cancelled", 0); cv.put("reported", 0); cv.put("posState", "21")
                cv.put("branch", "MAIN"); cv.put("series", "STRESS/26-27/")
                w.insert("bills", null, cv)
                billsMade++
            }
        }
        println("seeded " + billsMade + " bills across 12 months, 120 customers, 60 units")
    }

    @Test
    fun everyScreenAgreesAboutOneMonth() {
        val ctx = RuntimeEnvironment.getApplication()
        val m = 1                       // last month, which has bills on both sides of it
        val from = monthStart[m]; val to = monthEnd[m]

        println("\n--- month " + SimpleDateFormat("MMM yyyy", Locale.ENGLISH).format(Date(from)) + " ---")

        var rows = emptyList<SaleRow>()
        var dayRows = emptyList<DayBrand>()
        var g: Gstr1? = null
        var margin: MarginReport? = null

        timed("loadSalesRows") { rows = loadSalesRows(ctx, from, to) }
        timed("loadSalesDay") {
            if (salesDayIsEmpty(ctx) || !salesDayHasMs(ctx)) rebuildSalesDay(ctx)
            dayRows = loadSalesDay(ctx, from, to)
        }
        timed("loadGstr1") { g = loadGstr1(ctx, from, to) }
        timed("loadMargin") { margin = loadMargin(ctx, from, to) }

        val billTaxable = rows.sumOf { it.amount }
        val billUnits = rows.sumOf { it.qty }
        val billCount = rows.map { it.inv }.distinct().size

        println("  bills " + billCount + " | units " + billUnits + " | taxable " + billTaxable)

        // the sales report's two sources must agree - this is what PP-12 broke
        near("sales report value == the bill lines", dayRows.sumOf { it.value }, billTaxable)
        near("sales report units == the bill lines", dayRows.sumOf { it.units }, billUnits)

        // and the tax return must agree with the same month
        near("GSTR-1 taxable == the bill lines", g!!.taxable, billTaxable)
        near("GSTR-1 total == taxable + tax", g!!.total, g!!.taxable + g!!.cgst + g!!.sgst + g!!.igst)

        // and the margin report reads the same sales
        near("margin sales == the bill lines", margin!!.sales, billTaxable)

        assertTrue("the month has bills", billCount > 0)
        assertTrue("no NaN in the margin", !margin!!.sales.isNaN() && !margin!!.net.isNaN())
    }

    @Test
    fun aMonthWithNothingInItSaysNothing() {
        val ctx = RuntimeEnvironment.getApplication()
        val future = now + 400L * day
        val rows = loadSalesRows(ctx, future, future + 30L * day)
        assertEquals("no rows in an empty month", 0, rows.size)
        if (salesDayIsEmpty(ctx) || !salesDayHasMs(ctx)) rebuildSalesDay(ctx)
        val days = loadSalesDay(ctx, future, future + 30L * day)
        assertEquals("no day rows in an empty month", 0, days.size)
        val g = loadGstr1(ctx, future, future + 30L * day)
        near("no taxable in an empty month", g.taxable, 0.0)
    }

    @Test
    fun everyMonthMatchesItsOwnBills() {
        val ctx = RuntimeEnvironment.getApplication()
        if (salesDayIsEmpty(ctx) || !salesDayHasMs(ctx)) rebuildSalesDay(ctx)
        var checked = 0
        for (m in 0 until 12) {
            val rows = loadSalesRows(ctx, monthStart[m], monthEnd[m])
            if (rows.isEmpty()) continue
            val days = loadSalesDay(ctx, monthStart[m], monthEnd[m])
            near("month " + m + " value", days.sumOf { it.value }, rows.sumOf { it.amount })
            near("month " + m + " units", days.sumOf { it.units }, rows.sumOf { it.qty })
            checked++
        }
        println("  checked " + checked + " months against their own bills")
        assertTrue("most months had bills", checked >= 10)
    }

    @Test
    fun theCustomerOverviewHoldsUpAtVolume() {
        val ctx = RuntimeEnvironment.getApplication()
        var agg: CrmAggregate? = null
        var list = emptyList<CustomerRow>()
        timed("customerAggregates") { agg = customerAggregates(ctx, now, monthStart[0]) }
        timed("loadCustomerRows") { list = loadCustomerRows(ctx) }
        assertEquals("the grid counts every customer", agg!!.total, list.size)
        assertEquals("the grid adds up", agg!!.grid.sum(), agg!!.total)
        val maxBills = list.maxOfOrNull { it.bills } ?: 0
        println("  " + list.size + " customers, busiest has " + maxBills + " bills")
    }

    @Test
    fun theTradeInAndStockScreensHoldUp() {
        val ctx = RuntimeEnvironment.getApplication()
        var stock = emptyList<StockEntry>()
        var trades = emptyList<TradeIn>()
        timed("loadStock") { stock = loadStock(ctx) }
        timed("loadTradeIns") { trades = loadTradeIns(ctx) }
        timed("loadInvoices") { loadInvoices(ctx) }
        timed("loadLedger") { loadLedger(ctx) }
        assertEquals("stock units seeded", 60, stock.sumOf { it.qty }.toInt())
        assertTrue("trade-ins readable", trades.size >= 0)
    }
}
