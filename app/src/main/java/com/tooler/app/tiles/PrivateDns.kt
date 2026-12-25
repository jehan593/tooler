package com.tooler.app.tiles

import android.content.Context
import android.provider.Settings

/**
 * The `Settings.Global` keys behind Settings > Network & internet > Private DNS. Writing needs
 * WRITE_SECURE_SETTINGS (same as ChargeOptimization), but unlike those keys these two can be read
 * back by any app — so nothing about Private DNS state is ever cached here.
 */
private const val PRIVATE_DNS_MODE = "private_dns_mode"
private const val PRIVATE_DNS_SPECIFIER = "private_dns_specifier"

private const val VALUE_AUTO = "opportunistic"
private const val VALUE_HOSTNAME = "hostname"

enum class PrivateDnsMode { OFF, AUTO, HOSTNAME }

/** Live read, every time — nothing about Private DNS state is ever cached in this app. */
fun currentPrivateDnsMode(context: Context): PrivateDnsMode {
    return when (Settings.Global.getString(context.contentResolver, PRIVATE_DNS_MODE)) {
        VALUE_AUTO -> PrivateDnsMode.AUTO
        VALUE_HOSTNAME -> PrivateDnsMode.HOSTNAME
        else -> PrivateDnsMode.OFF // covers "off", null (never touched), and any unrecognized value
    }
}

/** The hostname currently saved in Settings, regardless of which mode is active right now. */
fun currentPrivateDnsHostname(context: Context): String? =
    Settings.Global.getString(context.contentResolver, PRIVATE_DNS_SPECIFIER)?.trim()?.takeIf { it.isNotEmpty() }

/** The next mode for one tap; `null` means no hostname is saved yet. */
fun nextPrivateDnsMode(current: PrivateDnsMode, hostname: String?): PrivateDnsMode? = when (current) {
    PrivateDnsMode.AUTO ->
        if (hostname == null) null else PrivateDnsMode.HOSTNAME
    else -> PrivateDnsMode.AUTO
}

fun setPrivateDnsMode(context: Context, next: PrivateDnsMode): Boolean {
    if (next == PrivateDnsMode.HOSTNAME && currentPrivateDnsHostname(context) == null) return false
    val value = when (next) {
        PrivateDnsMode.AUTO -> VALUE_AUTO
        PrivateDnsMode.HOSTNAME -> VALUE_HOSTNAME
        PrivateDnsMode.OFF -> return false
    }
    return try {
        Settings.Global.putString(context.contentResolver, PRIVATE_DNS_MODE, value)
    } catch (e: SecurityException) {
        false
    }
}

/** Saves a new hostname and switches to hostname mode. Used by MainActivity's Private DNS card. */
fun setPrivateDnsHostname(context: Context, hostname: String): Boolean {
    val trimmed = hostname.trim()
    if (trimmed.isEmpty()) return false
    return try {
        Settings.Global.putString(context.contentResolver, PRIVATE_DNS_SPECIFIER, trimmed)
        Settings.Global.putString(context.contentResolver, PRIVATE_DNS_MODE, VALUE_HOSTNAME)
        true
    } catch (e: SecurityException) {
        false
    }
}
