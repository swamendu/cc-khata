package com.swamendu.cckhata

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A price under the brand's MOP is asked for, not billed - on the phone as on the PC.
 */
@RunWith(RobolectricTestRunner::class)
class MopFloorTest {

    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @After fun cleanUp() { ctx.deleteDatabase("penkhata.db") }

    /** The price-list import is what writes an MOP onto a sku; the probe does the same by hand. */
    private fun giveMop(sku: String, mop: Double) {
        val cv = android.content.ContentValues(); cv.put("mop", mop); cv.put("mrp", mop)
        db(ctx).writableDatabase.update("skus", cv, "sku=?", arrayOf(sku))
    }

    private fun item(model: String, qty: Double = 1.0, rate: Double = 30000.0) =
        InvItem(desc = model, serial = "111111111111111", hsn = "85171300", qty = qty, rate = rate,
            unit = "PCS", taxRate = 18.0)

    @Test fun aShopWithNoPriceListHasNoFloor() {
        assertEquals(0.0, mopFloorOf(ctx, listOf(item("REDMI NOTE 15"))), 0.001)
    }

    @Test fun theFloorIsTheMopTimesTheQuantity() {
        saveSku(ctx, SkuInfo(sku = "REDMI NOTE 15", brand = "REDMI", category = "mobile",
            model = "REDMI NOTE 15", variant = "", hsn = "85171300", gstRate = 18.0,
            mrp = 37999.0, identType = "SERIAL", modelCode = "", dp = 34134.0, mop = 35499.0,
            cashPrice = 35499.0, cardPrice = 33499.0, financePrice = 0.0))
        giveMop("REDMI NOTE 15", 35499.0)
        assertEquals(35499.0, mopFloorOf(ctx, listOf(item("REDMI NOTE 15"))), 0.001)
        assertEquals(70998.0, mopFloorOf(ctx, listOf(item("REDMI NOTE 15", qty = 2.0))), 0.001)
    }

    @Test fun aLineWithNoMopAddsNothing() {
        saveSku(ctx, SkuInfo(sku = "REDMI NOTE 15", brand = "REDMI", category = "mobile",
            model = "REDMI NOTE 15", variant = "", hsn = "85171300", gstRate = 18.0,
            mrp = 37999.0, identType = "SERIAL", modelCode = "", dp = 34134.0, mop = 35499.0,
            cashPrice = 35499.0, cardPrice = 33499.0, financePrice = 0.0))
        giveMop("REDMI NOTE 15", 35499.0)
        val floor = mopFloorOf(ctx, listOf(item("REDMI NOTE 15"), item("A COVER", qty = 3.0, rate = 199.0)))
        assertEquals(35499.0, floor, 0.001)
    }
}
