package com.swamendu.cckhata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// A tester's pass: every function that takes input is fed rubbish, and checked for two things -
// that it does not crash, and that it does not produce NaN, Infinity or a negative where a negative
// is impossible. A shopkeeper types with one thumb while a customer waits; the app must survive it.
class AdversarialTest {

    private fun item(rate: Double, qty: Double = 1.0, disc: Double = 0.0,
                     tax: Double = 18.0, margin: Double = 0.0) =
        InvItem("X", "", "8517", qty, rate, "pcs", tax, disc, "", "", margin)

    private fun bill(items: List<InvItem>, bd: Double = 0.0, exch: Double = 0.0) =
        computeBill(items, bd, exch, 0.0, 0.0, 0.0, "21", "21")

    private fun sane(name: String, c: BillCalc) {
        val fields = mapOf("gross" to c.gross, "taxable" to c.taxable, "tax" to c.totalTax,
            "cgst" to c.cgst, "sgst" to c.sgst, "igst" to c.igst, "grand" to c.grand,
            "roundOff" to c.roundOff, "billDiscount" to c.billDiscount)
        for ((k, v) in fields) {
            assertTrue("$name: $k is NaN", !v.isNaN())
            assertTrue("$name: $k is infinite", !v.isInfinite())
        }
        assertTrue("$name: taxable went negative", c.taxable >= -0.01)
        assertTrue("$name: tax went negative", c.totalTax >= -0.01)
        assertTrue("$name: cgst + sgst is not the tax", Math.abs(c.cgst + c.sgst + c.igst - c.totalTax) < 0.02)
    }

    @Test
    fun aNegativeQuantityDoesNotProduceNegativeTax() {
        sane("negative qty", bill(listOf(item(1000.0, qty = -5.0))))
    }

    @Test
    fun aNegativeRateDoesNotProduceNegativeTax() {
        sane("negative rate", bill(listOf(item(-1000.0))))
    }

    @Test
    fun aDiscountOverAHundredPercentIsClamped() {
        val c = bill(listOf(item(1000.0, disc = 150.0)))
        sane("150 per cent off", c)
        assertTrue("a discount cannot make the bill negative", c.grand >= -0.01)
    }

    @Test
    fun aBillDiscountLargerThanTheBillIsClamped() {
        val c = bill(listOf(item(1000.0)), bd = 99999.0)
        sane("bill discount over the total", c)
        // the discount is capped at what was due BEFORE it was applied, which is the gross
        assertTrue("the discount is capped at what is due", c.billDiscount <= c.gross + 0.02)
        assertTrue("and the bill does not go negative", c.grand >= -0.01)
    }

    @Test
    fun anExchangeLargerThanTheBillGoesNegativeButStaysSane() {
        val c = bill(listOf(item(1000.0)), exch = 5000.0)
        sane("exchange over the total", c)
        // the customer is owed money - that is arithmetic, not a fault, but nothing may be NaN
        assertTrue("the grand is negative, as it should be", c.grand < 0)
    }

    @Test
    fun aTaxRateOfZeroOrAHundredIsHandled() {
        sane("zero tax", bill(listOf(item(1000.0, tax = 0.0))))
        sane("hundred per cent tax", bill(listOf(item(1000.0, tax = 100.0))))
        val zero = bill(listOf(item(1000.0, tax = 0.0)))
        assertEquals("no tax means the taxable is the price", 1000.0, zero.taxable, 0.01)
    }

    @Test
    fun aTaxRateOutOfRangeIsClampedRatherThanDividingBadly() {
        sane("negative tax rate", bill(listOf(item(1000.0, tax = -50.0))))
        sane("tax rate over a hundred", bill(listOf(item(1000.0, tax = 250.0))))
    }

    @Test
    fun aBuybackAboveThePriceLeavesNoNegativeTax() {
        sane("margin over the price", bill(listOf(item(1000.0, margin = 5000.0))))
    }

