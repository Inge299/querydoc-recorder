package com.querydoc.lecturerecorder.data.local

import android.content.Context

/** Stores the reading position as a fraction of the conspect scroll range. */
object ReadingPositionStore {
    private const val PREFS = "reading_positions"

    fun get(context: Context, sessionId: String, owner: String): Float? {
        if (sessionId.isBlank() || owner.isBlank()) return null
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString("owner_$sessionId", "") != owner) return null
        if (!prefs.contains("position_$sessionId")) return null
        return prefs.getFloat("position_$sessionId", 0f).takeIf { it in 0f..1f }
    }

    fun save(context: Context, sessionId: String, owner: String, fraction: Float) {
        if (sessionId.isBlank() || owner.isBlank()) return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("owner_$sessionId", owner)
            .putFloat("position_$sessionId", fraction.coerceIn(0f, 1f))
            .apply()
    }

    fun clear(context: Context, sessionId: String) {
        if (sessionId.isBlank()) return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove("owner_$sessionId")
            .remove("position_$sessionId")
            .apply()
    }
}
