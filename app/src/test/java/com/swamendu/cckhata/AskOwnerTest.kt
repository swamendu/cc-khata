package com.swamendu.cckhata

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Asking the owner for a price under the MOP: two calls to the PC, in one order.
 *
 * The PC is stood in for here, so what is checked is exactly what the phone sends and the order it
 * sends it in - which is the part a shop cannot see and cannot debug from the screen.
 */
@RunWith(RobolectricTestRunner::class)
class AskOwnerTest {

    private class FakePc(private val quoteId: Long = 42L) {
        val calls = mutableListOf<Pair<String, String>>()
        fun post(path: String, body: String): JSONObject {
            calls.add(path to body)
            return when (path) {
                "/quotes" -> JSONObject().put("ok", true).put("id", quoteId)
                "/discounts/request" -> JSONObject().put("ok", true).put("id", 7L)
                else -> JSONObject().put("error", "no such route")
            }
        }
    }

    @Test fun theQuoteIsCreatedFirstAndTheRequestNamesItsId() {
        val pc = FakePc()
        val said = askOwnerForMop("GALAXY A57", "111111111111111", "Walk-in", "9776124931",
            21999.0, 17310.0) { path, body -> pc.post(path, body) }
        assertEquals("/quotes", pc.calls[0].first)
        assertEquals("/discounts/request", pc.calls[1].first)
        val quote = JSONObject(pc.calls[0].second)
        assertEquals("GALAXY A57", quote.optString("model"))
        assertEquals("111111111111111", quote.optString("serial"))
        assertEquals(17310.0, quote.optDouble("price"), 0.001)
        val req = JSONObject(pc.calls[1].second)
        assertEquals(42L, req.optLong("quoteId"))
        assertEquals(21999.0, req.optDouble("list"), 0.001)
        assertEquals(17310.0, req.optDouble("asked"), 0.001)
        assertTrue("the reply does not say it was asked: $said", said.startsWith("Asked"))
    }

    @Test fun aPcThatRefusesTheQuoteStopsBeforeTheRequest() {
        val pc = FakePc(quoteId = 0L)
        val said = askOwnerForMop("GALAXY A57", "111111111111111", "Walk-in", "",
            21999.0, 17310.0) { path, body -> pc.post(path, body) }
        assertEquals(1, pc.calls.size)
        assertEquals("/quotes", pc.calls[0].first)
        assertEquals("The PC did not take the quote.", said)
    }

    @Test fun aBlankBuyerIsSentAsWalkIn() {
        val pc = FakePc()
        askOwnerForMop("GALAXY A57", "111111111111111", "   ", "",
            21999.0, 17310.0) { path, body -> pc.post(path, body) }
        val quote = JSONObject(pc.calls[0].second)
        // the PC refuses a quote with no customer name; a stranger at the counter is Walk-in
        assertEquals("Walk-in", quote.optString("buyer"))
    }

    @Test fun aNamedBuyerIsSentAsGiven() {
        val pc = FakePc()
        askOwnerForMop("GALAXY A57", "111111111111111", "Sandhyarani Samal", "9776124931",
            21999.0, 17310.0) { path, body -> pc.post(path, body) }
        val quote = JSONObject(pc.calls[0].second)
        assertEquals("Sandhyarani Samal", quote.optString("buyer"))
        assertEquals("9776124931", quote.optString("phone"))
    }
}
