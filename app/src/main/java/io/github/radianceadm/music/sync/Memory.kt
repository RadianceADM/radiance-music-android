package io.github.radianceadm.music.sync

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest

/** What syncing remembers between runs (no names, no token: Account has those, encrypted). */
class Memory(context: Context) {
    private val p: SharedPreferences = context.getSharedPreferences("library-sync", Context.MODE_PRIVATE)

    /** The account whose lists are here (a digest of its email); null: never synced on this phone. */
    var account: String?
        get() = p.getString("account", null)
        set(v) = p.edit().putString("account", v).apply()

    /** Syncing is on: you asked for it here (a sign-in for the ratings alone doesn't send your lists). */
    var on: Boolean
        get() = p.getBoolean("on", false)
        set(v) = p.edit().putBoolean("on", v).apply()

    /** The account's change number this phone has everything up to. */
    var rev: Long
        get() = p.getLong("rev", 0)
        set(v) = p.edit().putLong("rev", v).apply()

    /** The account's clock less this phone's (ms), as last heard; null: not heard yet. */
    @get:Synchronized @set:Synchronized
    var offset: Long?
        get() = if (p.contains("offset")) p.getLong("offset", 0) else null
        set(v) = p.edit().apply { if (v == null) remove("offset") else putLong("offset", v) }.apply()

    /** When the lists last matched the account's (this phone's clock; 0: not yet). */
    var syncedAt: Long
        get() = p.getLong("synced", 0)
        set(v) = p.edit().putLong("synced", v).apply()

    /** Now, by the account's clock. */
    fun now(): Long = System.currentTimeMillis() + (offset ?: 0)

    companion object {
        fun digest(email: String): String =
            MessageDigest.getInstance("SHA-256").digest(email.trim().lowercase().toByteArray()).take(16).joinToString("") { "%02x".format(it) }
    }
}
