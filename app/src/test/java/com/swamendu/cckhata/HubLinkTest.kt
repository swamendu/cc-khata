package com.swamendu.cckhata

import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The phone believes one machine and no other.
 */
class HubLinkTest {

    private val pin = "0kc5B0vQl4bUOxoAggFzNSyHHYIOD4qk1EYIuI6bQiM"

    @Test fun theSquareOnThePcIsRead() {
        val link = PairLink.parse("cckhata://pair?v=1&h=192.168.1.42&p=8787&id=S01&pin=$pin&c=847291")
        assertEquals("192.168.1.42", link.host)
        assertEquals(8787, link.port)
        assertEquals("S01", link.hubId)
        assertEquals(pin, link.pin)
        assertEquals("847291", link.code)
        assertEquals("https://192.168.1.42:8787", link.baseUrl)
    }

    @Test fun aForeignSquareIsRefused() {
        try { PairLink.parse("https://example.com/pair?code=1"); fail("a foreign link was accepted") }
        catch (e: IllegalArgumentException) { assertTrue(e.message!!.contains("not a cc khata")) }
    }

    @Test fun aSquareMissingItsFingerprintIsRefused() {
        try { PairLink.parse("cckhata://pair?v=1&h=1.2.3.4&p=8787&c=847291"); fail("no fingerprint accepted") }
        catch (e: IllegalArgumentException) { assertTrue(e.message!!.contains("fingerprint")) }
    }

    @Test fun aShortCodeIsRefused() {
        try { PairLink.parse("cckhata://pair?v=1&h=1.2.3.4&p=8787&pin=$pin&c=8472"); fail("four digits accepted") }
        catch (e: IllegalArgumentException) { }
    }

    @Test fun anEmptyChainIsRefused() {
        try { PinnedHubTrust(pin).checkServerTrusted(null as Array<X509Certificate>?, "TLS"); fail("no certificate accepted") }
        catch (e: CertificateException) { }
    }

    @Test fun thePhoneNeverAcceptsAClientCertificate() {
        try { PinnedHubTrust(pin).checkClientTrusted(null as Array<X509Certificate>?, "TLS"); fail("client cert accepted") }
        catch (e: CertificateException) { }
    }

    @Test fun noAuthorityIsEverOffered() {
        assertEquals(0, PinnedHubTrust(pin).acceptedIssuers.size)
    }
}
