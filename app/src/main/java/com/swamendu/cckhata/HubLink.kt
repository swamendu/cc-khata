package com.swamendu.cckhata

import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManager
import javax.net.ssl.X509ExtendedTrustManager
import java.net.Socket

/**
 * How this phone talks to the shop's PC, and why it believes it is the right PC.
 *
 * The shop's hub has no domain name and no public certificate. Instead it shows a square on its own
 * screen carrying the address, the port and the SHA-256 of its public key; this phone scans it once
 * and remembers the fingerprint. Every later call compares the certificate it is offered against
 * that fingerprint, so a machine pretending to be the shop's PC is refused before a byte of the
 * shop's figures is read.
 */
data class PairLink(
    val host: String,
    val port: Int,
    val hubId: String,
    /** 43 characters: Base64URL, no padding, SHA-256 of the hub's public key. */
    val pin: String,
    val code: String,
    /**
     * PIN - remember the fingerprint, because the hub signs its own certificate.
     * CA  - the hub holds a certificate from a real authority; check it the ordinary way.
     * Pinning a CA certificate would break the day it is renewed.
     */
    val mode: String = "pin"
) {
    val baseUrl: String get() = "https://" + host + ":" + port

    companion object {
        private const val SCHEME = "cckhata://pair"

        /**
         * Reads what the PC drew. A code that is not ours, or one missing a part, is refused rather
         * than half-used - a phone that guesses the address talks to the wrong machine.
         */
        fun parse(uri: String): PairLink {
            require(uri.startsWith(SCHEME)) { "That is not a cc khata pairing code." }
            val q = uri.substringAfter('?', "")
            val parts = HashMap<String, String>()
            for (p in q.split('&')) {
                if (p.isBlank()) continue
                val k = p.substringBefore('=')
                val v = p.substringAfter('=', "")
                parts[k] = java.net.URLDecoder.decode(v, "UTF-8")
            }
            val host = parts["h"] ?: throw IllegalArgumentException("The code has no address.")
            val port = parts["p"]?.toIntOrNull() ?: throw IllegalArgumentException("The code has no port.")
            val pin = parts["pin"] ?: throw IllegalArgumentException("The code has no fingerprint.")
            val code = parts["c"] ?: throw IllegalArgumentException("The code has no pairing digits.")
            val mode = parts["m"] ?: "pin"
            require(mode == "pin" || mode == "ca") { "This code asks for a kind of trust this phone does not know." }
            if (mode == "pin") require(pin.length == 43) { "The fingerprint in this code is not the right length." }
            require(code.length == 6 && code.all { it.isDigit() }) { "The pairing digits are wrong." }
            return PairLink(host, port, parts["id"] ?: "", pin, code, mode)
        }
    }
}

/**
 * The fingerprint check.
 *
 * It accepts exactly one certificate: the one whose public key hashes to the pin this phone
 * recorded when it paired. It never falls back to the system's list of trusted authorities, because
 * on a shop's own network there is no authority to appeal to.
 */
class PinnedHubTrust(private val pin: String) : X509ExtendedTrustManager() {

    private fun verify(chain: Array<X509Certificate>?) {
        val leaf = chain?.firstOrNull() ?: throw CertificateException("The shop PC sent no certificate.")
        leaf.checkValidity()
        val spki = MessageDigest.getInstance("SHA-256").digest(leaf.publicKey.encoded)
        val got = Base64.getUrlEncoder().withoutPadding().encodeToString(spki)
        // compared in constant time: how much of the fingerprint matched is not information to give
        if (!MessageDigest.isEqual(got.toByteArray(), pin.toByteArray())) {
            throw CertificateException("HubIdentityChanged")
        }
    }

    override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?, socket: Socket?) = verify(chain)
    override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?, engine: SSLEngine?) = verify(chain)
    override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) = verify(chain)

    override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?, socket: Socket?) =
        throw CertificateException("This phone does not accept client certificates.")
    override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?, engine: SSLEngine?) =
        throw CertificateException("This phone does not accept client certificates.")
    override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) =
        throw CertificateException("This phone does not accept client certificates.")

    override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
}

