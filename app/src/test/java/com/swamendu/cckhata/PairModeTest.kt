package com.swamendu.cckhata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * A phone must know whether to remember a fingerprint or to check a certificate - and must never
 * guess.
 */
class PairModeTest {

    private val pin = "0kc5B0vQl4bUOxoAggFzNSyHHYIOD4qk1EYIuI6bQiM"

    @Test fun aLanHubIsPinned() {
        val l = PairLink.parse("cckhata://pair?v=1&h=192.168.1.42&p=8787&id=S01&pin=$pin&c=847291&m=pin")
        assertEquals("pin", l.mode)
    }

    @Test fun aNamedHubIsCheckedTheOrdinaryWay() {
        val l = PairLink.parse("cckhata://pair?v=1&h=shop.example.in&p=443&id=S01&pin=&c=847291&m=ca")
        assertEquals("ca", l.mode)
    }

    @Test fun aCodeWithNoModeIsTreatedAsPinned() {
        // every square drawn before this stage had no mode, and must still work
        val l = PairLink.parse("cckhata://pair?v=1&h=192.168.1.42&p=8787&id=S01&pin=$pin&c=847291")
        assertEquals("pin", l.mode)
    }

    @Test fun anInventedModeIsRefused() {
        try {
            PairLink.parse("cckhata://pair?v=1&h=h&p=1&id=S01&pin=$pin&c=847291&m=whatever")
            fail("an invented trust mode was accepted")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("does not know"))
        }
    }
}
