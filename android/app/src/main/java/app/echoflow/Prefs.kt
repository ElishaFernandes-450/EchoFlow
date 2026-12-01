package app.echoflow

import android.content.Context

object Prefs {
    const val LANG = "lang"
    const val CLEANUP = "cleanup"   // "local" (free, on phone) or "gemini" (free key, smarter)
    const val KEY = "geminiKey"
    const val MODEL = "geminiModel"
    const val TONE = "tone"         // natural, formal, casual
    const val WORDS = "words"       // custom spellings, one per line or comma separated

    const val DEFAULT_MODEL = "gemini-flash-lite-latest"

    private fun sp(c: Context) =
        c.applicationContext.getSharedPreferences("echoflow", Context.MODE_PRIVATE)

    fun str(c: Context, k: String, d: String): String = sp(c).getString(k, d) ?: d

    fun put(c: Context, k: String, v: String) {
        sp(c).edit().putString(k, v).apply()
    }
}
