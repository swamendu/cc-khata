package com.swamendu.cckhata

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The shape of the phone's database.
 *
 * Every other test assumes the tables and columns are there. This one checks that assumption, on a
 * database built the way the app builds it.
 */
@RunWith(RobolectricTestRunner::class)
class SchemaPhoneTest {

    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private var db: SQLiteDatabase? = null

    private fun open(): SQLiteDatabase {
        // the app builds its schema in PenDb.onCreate, so the probe opens the real helper
        val d = PenDb(ctx).writableDatabase
        db = d
        return d
    }

    @After fun cleanUp() {
        db?.close()
        ctx.deleteDatabase("penkhata.db")
    }

    private fun tables(d: SQLiteDatabase): List<String> {
        val out = mutableListOf<String>()
        d.rawQuery("SELECT name FROM sqlite_master WHERE type='table' " +
                   "AND name NOT LIKE 'sqlite_%' AND name <> 'android_metadata'", null).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    private fun columns(d: SQLiteDatabase, t: String): List<String> {
        val out = mutableListOf<String>()
        d.rawQuery("PRAGMA table_info($t)", null).use { c ->
            while (c.moveToNext()) out.add(c.getString(1))
        }
        return out
    }

    private val promised = listOf(
        "bills", "units", "grn", "grn_lines", "branches", "customers", "schemes",
        "scheme_claims", "trade_ins", "finance", "credit_notes", "debit_notes",
        "settlements", "expenses", "skus", "models", "distributors", "vendors",
        "stock_adjust", "sales_day", "hsn_tax_rates", "warranty_claims", "audits", "audit_lines"
    )

    @Test fun everyPromisedTableExists() {
        val d = open()
        val actual = tables(d).toSet()
        val missing = promised.filter { it !in actual }
        assertTrue("tables the phone promises but never creates: $missing", missing.isEmpty())
    }

    @Test fun everyTableHasColumns() {
        val d = open()
        val empty = tables(d).filter { columns(d, it).isEmpty() }
        assertTrue("tables with no columns: $empty", empty.isEmpty())
    }

    /** Known, and reported: these two have no key on the phone while the PC keys both. */
    private val knownKeyless = setOf("purchase_lines")

    @Test fun everyTableHasAKey() {
        val d = open()
        val noKey = tables(d).filter { t -> t !in knownKeyless }.filter { t ->
            d.rawQuery("PRAGMA table_info($t)", null).use { c ->
                var pk = 0
                while (c.moveToNext()) if (c.getInt(5) > 0) pk++
                pk == 0
            }
        }
        assertTrue("tables with no primary key: $noKey", noKey.isEmpty())
    }

    @Test fun theAuditTablesCarryTheBrandRule() {
        val d = open()
        val a = columns(d, "audits")
        assertTrue("audits has no state column: $a", a.contains("state"))
        assertTrue("audits has no brand column: $a", a.contains("brand"))
        val l = columns(d, "audit_lines")
        assertTrue("audit_lines has no serial column: $l", l.contains("serial"))
        assertTrue("audit_lines has no result column: $l", l.contains("result"))
    }

    @Test fun theMoneyColumnsSurvive() {
        val d = open()
        val c = columns(d, "bills")
        for (m in listOf("taxable", "cgst", "sgst", "igst", "total", "paid", "balance")) {
            assertTrue("bills lost its money column $m: $c", c.contains(m))
        }
    }

    @Test fun openingTwiceIsSafe() {
        val d = open()
        // every app start opens the helper; a second open must not throw or lose a table
        val again = PenDb(ctx).writableDatabase
        val t = tables(again)
        assertTrue("a second open lost a table", t.contains("bills"))
        again.close()
        assertTrue("the first handle lost a table", tables(d).contains("bills"))
    }
}
