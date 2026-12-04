package au.com.usedbydate

import android.content.Context
import java.time.LocalDate

class LastDateStore(context: Context) {
    private val preferences = context.getSharedPreferences("last recognised date", Context.MODE_PRIVATE)
    fun read(): DateCandidate? = runCatching {
        val date = preferences.getString("date", null) ?: return null
        DateCandidate(LocalDate.parse(date), DateKind.valueOf(preferences.getString("kind", "OTHER")!!),
            preferences.getString("source", "")!!, preferences.getBoolean("corrected", false))
    }.getOrNull()
    fun save(value: DateCandidate) {
        preferences.edit().putString("date", value.date.toString()).putString("kind", value.kind.name)
            .putString("source", value.source.take(2000)).putBoolean("corrected", value.corrected).apply()
    }
}
