package com.lockedin.app.handlers

import android.content.Context
import com.lockedin.app.db.Db
import com.lockedin.app.models.DailyQuote
import com.lockedin.app.models.DailyQuotes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Frases guardadas (favoritas) de cada cuenta. Se guardan en el teléfono, en el orden en
 * que se guardaron (la más reciente primero).
 */
object QuoteFavorites {
    private const val PREFS = "frases_guardadas"

    private val _ids = MutableStateFlow<List<String>>(emptyList())
    val ids: StateFlow<List<String>> = _ids.asStateFlow()
    private var loadedFor: String? = null

    private fun prefs() = Db.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Carga las favoritas de la cuenta (una vez por sesión). */
    fun load(uid: String) {
        if (loadedFor == uid) return
        loadedFor = uid
        _ids.value = prefs().getString(uid, null)?.split('|')?.filter { it.isNotEmpty() }.orEmpty()
    }

    fun isSaved(id: String): Boolean = id in _ids.value

    /** Guarda o quita la frase. Devuelve true si quedó guardada. */
    fun toggle(uid: String, id: String): Boolean {
        load(uid)
        val saved = id !in _ids.value
        _ids.value = if (saved) listOf(id) + _ids.value else _ids.value - id
        prefs().edit().putString(uid, _ids.value.joinToString("|")).apply()
        return saved
    }

    fun quotes(): List<DailyQuote> = _ids.value.mapNotNull(DailyQuotes::byId)
}
