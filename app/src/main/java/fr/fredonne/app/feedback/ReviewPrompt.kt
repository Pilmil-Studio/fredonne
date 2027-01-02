package fr.fredonne.app.feedback

import android.content.Context
import java.time.LocalDate

/**
 * Règle pure hors ligne de déclenchement de l'invite d'avis Play Store.
 * Jamais avant [MIN_DAYS] jours distincts d'utilisation ni sans une mélodie enregistrée ou exportée.
 * Aucun SDK réseau (Play Core) : cette règle reste inactive tant qu'un renvoi hors ligne n'est pas branché.
 */
object ReviewPrompt {
    const val MIN_DAYS = 5

    fun nextCount(count: Int, last: Long, today: Long): Int =
        if (today > last && count < MIN_DAYS) count + 1 else count

    fun eligible(days: Int, milestoneReached: Boolean, done: Boolean, play: Boolean): Boolean =
        play && milestoneReached && days >= MIN_DAYS && !done

    fun prefs(context: Context) = context.getSharedPreferences("review", Context.MODE_PRIVATE)

    @Suppress("DEPRECATION")
    private fun fromPlay(context: Context): Boolean =
        context.packageManager.getInstallerPackageName(context.packageName) == "com.android.vending"

    fun visit(context: Context) {
        if (!fromPlay(context)) return
        val data = prefs(context)
        val today = LocalDate.now().toEpochDay()
        val count = data.getInt("days", 0)
        val next = nextCount(count, data.getLong("last", Long.MIN_VALUE), today)
        if (next != count) data.edit().putInt("days", next).putLong("last", today).apply()
    }

    fun milestoneReached(context: Context) {
        if (fromPlay(context)) prefs(context).edit().putBoolean("milestone", true).apply()
    }

    fun pending(context: Context): Boolean {
        val data = prefs(context)
        return eligible(
            days = data.getInt("days", 0),
            milestoneReached = data.getBoolean("milestone", false),
            done = data.getBoolean("done", false),
            play = fromPlay(context),
        )
    }

    fun finish(context: Context) {
        prefs(context).edit().putBoolean("done", true).remove("milestone").apply()
    }
}
