package com.swamendu.cckhata

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// The 2B reconciliation decides whether input credit is safe. Its two weak points are how an
// invoice number is compared, and how a 2B line is tied to a challan in the books.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class Gstr2bTest {

    @Test
    fun theSameInvoiceWrittenThreeWaysComparesEqual() {
        val a = normaliseInvNo("INV/26-27/042")
        assertEquals("punctuation and leading zeros do not matter", a, normaliseInvNo("inv-2627-42"))
        assertEquals("nor case", a, normaliseInvNo("Inv/2627/042"))
        assertEquals("a bare number matches too", normaliseInvNo("042"), normaliseInvNo("42"))
        assertEquals("but two different invoices stay different",
            false, normaliseInvNo("INV/26-27/042") == normaliseInvNo("INV/26-27/043"))
        assertEquals("an empty number normalises to nothing", "", normaliseInvNo("   "))
    }

    @Test
    fun thePortalLayoutIsRead() {
        val table = listOf(
            listOf("GSTIN of supplier", "Trade/Legal name", "Invoice number", "Invoice Date",
                "Taxable Value", "Integrated Tax", "Central Tax", "State Tax", "Cess", "Invoice Value"),
            listOf("21AABCU9603R1ZM", "ACME DISTRIBUTORS", "INV/26-27/042", "05-12-2026",
                "50,000.00", "0", "4,500.00", "4,500.00", "0", "59,000.00")
        )
        val lines = parseGstr2bTable(table)
        assertEquals("one invoice read", 1, lines.size)
        val l = lines[0]
        assertEquals("the gstin", "21AABCU9603R1ZM", l.gstin)
        assertEquals("the supplier", "ACME DISTRIBUTORS", l.supplier)
        assertEquals("the taxable value, commas removed", 50000.0, l.taxable, 0.01)
        assertEquals("cgst", 4500.0, l.cgst, 0.01)
        assertEquals("sgst", 4500.0, l.sgst, 0.01)
        assertEquals("the tax adds up", 9000.0, l.tax, 0.01)
    }

    @Test
    fun aRowWithoutAGstinIsSkipped() {
        val table = listOf(
            listOf("GSTIN", "Invoice number", "Taxable Value"),
            listOf("", "INV/1", "100"),
            listOf("21AABCU9603R1ZM", "", "100"),
            listOf("21AABCU9603R1ZM", "INV/2", "100")
        )
        assertEquals("only the complete row survives", 1, parseGstr2bTable(table).size)
    }

    @Test
    fun aFileWithNoGstinColumnSaysNothingRatherThanGuessing() {
        val table = listOf(listOf("Item", "Qty", "Rate"), listOf("PHONE", "1", "100"))
        assertEquals("no invoices invented", 0, parseGstr2bTable(table).size)
        assertEquals("an empty table is safe", 0, parseGstr2bTable(emptyList()).size)
    }

    @Test
    fun theMatchSortsInvoicesIntoTheFourBuckets() {
        val ctx = RuntimeEnvironment.getApplication()
        db(ctx).writableDatabase.delete("grn", null, null)
        db(ctx).writableDatabase.delete("gstr2b", null, null)

        // three challans in the books
        fun grn(no: String, dist: String, taxable: Double, gst: Double) {
            val cv = android.content.ContentValues()
            cv.put("no", no); cv.put("distributor", dist); cv.put("taxable", taxable); cv.put("gst", gst)
            cv.put("date", "05-Dec-2026"); cv.put("total", taxable + gst); cv.put("reversal", "")
            db(ctx).writableDatabase.insert("grn", null, cv)
        }
        grn("INV/26-27/042", "ACME", 50000.0, 9000.0)
        grn("INV/26-27/043", "ACME", 20000.0, 3600.0)
        grn("INV/26-27/044", "ACME", 30000.0, 5400.0)

        // the 2B: one agrees, one disagrees, one is only in the 2B, and 044 is missing from it
        saveGstr2b(ctx, listOf(
            Gstr2bLine("21AABCU9603R1ZM", "ACME", "INV/26-27/042", "05-12-2026", 50000.0, 0.0, 4500.0, 4500.0, 0.0, 59000.0, 0L),
            Gstr2bLine("21AABCU9603R1ZM", "ACME", "INV/26-27/043", "05-12-2026", 18000.0, 0.0, 1620.0, 1620.0, 0.0, 21240.0, 0L),
            Gstr2bLine("21AABCU9603R1ZM", "ACME", "INV/26-27/099", "06-12-2026", 10000.0, 0.0, 900.0, 900.0, 0.0, 11800.0, 0L)
        ))

        val m = matchGstr2b(ctx)
        assertEquals("one agrees", 1, m.matched.size)
        assertEquals("one disagrees on the amount", 1, m.differs.size)
        assertEquals("one is only in the 2B", 1, m.onlyIn2b.size)
        assertEquals("and one challan the supplier never filed", 1, m.onlyInBooks.size)
        assertEquals("the unfiled challan is the credit at risk", 5400.0, m.itcAtRisk, 0.01)
        assertEquals("its invoice number is named", "INV/26-27/044", m.onlyInBooks[0].invNo)
        assertEquals("the 2B's own tax is totalled", 4500.0 + 4500.0 + 1620.0 + 1620.0 + 900.0 + 900.0, m.itcDeclared, 0.01)
    }

    @Test
    fun anEmpty2bLeavesEveryChallanAtRisk() {
        val ctx = RuntimeEnvironment.getApplication()
        db(ctx).writableDatabase.delete("grn", null, null)
        db(ctx).writableDatabase.delete("gstr2b", null, null)
        val cv = android.content.ContentValues()
        cv.put("no", "INV/1"); cv.put("distributor", "ACME"); cv.put("taxable", 1000.0); cv.put("gst", 180.0)
        cv.put("reversal", "")
        db(ctx).writableDatabase.insert("grn", null, cv)

        val m = matchGstr2b(ctx)
        assertEquals("nothing matched", 0, m.matched.size)
        assertEquals("the challan is at risk", 1, m.onlyInBooks.size)
        assertEquals("and its credit is counted", 180.0, m.itcAtRisk, 0.01)
    }

    @Test
    fun thePortalPdfIsReadWhenItsShapeIsRecognisable() {
        // a line as the portal prints it: gstin, name, invoice, date, value, then the tax columns
        val text = """
            GSTIN of supplier  Trade name  Invoice number  Invoice Date  Invoice Value  Taxable Value  IGST  CGST  SGST  Cess
            21AABCU9603R1ZM ACME DISTRIBUTORS INV/26-27/042 05-12-2026 59000.00 50000.00 0.00 4500.00 4500.00 0.00
        """.trimIndent()
        val lines = parseGstr2bText(text)
        assertEquals("one invoice read from the text", 1, lines.size)
        val l = lines[0]
        assertEquals("the gstin", "21AABCU9603R1ZM", l.gstin)
        assertEquals("the invoice number", "INV/26-27/042", l.invNo)
        assertEquals("the taxable value is the first of the five tail figures", 50000.0, l.taxable, 0.01)
        assertEquals("cgst", 4500.0, l.cgst, 0.01)
        assertEquals("sgst", 4500.0, l.sgst, 0.01)
        assertEquals("the tax adds up", 9000.0, l.tax, 0.01)
    }

    @Test
    fun aPdfWithoutInvoicesGivesNothingRatherThanGuesses() {
        assertEquals("prose is not an invoice", 0, parseGstr2bText("GSTR-2B summary for December 2026. No invoices.").size)
        assertEquals("an empty document is safe", 0, parseGstr2bText("").size)
        // a gstin with no invoice number and no figures is not enough
        assertEquals("a bare gstin is not an invoice", 0,
            parseGstr2bText("21AABCU9603R1ZM ACME DISTRIBUTORS").size)
    }
}
