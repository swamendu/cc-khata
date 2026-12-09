package com.swamendu.cckhata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// computeBill is the formula every invoice passes through, and until now it was only tested by a
// Python mirror of my own reading of it. This calls the real function.
class BillMathTest {

    private fun item(rate: Double, taxRate: Double = 18.0, discount: Double = 0.0,
                     qty: Double = 1.0, marginCost: Double = 0.0) =
        InvItem("TEST", "", "8517", qty, rate, "pcs", taxRate, discount, "", "", marginCost)

    private fun near(what: String, got: Double, want: Double) =
        assertEquals(what, want, got, 0.011)

    @Test
    fun aPlainBillAddsUp() {
        val c = computeBill(listOf(item(22000.0)), 0.0, 0.0, 22000.0, 0.0, 0.0, "21", "21")
        near("taxable", c.taxable, 18644.07)
        near("tax", c.totalTax, 3355.93)
        near("total", c.taxable + c.totalTax, 22000.0)
        near("grand", c.grand, 22000.0)
        near("cgst is half the tax", c.cgst, c.totalTax / 2)
        near("sgst is half the tax", c.sgst, c.totalTax / 2)
        near("no igst inside the state", c.igst, 0.0)
        assertTrue("inside the state", !c.interState)
    }

    @Test
    fun theTwoDiscountConventionsDiffer() {
        val off = computeBill(listOf(item(22000.0, discount = 5.0)), 0.0, 0.0, 0.0, 0.0, 0.0, "21", "21", false)
        val divisor = computeBill(listOf(item(22000.0, discount = 5.0)), 0.0, 0.0, 0.0, 0.0, 0.0, "21", "21", true)
        near("5 per cent off the price", off.taxable + off.totalTax, 20900.0)
        near("5 per cent as a divisor", divisor.taxable + divisor.totalTax, 20953.0)
        assertTrue("the divisor convention charges more", divisor.grand > off.grand)
    }

    @Test
    fun aBillDiscountComesOffTheWholeAndKeepsTheTaxRight() {
        val c = computeBill(listOf(item(22000.0)), 400.0, 0.0, 0.0, 0.0, 0.0, "21", "21")
        near("after the bill discount", c.taxable + c.totalTax, 21600.0)
        near("the rounding line reconciles", c.taxable + c.totalTax + c.roundOff, c.grand)
    }

    @Test
    fun anExchangeReducesWhatIsPaidNotWhatIsSold() {
        val c = computeBill(listOf(item(22000.0)), 0.0, 3000.0, 18000.0, 0.0, 0.0, "21", "21")
        near("the sale is untouched", c.taxable + c.totalTax, 22000.0)
        near("what the customer pays", c.grand, 19000.0)
        near("and it balances", c.balance, 1000.0)
    }

    @Test
    fun aTradedInPhoneIsTaxedOnTheMarginOnly() {
        val c = computeBill(listOf(item(22000.0, marginCost = 18000.0)), 0.0, 0.0, 0.0, 0.0, 0.0, "21", "21")
        near("only the margin is taxed", c.taxable + c.totalTax, 4000.0)
        near("the taxable part", c.taxable, 3389.83)
    }

    @Test
    fun aBuybackAboveThePriceCarriesNoNegativeTax() {
        val c = computeBill(listOf(item(22000.0, marginCost = 25000.0)), 0.0, 0.0, 0.0, 0.0, 0.0, "21", "21")
        assertEquals("no tax on a negative margin", 0.0, c.totalTax, 0.001)
    }

    @Test
    fun acrossAStateLineItIsIgst() {
        val c = computeBill(listOf(item(1000.0)), 0.0, 0.0, 0.0, 0.0, 0.0, "21", "29")
        assertTrue("inter-state", c.interState)
        near("igst is the whole tax", c.igst, c.totalTax)
        near("no cgst", c.cgst, 0.0)
        near("no sgst", c.sgst, 0.0)
    }

    @Test
    fun aMixedRateBillKeepsEachRate() {
        val one = computeBill(listOf(item(10000.0)), 0.0, 0.0, 0.0, 0.0, 0.0, "21", "21")
        val two = computeBill(listOf(item(10000.0, taxRate = 28.0)), 0.0, 0.0, 0.0, 0.0, 0.0, "21", "21")
        val mixed = computeBill(listOf(item(10000.0), item(10000.0, taxRate = 28.0)),
            500.0, 0.0, 0.0, 0.0, 0.0, "21", "21")
        near("the bill discount lands on both", mixed.taxable + mixed.totalTax, 19500.0)
        val expectedTax = (one.totalTax + two.totalTax) * 19500.0 / 20000.0
        near("each rate keeps its share of the tax", mixed.totalTax, expectedTax)
    }

    @Test
    fun aQuantityOfThreeMultipliesCorrectly() {
        val c = computeBill(listOf(item(1000.0, qty = 3.0)), 0.0, 0.0, 0.0, 0.0, 0.0, "21", "21")
        near("three units", c.taxable + c.totalTax, 3000.0)
        near("gross", c.gross, 3000.0)
    }

    @Test
    fun aZeroBillDoesNotDivideByZero() {
        val c = computeBill(emptyList(), 0.0, 0.0, 0.0, 0.0, 0.0, "21", "21")
        near("nothing to pay", c.grand, 0.0)
        assertTrue("no NaN anywhere", !c.taxable.isNaN() && !c.totalTax.isNaN() && !c.grand.isNaN())
    }

    @Test
    fun thePartsAlwaysAddUpToTheWhole() {
        // the property that matters on every bill: the printed rows reconcile
        val cases = listOf(
            Triple(22000.0, 0.0, 0.0), Triple(22000.0, 5.0, 400.0),
            Triple(999.0, 0.0, 0.0), Triple(12345.67, 3.5, 123.0),
            Triple(15999.0, 0.0, 1000.0))
        for ((rate, disc, billDisc) in cases) {
            val c = computeBill(listOf(item(rate, discount = disc)), billDisc, 0.0, 0.0, 0.0, 0.0, "21", "21", false)
            near("rows reconcile at $rate", c.taxable + c.totalTax + c.roundOff, c.grand + c.exchange)
        }
    }
}
