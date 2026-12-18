package com.swamendu.cckhata

import android.content.Context

/**
 * What the phone remembers about the shop's PC, and where it keeps it.
 *
 * The token is the phone's authority to read the shop's figures, so it lives in the app's own
 * private storage - not in a file a backup tool can lift, and not in the same preferences the
 * bill data uses.
 */
object HubStore {

    private const val FILE = "cckhata_hub"
    private const val K_HOST = "host"
    private const val K_PORT = "port"
    private const val K_HUB = "hubId"
    private const val K_PIN = "pin"
    private const val K_TOKEN = "token"
    private const val K_ROLE = "role"
    private const val K_SHELL = "shell"
    private const val K_SHOP = "shop"

    private fun p(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isPaired(ctx: Context): Boolean = p(ctx).getString(K_TOKEN, "").orEmpty().isNotBlank()

    fun save(ctx: Context, link: PairLink, token: String, me: WhoAmI) {
        p(ctx).edit()
            .putString(K_HOST, link.host)
            .putInt(K_PORT, link.port)
            .putString(K_HUB, link.hubId)
            .putString(K_PIN, link.pin)
            .putString(K_TOKEN, token)
            .putString(K_ROLE, me.role)
            .putString(K_SHELL, me.shell)
            .putString(K_SHOP, me.shop)
            .apply()
    }

    /** The link without the one-time code: the code dies the moment it is used. */
    fun link(ctx: Context): PairLink? {
        val s = p(ctx)
        val host = s.getString(K_HOST, "").orEmpty()
        val pin = s.getString(K_PIN, "").orEmpty()
        if (host.isBlank() || pin.length != 43) return null
        return PairLink(host, s.getInt(K_PORT, 8787), s.getString(K_HUB, "").orEmpty(), pin, "")
    }

    fun token(ctx: Context): String = p(ctx).getString(K_TOKEN, "").orEmpty()

    fun shell(ctx: Context): String = p(ctx).getString(K_SHELL, "").orEmpty()
    fun shop(ctx: Context): String = p(ctx).getString(K_SHOP, "").orEmpty()
    fun role(ctx: Context): String = p(ctx).getString(K_ROLE, "").orEmpty()

    /** Unpairing must leave nothing behind that could be used to read the shop again. */
    fun clear(ctx: Context) {
        p(ctx).edit().clear().apply()
    }

    /** The client for the shop this phone is paired to, or null when it is not. */
    fun client(ctx: Context): HubClient? {
        val l = link(ctx) ?: return null
        val t = token(ctx)
        if (t.isBlank()) return null
        return HubClient(l, t)
    }
}
