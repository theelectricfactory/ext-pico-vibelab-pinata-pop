package com.pico.theelectricfactory.vibelab.data

import android.content.Context

/** Saved progress: the best stars per party and whether the "all parties" finale was shown. */
interface ProgressRepository {
    /** Best stars (0..3) for each party, index 0 = Party 1. 0 means never completed. */
    fun bestStars(): List<Int>

    /** Keeps the better of the stored and the new value. */
    fun recordStars(partyNumber: Int, stars: Int)

    fun finaleShown(): Boolean

    fun markFinaleShown()
}

/** On-device storage. Small and synchronous on purpose: it is read once per menu open. */
class SharedPrefsProgressRepository(context: Context, private val partyCount: Int) : ProgressRepository {
    private val prefs = context.getSharedPreferences("pinata_progress", Context.MODE_PRIVATE)

    override fun bestStars(): List<Int> = (1..partyCount).map { prefs.getInt(key(it), 0) }

    override fun recordStars(partyNumber: Int, stars: Int) {
        if (stars > prefs.getInt(key(partyNumber), 0)) prefs.edit().putInt(key(partyNumber), stars).apply()
    }

    override fun finaleShown(): Boolean = prefs.getBoolean(FINALE_KEY, false)

    override fun markFinaleShown() {
        prefs.edit().putBoolean(FINALE_KEY, true).apply()
    }

    private fun key(partyNumber: Int) = "stars_$partyNumber"

    private companion object {
        const val FINALE_KEY = "finale_shown"
    }
}
