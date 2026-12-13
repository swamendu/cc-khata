package com.swamendu.cckhata

import android.content.Context
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// A backup that silently drops a table is worse than one that fails: the restore reports success,
// the shop looks right, and a credit note or a purchase has quietly gone. These tests write a row,
// dump it, wipe the table, restore it, and check the row came back.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BackupRoundTripTest {

    private fun ctx(): Context = RuntimeEnvironment.getApplication()

    private fun wipe(table: String) {
        db(ctx()).writableDatabase.delete(table, null, null)
    }

    private fun rows(table: String): Int =
        db(ctx()).readableDatabase.rawQuery("SELECT COUNT(*) FROM $table", null).use {
            if (it.moveToNext()) it.getInt(0) else -1
        }

    private fun roundTrip(table: String, cols: List<String>) {
        val before = dumpTable(ctx(), table, cols)
        assertTrue("$table had nothing to dump", before.length() > 0)
        wipe(table)
        assertEquals("$table was not wiped for the test", 0, rows(table))
        val restored = restoreTable(ctx(), table, cols, before)
        assertEquals("$table came back whole", before.length(), restored)
        assertEquals("$table has its rows again", before.length(), rows(table))
    }

    @Test
    fun aCreditNoteSurvivesARestore() {
        val ctx = ctx()
        wipe("credit_notes")
        val cv = android.content.ContentValues()
        cv.put("cnNo", "CN/2627/001"); cv.put("billInv", "MM/2627/0912/001")
        cv.put("billMs", 1L); cv.put("date", "10-Dec-2026"); cv.put("ms", 2L)
        cv.put("taxable", 1000.0); cv.put("cgst", 90.0); cv.put("sgst", 90.0)
        cv.put("igst", 0.0); cv.put("tax", 180.0); cv.put("total", 1180.0)
        cv.put("reason", "Returned"); cv.put("who", "RAJU")
        db(ctx).writableDatabase.insert("credit_notes", null, cv)
        roundTrip("credit_notes", listOf("id", "cnNo", "billInv", "billMs", "date", "ms", "taxable",
            "cgst", "sgst", "igst", "tax", "total", "reason", "who"))
    }

    @Test
    fun aReturnToTheDistributorSurvivesARestore() {
        val ctx = ctx()
        wipe("debit_notes")
        val cv = android.content.ContentValues()
        cv.put("distributor", "ACME"); cv.put("date", "10-Dec-2026"); cv.put("ms", 5L)
        cv.put("model", "GALAXY S25"); cv.put("imei", "356289265726600"); cv.put("qty", 1)
        cv.put("taxable", 100000.0); cv.put("gst", 18000.0); cv.put("total", 118000.0)
        cv.put("reason", "Faulty")
        db(ctx).writableDatabase.insert("debit_notes", null, cv)
        roundTrip("debit_notes", listOf("id", "no", "distributor", "date", "ms", "model", "imei",
            "qty", "taxable", "gst", "total", "reason"))
    }

    @Test
    fun whatLandedInTheBankSurvivesARestore() {
        val ctx = ctx()
        wipe("card_settlements")
        val cv = android.content.ContentValues()
        cv.put("day", "10-Dec-2026"); cv.put("mode", "CARD"); cv.put("expected", 50000.0)
        cv.put("actual", 49400.0); cv.put("note", "charge"); cv.put("ms", 7L)
        db(ctx).writableDatabase.insert("card_settlements", null, cv)
        roundTrip("card_settlements", listOf("day", "mode", "expected", "actual", "note", "ms"))
    }

    @Test
    fun anImportedTwoBSurvivesARestore() {
        val ctx = ctx()
        wipe("gstr2b")
        val cv = android.content.ContentValues()
        cv.put("gstin", "21AABCU9603R1ZM"); cv.put("supplier", "ACME"); cv.put("invNo", "INV/1")
        cv.put("invDate", "10-Dec-2026"); cv.put("taxable", 50000.0); cv.put("cgst", 4500.0)
        cv.put("sgst", 4500.0); cv.put("igst", 0.0); cv.put("cess", 0.0); cv.put("total", 59000.0)
        cv.put("ms", 9L); cv.put("importMs", 11L)
        db(ctx).writableDatabase.insert("gstr2b", null, cv)
        roundTrip("gstr2b", listOf("id", "gstin", "supplier", "invNo", "invDate", "taxable", "igst",
            "cgst", "sgst", "cess", "total", "ms", "importMs"))
    }

    @Test
    fun everyBackedUpTableExistsAndItsColumnsAreReal() {
        val ctx = ctx()
        for ((table, cols) in BACKUP_TABLES) {
            val real = tableColumns(ctx, table)
            assertTrue("$table is in the backup map but not in the schema", real.isNotEmpty())
            val absent = cols.filter { it !in real }
            assertEquals("$table names columns that do not exist: $absent", emptyList<String>(), absent)
        }
    }

    @Test
    fun aSchemeKeepsItsSlabs() {
        val ctx = ctx()
        wipe("scheme_slabs")
        val cv = android.content.ContentValues()
        cv.put("schemeId", 1L); cv.put("fromQty", 1); cv.put("toQty", 10); cv.put("perUnit", 50.0)
        db(ctx).writableDatabase.insert("scheme_slabs", null, cv)
        roundTrip("scheme_slabs", listOf("id", "schemeId", "fromQty", "toQty", "perUnit"))
    }
}
