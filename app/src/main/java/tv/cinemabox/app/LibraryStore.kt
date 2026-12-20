package tv.cinemabox.app

import android.content.Context
import org.json.JSONArray

class LibraryStore(context: Context) {
    private val preferences = context.getSharedPreferences("cinemabox_library_v2", Context.MODE_PRIVATE)

    fun cachedCatalog(key: String): List<Film> {
        val raw = preferences.getString(key, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val value = array.optJSONObject(index) ?: continue
                    runCatching { Film.fromJson(value) }.getOrNull()?.let(::add)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCatalog(key: String, films: List<Film>) {
        val array = JSONArray()
        films.take(30).forEach { array.put(it.toJson()) }
        preferences.edit().putString(key, array.toString()).apply()
    }

    fun items(section: String): List<Film> {
        val array = try {
            JSONArray(preferences.getString(section, "[]"))
        } catch (_: Exception) {
            JSONArray()
        }
        return buildList {
            for (index in 0 until array.length()) {
                val objectValue = array.optJSONObject(index) ?: continue
                runCatching { Film.fromJson(objectValue) }.getOrNull()?.let(::add)
            }
        }
    }

    fun contains(section: String, filmId: String): Boolean =
        items(section).any { it.id == filmId }

    fun toggle(section: String, film: Film): Boolean {
        val current = items(section).toMutableList()
        val wasSaved = current.removeAll { it.id == film.id }
        if (!wasSaved) current.add(0, film)
        write(section, current.take(MAX_ITEMS))
        return !wasSaved
    }

    fun addToHistory(film: Film) {
        val current = items(HISTORY).filterNot { it.id == film.id }
        write(HISTORY, (listOf(film) + current).take(MAX_ITEMS))
    }

    fun progress(filmId: String): Long =
        preferences.getLong(POSITION_PREFIX + filmId, 0L)

    fun saveProgress(filmId: String, positionMs: Long) {
        if (positionMs < MIN_SAVED_POSITION) {
            preferences.edit().remove(POSITION_PREFIX + filmId).apply()
        } else {
            preferences.edit().putLong(POSITION_PREFIX + filmId, positionMs).apply()
        }
    }

    fun clearHistory() {
        val editor = preferences.edit().remove(HISTORY)
        preferences.all.keys
            .filter { it.startsWith(POSITION_PREFIX) }
            .forEach(editor::remove)
        editor.apply()
    }

    fun continueWatching(): List<Film> =
        items(HISTORY).filter { progress(it.id) >= MIN_SAVED_POSITION }

    private fun write(section: String, films: List<Film>) {
        val array = JSONArray()
        films.forEach { array.put(it.toJson()) }
        preferences.edit().putString(section, array.toString()).apply()
    }

    companion object {
        const val FAVORITES = "favorites"
        const val LATER = "watch_later"
        const val HISTORY = "history"
        const val CATALOG_POPULAR = "catalog_popular"
        const val CATALOG_NEWEST = "catalog_newest"
        private const val POSITION_PREFIX = "position_"
        private const val MAX_ITEMS = 250
        private const val MIN_SAVED_POSITION = 5_000L
    }
}
