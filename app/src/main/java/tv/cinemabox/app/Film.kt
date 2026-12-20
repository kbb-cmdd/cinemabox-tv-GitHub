package tv.cinemabox.app

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class Film(
    val id: String,
    val title: String,
    val year: String,
    val description: String,
    val creator: String,
    val licenseUrl: String,
    val posterUrl: String,
    val downloads: Long,
    val subjects: List<String> = emptyList()
) {
    val hasOpenLicense: Boolean
        get() = isCreativeCommons(licenseUrl)

    val licenseLabel: String
        get() = when {
            licenseUrl.contains("publicdomain", true) -> "Public Domain"
            licenseUrl.contains("by-nc-nd", true) -> "CC BY-NC-ND"
            licenseUrl.contains("by-nc-sa", true) -> "CC BY-NC-SA"
            licenseUrl.contains("by-nc", true) -> "CC BY-NC"
            licenseUrl.contains("by-nd", true) -> "CC BY-ND"
            licenseUrl.contains("by-sa", true) -> "CC BY-SA"
            licenseUrl.contains("by", true) -> "CC BY"
            else -> "Creative Commons"
        }

    fun isSuitableForGeneralCatalog(): Boolean {
        if (!hasOpenLicense || title.isBlank()) return false
        val searchable = listOf(title, description, subjects.joinToString(" "))
            .joinToString(" ")
            .lowercase(Locale.US)
        return BLOCKED_CONTENT.none { term -> searchable.contains(term) } &&
            BLOCKED_LOW_QUALITY.none { term -> searchable.contains(term) }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("year", year)
        put("description", description)
        put("creator", creator)
        put("licenseUrl", licenseUrl)
        put("posterUrl", posterUrl)
        put("downloads", downloads)
        put("subjects", JSONArray(subjects))
    }

    companion object {
        private val BLOCKED_CONTENT = listOf(
            "sex madness", "sexual", "sex film", "sex education", "nudity", "nude scene",
            "nude", "erotic", "porn", "xxx", "fetish", "stag film", "striptease",
            "prostitution", "brothel", "rape", "adult entertainment", "adult film"
        )
        private val BLOCKED_LOW_QUALITY = listOf(
            "test file", "test video", "sample video", "demo video", "publicvideos",
            "speed ramp filter", "video test", "sample footage"
        )

        fun fromJson(json: JSONObject): Film {
            val subjectsJson = json.optJSONArray("subjects") ?: JSONArray()
            val subjects = buildList {
                for (index in 0 until subjectsJson.length()) {
                    subjectsJson.optString(index).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            return Film(
                id = json.optString("id"),
                title = json.optString("title").ifBlank { "Без названия" },
                year = json.optString("year"),
                description = json.optString("description"),
                creator = json.optString("creator"),
                licenseUrl = json.optString("licenseUrl"),
                posterUrl = json.optString("posterUrl"),
                downloads = json.optLong("downloads", 0L),
                subjects = subjects
            )
        }

        fun fromSearchResult(json: JSONObject): Film? {
            val id = json.optString("identifier").trim()
            val license = json.optString("licenseurl").trim()
            if (id.isEmpty() || !isCreativeCommons(license)) return null
            val subjectValue = json.opt("subject")
            val subjects = when (subjectValue) {
                is JSONArray -> buildList {
                    for (index in 0 until subjectValue.length()) {
                        subjectValue.optString(index).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
                is String -> subjectValue.split(";").map { it.trim() }.filter { it.isNotEmpty() }
                else -> emptyList()
            }
            val rawYear = json.optString("year").ifBlank { json.optString("date") }
            val year = Regex("^(19|20)\\d{2}").find(rawYear)?.value.orEmpty()
            val film = Film(
                id = id,
                title = json.optString("title").ifBlank { "Без названия" },
                year = year,
                description = json.optString("description").replace(Regex("<[^>]+>"), " ").trim(),
                creator = firstValue(json.opt("creator")),
                licenseUrl = license,
                posterUrl = "https://archive.org/services/img/" + UriSegment.encode(id),
                downloads = json.optLong("downloads", 0L),
                subjects = subjects
            )
            return film.takeIf { it.isSuitableForGeneralCatalog() }
        }

        private fun isCreativeCommons(value: String): Boolean {
            val lower = value.lowercase(Locale.US)
            return lower.startsWith("https://creativecommons.org/") ||
                lower.startsWith("http://creativecommons.org/")
        }

        private fun firstValue(value: Any?): String = when (value) {
            is JSONArray -> value.optString(0, "")
            null -> ""
            else -> value.toString()
        }
    }
}

internal object UriSegment {
    fun encode(value: String): String = android.net.Uri.encode(value, "-_.!~'()*")
}
