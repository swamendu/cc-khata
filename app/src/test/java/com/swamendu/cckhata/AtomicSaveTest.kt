package com.swamendu.cckhata

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// A trade-in writes two rows and a return writes two. If the second fails, the first must not
// survive: a purchase record with no phone on the shelf, or a phone gone with no document behind
// it, both leave the books wrong in a way nobody notices until the stock does not add up.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AtomicSaveTest {

    private fun count(table: String): Int {
        val ctx = RuntimeEnvironment.getApplication()
        return db(ctx).readableDatabase.rawQuery("SELECT COUNT(*) FROM $table", null).use {
            if (it.moveToNext()) it.getInt(0) else -1
        }
    }

    private fun tradeIn(imei: String) = TradeIn(0, imei, "REDMI NOTE 15", 6000.0, "RAJU", "9876543210",
        "Good", true, System.currentTimeMillis(), 0L, 0.0)

    @Test
    fun aGoodTradeInWritesBothRows() {
        val ctx = RuntimeEnvironment.getApplication()
        db(ctx).writableDatabase.delete("trade_ins", null, null)
        db(ctx).writableDatabase.delete("stock", null, null)

        val id = saveTradeIn(ctx, tradeIn("350600000009999"))
        assertEquals("the trade-in is saved", true, id > 0)
        assertEquals("the purchase is recorded", 1, count("trade_ins"))
        assertEquals("and the phone is on the shelf", 1, count("stock"))

        val margin = db(ctx).readableDatabase.rawQuery(
            "SELECT IFNULL(marginScheme,0) FROM stock WHERE imei = ?",
            arrayOf("350600000009999")).use { if (it.moveToNext()) it.getInt(0) else -1 }
        assertEquals("marked margin-scheme, because no credit was claimed on it", 1, margin)
    }

    @Test
    fun whenTheShelfWriteFailsThePurchaseGoesWithIt() {
        val ctx = RuntimeEnvironment.getApplication()
        db(ctx).writableDatabase.delete("trade_ins", null, null)
        db(ctx).writableDatabase.delete("stock", null, null)

        // take the stock table out of the way, so the second write in saveTradeIn must fail
        db(ctx).writableDatabase.execSQL("ALTER TABLE stock RENAME TO stock_hidden")
        val id = try {
            saveTradeIn(ctx, tradeIn("350600000008888"))
        } finally {
            db(ctx).writableDatabase.execSQL("ALTER TABLE stock_hidden RENAME TO stock")
        }

        assertEquals("the save reports failure", -1L, id)
        assertEquals("and the purchase record was rolled back, not left orphaned", 0, count("trade_ins"))
    }

    @Test
    fun aReturnMovesTheDocumentAndTheShelfTogether() {
        val ctx = RuntimeEnvironment.getApplication()
        db(ctx).writableDatabase.delete("debit_notes", null, null)
        db(ctx).writableDatabase.delete("stock", null, null)

        // one unit on the shelf to send back
        val cv = android.content.ContentValues()
        cv.put("model", "GALAXY S25"); cv.put("imei", "356289265726600"); cv.put("hsn", "8517")
        cv.put("cost", 92000.0); cv.put("mrp", 129999.0); cv.put("qty", 1); cv.put("supplier", "ACME")
        cv.put("addedOn", "01-Dec-2026"); cv.put("brand", "SAMSUNG"); cv.put("cls", "New")
        db(ctx).writableDatabase.insert("stock", null, cv)

        val id = saveDebitNote(ctx, DebitNote(0, "", "ACME", "10-Dec-2026", System.currentTimeMillis(),
            "GALAXY S25", "356289265726600", 1, 100000.0, 18000.0, 118000.0, "Faulty"))

        assertEquals("the debit note is saved", true, id > 0)
        assertEquals("the document exists", 1, count("debit_notes"))
        val left = db(ctx).readableDatabase.rawQuery(
            "SELECT IFNULL(SUM(qty),0) FROM stock WHERE imei = ?", arrayOf("356289265726600")).use {
            if (it.moveToNext()) it.getInt(0) else -1 }
        assertEquals("and the unit left the shelf", 0, left)
    }
}
