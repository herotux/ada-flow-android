package app.adaflow

import android.content.Context

object FlowPrefs {
    private const val FILE = "ada_flow_settings"
    private const val LANGUAGE = "language"
    fun language(context: Context): String = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(LANGUAGE, "auto") ?: "auto"
    fun setLanguage(context: Context, value: String) { context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(LANGUAGE, value).apply() }
}