/** What the shop's PC said about this phone when it paired. */
data class WhoAmI(
    val name: String,
    val role: String,
    val roleLabel: String,
    val outlet: String,
    val shop: String,
    val shell: String,
    val canWriteQuote: Boolean,
    val canDecideDiscount: Boolean
)

/**
 * The calls this phone makes. Plain HttpsURLConnection rather than a client library: the whole
 * point of pinning is that no library may quietly decide the certificate is fine.
 */
class HubClient(private val link: PairLink, private val token: String = "") {

    private fun context(): SSLContext {
        val ctx = SSLContext.getInstance("TLS")
        if (link.mode == "ca") {
            // the hub is named and holds a real certificate: the system's own check is the right one
            ctx.init(null, null, java.security.SecureRandom())
        } else {
            ctx.init(null, arrayOf<TrustManager>(PinnedHubTrust(link.pin)), java.security.SecureRandom())
        }
        return ctx
    }

    private fun open(path: String): HttpsURLConnection {
        val c = URL(link.baseUrl + path).openConnection() as HttpsURLConnection
        c.sslSocketFactory = context().socketFactory
        // with a pin the fingerprint is the identity, so the hostname adds nothing; with a real
        // certificate the name is part of what the authority vouched for and must be checked
        if (link.mode != "ca") c.hostnameVerifier = javax.net.ssl.HostnameVerifier { _, _ -> true }
        c.connectTimeout = 4000
        c.readTimeout = 6000
        if (token.isNotBlank()) c.setRequestProperty("Authorization", "Bearer " + token)
        return c
    }

    private fun body(c: HttpURLConnection): String =
        (if (c.responseCode in 200..299) c.inputStream else c.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: ""

    /** Trades the six digits for a token, and learns who this phone is. */
    fun pair(): Pair<WhoAmI, String> {
        val c = open("/pair")
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        val payload = "{\"code\":\"" + link.code + "\",\"device\":\"Android\"}"
        c.outputStream.use { it.write(payload.toByteArray()) }
        val text = body(c)
        if (c.responseCode !in 200..299) throw IllegalStateException(text)
        val j = org.json.JSONObject(text)
        val me = WhoAmI(
            name = j.optString("name"), role = j.optString("role"), roleLabel = j.optString("roleLabel"),
            outlet = j.optString("outlet"), shop = j.optString("shop"), shell = j.optString("shell"),
            canWriteQuote = j.optBoolean("canWriteQuote"), canDecideDiscount = j.optBoolean("canDecideDiscount")
        )
        return me to j.optString("token")
    }

    /** Asked again after a restart, so the phone never acts on a stale memory. */
    fun me(): WhoAmI {
        val c = open("/me")
        val text = body(c)
        if (c.responseCode !in 200..299) throw IllegalStateException(text)
        val j = org.json.JSONObject(text)
        return WhoAmI(
            name = j.optString("name"), role = j.optString("role"), roleLabel = j.optString("roleLabel"),
            outlet = j.optString("outlet"), shop = j.optString("shop"), shell = j.optString("shell"),
            canWriteQuote = j.optBoolean("canWriteQuote"), canDecideDiscount = j.optBoolean("canDecideDiscount")
        )
    }

    /** A plain GET that may return an array or an object, so a screen does not parse by hand. */
    fun getJson(path: String): Any {
        val c = open(path)
        val text = body(c)
        if (c.responseCode !in 200..299) {
            val why = try { org.json.JSONObject(text).optString("error", text) } catch (e: Exception) { text }
            throw IllegalStateException(why)
        }
        val t = text.trim()
        return if (t.startsWith("[")) org.json.JSONArray(t) else org.json.JSONObject(t)
    }

    /** A plain POST, so a screen does not invent its own HTTP. */
    fun post(path: String, json: String): org.json.JSONObject {
        val c = open(path)
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(json.toByteArray()) }
        val text = body(c)
        if (c.responseCode !in 200..299) {
            val why = try { org.json.JSONObject(text).optString("error", text) } catch (e: Exception) { text }
            throw IllegalStateException(why)
        }
        return org.json.JSONObject(text)
    }

    /** The owner's first screen: what the shop has taken. */
    fun summary(): org.json.JSONObject {
        val c = open("/summary")
        val text = body(c)
        if (c.responseCode !in 200..299) throw IllegalStateException(text)
        return org.json.JSONObject(text)
    }
}
