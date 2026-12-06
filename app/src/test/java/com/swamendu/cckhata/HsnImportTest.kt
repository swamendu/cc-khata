package com.swamendu.cckhata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The HSN import has been built since PP-3.1 and had never been run against a file of the shape
// a CA actually sends. This runs the real parser on a real schedule and pins down what it does
// with each shape that used to break it.
class HsnImportTest {

    private fun sample(): String =
        javaClass.classLoader!!.getResourceAsStream("gst-rates-sample.csv")!!
            .bufferedReader().readText()

    private fun parse(text: String) = parseHsnTable(parseCsv(text))

    private fun rateOf(p: HsnParse, code: String): Double? = p.rows.firstOrNull { it.hsn == code }?.rate

    @Test
    fun readsThePublishedSchedule() {
        val p = parse(sample())
        assertNull("a real schedule must parse", p.error)
        assertTrue("it should find rows", p.rows.size >= 20)
    }

    @Test
    fun aRowCoveringSeveralCodesGivesEveryCodeTheRate() {
        val p = parse(sample())
        // "0202, 0203, ... 0210" is one row covering nine codes
        assertEquals(5.0, rateOf(p, "0202")!!, 0.001)
        assertEquals(5.0, rateOf(p, "0203")!!, 0.001)
        assertEquals(5.0, rateOf(p, "0210")!!, 0.001)
    }

    @Test
    fun aCodePrintedWithSpacesIsOneCode() {
        val p = parse(sample())
        // "0101 21 00, 0101 29" is two codes, not five fragments
        assertEquals(5.0, rateOf(p, "01012100")!!, 0.001)
        assertEquals(5.0, rateOf(p, "010129")!!, 0.001)
        assertEquals(5.0, rateOf(p, "36050010")!!, 0.001)
    }

    @Test
    fun anExceptQualifierDoesNotImportTheExceptedCode() {
        val p = parse(sample())
        // "0507 (Except 050790)" means 0507 carries the rate and 050790 does not
        assertEquals(5.0, rateOf(p, "0507")!!, 0.001)
        assertNull("the excepted code must not be imported", rateOf(p, "050790"))
    }

    @Test
    fun aChapterNumberAndAPhraseBothImport() {
        val p = parse(sample())
        assertEquals(5.0, rateOf(p, "07")!!, 0.001)
        // "30 or any Chapter" - the chapter number is what matters
        assertEquals(5.0, rateOf(p, "30")!!, 0.001)
    }

    @Test
    fun theTotalRateIsNotTheCgstRate() {
        // a schedule that puts the components first must still give the total
        val csv = "hsn,description,cgst_percent,sgst_percent,gst_rate_percent\n" +
                  "8517,Mobile phones,9,9,18\n"
        val p = parse(csv)
        assertNull(p.error)
        assertEquals("the total, not half of it", 18.0, rateOf(p, "8517")!!, 0.001)
    }

    @Test
    fun aFileOfHalvesIsRefusedWithAReason() {
        // nothing here is the total rate, so importing either half would mis-tax every bill
        val csv = "hsn,description,cgst_percent,sgst_percent\n8517,Mobile phones,9,9\n"
        val p = parse(csv)
        assertNotNull("this must be refused", p.error)
        assertTrue("and say why", p.error!!.contains("CGST"))
        assertEquals(0, p.rows.size)
    }

    @Test
    fun aLaterRowCorrectsAnEarlierOne() {
        val csv = "hsn,description,rate\n8517,Mobile phones,28\n8517,Mobile phones,18\n"
        val p = parse(csv)
        assertEquals(18.0, rateOf(p, "8517")!!, 0.001)
    }

    @Test
    fun rubbishRowsAreSkippedAndCounted() {
        val csv = "hsn,description,rate\n" +
                  "8517,Mobile phones,18\n" +
                  "abc,not a code,18\n" +
                  "8471,Laptops,not a rate\n" +
                  "8528,Televisions,140\n"
        val p = parse(csv)
        assertNull(p.error)
        assertEquals(1, p.rows.size)
        assertEquals(18.0, rateOf(p, "8517")!!, 0.001)
        assertEquals("three bad rows, all counted", 3, p.skipped)
    }

    @Test
    fun aFileWithNoHeadersSaysSo() {
        val p = parse("hello,world\n1,2\n")
        assertNotNull(p.error)
        assertTrue(p.error!!.contains("HSN"))
    }
}