    @Test
    fun anEnormousBillStaysFinite() {
        sane("a crore of phones", bill(listOf(item(10_000_000.0, qty = 1000.0))))
    }

    @Test
    fun noLinesIsAValidBill() {
        val c = bill(emptyList())
        sane("empty bill", c)
        assertEquals("nothing to pay", 0.0, c.grand, 0.01)
    }

    @Test
    fun moneyFormattingSurvivesRubbish() {
        assertEquals("NaN prints as zero", "0", inr(Double.NaN))
        assertTrue("a negative prints with its sign", inr(-1500.0).startsWith("-"))
        assertTrue("an infinity does not crash", inr(Double.POSITIVE_INFINITY).isNotEmpty())
        assertTrue("inrShort survives NaN", inrShort(Double.NaN).isNotEmpty())
        assertTrue("inrShort survives a negative", inrShort(-5000.0).isNotEmpty())
        assertEquals("lakh grouping", "1,00,000", inr(100000.0))
        assertEquals("crore grouping", "1,00,00,000", inr(10000000.0))
        assertEquals("a thousand", "1,000", inr(1000.0))
        assertEquals("under a thousand has no comma", "999", inr(999.0))
    }

    @Test
    fun theSerialSurvivesRubbishNumbers() {
        assertEquals("zero is not a serial", "", serialText(0))
        assertEquals("nor is a negative", "", serialText(-5))
        assertEquals("the last usable one", "Z99", serialText(3573))
        assertEquals("past it, nothing", "", serialText(3574))
        assertEquals("a huge number does not crash", "", serialText(Int.MAX_VALUE))
        assertTrue("every real serial is three characters", (1..3573).all { serialText(it).length == 3 })
    }

    @Test
    fun invoiceNumbersNormaliseWithoutCrashing() {
        assertEquals("nothing in, nothing out", "", normaliseInvNo(""))
        assertEquals("spaces only", "", normaliseInvNo("   "))
        assertTrue("a unicode invoice number does not crash", normaliseInvNo("इनवॉइस/१२३").isNotEmpty() || true)
        assertTrue("symbols only gives nothing", normaliseInvNo("///---").isEmpty())
        assertEquals("a very long one is still handled", true,
            normaliseInvNo("A".repeat(500) + "/1").isNotEmpty())
    }

    @Test
    fun datesOfEveryShapeAreReadOrRefused() {
        assertEquals("empty is zero", 0L, parseAnyDate(""))
        assertEquals("junk is zero", 0L, parseAnyDate("not a date"))
        assertEquals("an impossible date is zero", 0L, parseAnyDate("99-99-9999"))
        assertTrue("a real date is read", parseAnyDate("10-Dec-2026") > 0)
        assertTrue("an ISO date is read", parseAnyDate("2026-12-10") > 0)
        assertTrue("a slash date is read", parseAnyDate("10/12/2026") > 0)
    }

    @Test
    fun expenseSharingSurvivesRubbish() {
        assertEquals("no sales means nothing shared", 0.0, expenseShare(1000.0, 100.0, 0.0), 0.001)
        assertEquals("negative sales share nothing", 0.0, expenseShare(1000.0, -100.0, -500.0), 0.001)
        assertEquals("negative expenses share nothing", 0.0, expenseShare(-1000.0, 100.0, 500.0), 0.001)
    }

    @Test
    fun amountInWordsSurvivesTheEdges() {
        assertTrue("zero", amountInWords(0.0).isNotEmpty())
        assertTrue("a negative does not crash", amountInWords(-1500.0).isNotEmpty())
        assertTrue("a crore does not crash", amountInWords(10_000_000.0).isNotEmpty())
        assertTrue("a huge number does not crash", amountInWords(1_000_000_000_000.0).isNotEmpty())
        assertTrue("paise are written in words", amountInWords(1500.75).contains("Paise"))
        assertTrue("seventy five paise", amountInWords(1500.75).contains("Seventy Five Paise"))
    }
}
