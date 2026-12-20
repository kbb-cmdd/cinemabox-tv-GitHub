package tv.cinemabox.app

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CatalogRepository {
    suspend fun popular(limit: Int = 30): List<Film> =
        searchCollection(FEATURE_FILMS, extraClause = null, sort = "downloads desc", limit = limit)

    suspend fun newest(limit: Int = 30): List<Film> =
        searchCollection(FEATURE_FILMS, extraClause = null, sort = "publicdate desc", limit = limit)

    suspend fun documentaries(limit: Int = 40): List<Film> =
        searchCollection(PRELINGER, extraClause = null, sort = "downloads desc", limit = limit)

    suspend fun animation(limit: Int = 40): List<Film> =
        searchCollection(FEATURE_FILMS, extraClause = "subject:(animation OR animated OR cartoon)", sort = "downloads desc", limit = limit)

    suspend fun search(query: String, sort: String = "downloads desc", limit: Int = 40): List<Film> {
        val safeQuery = query.trim()
            .replace("\\", " ")
            .replace("\"", " ")
            .replace(Regex("\\s+"), " ")
        val clause = if (safeQuery.isBlank()) null else {
            "(title:\"$safeQuery\" OR description:\"$safeQuery\" OR subject:\"$safeQuery\")"
        }
        return searchCollection(FEATURE_FILMS, clause, sort, limit)
    }

    private suspend fun searchCollection(
        collection: String,
        extraClause: String?,
        sort: String,
        limit: Int
    ): List<Film> = withContext(Dispatchers.IO) {
        val safeLimit = limit.coerceIn(1, 30)
        val requestedRows = safeLimit
        val luceneQuery = buildString {
            append("collection:")
            append(collection)
            append(" AND mediatype:movies AND licenseurl:http*creativecommons.org*")
            if (!extraClause.isNullOrBlank()) {
                append(" AND ")
                append(extraClause)
            }
        }

        val uri = Uri.parse(SEARCH_ENDPOINT).buildUpon()
            .appendQueryParameter("q", luceneQuery)
            .appendQueryParameter("fl[]", "identifier")
            .appendQueryParameter("fl[]", "title")
            .appendQueryParameter("fl[]", "year")
            .appendQueryParameter("fl[]", "date")
            .appendQueryParameter("fl[]", "description")
            .appendQueryParameter("fl[]", "creator")
            .appendQueryParameter("fl[]", "licenseurl")
            .appendQueryParameter("fl[]", "downloads")
            .appendQueryParameter("fl[]", "subject")
            .appendQueryParameter("rows", requestedRows.toString())
            .appendQueryParameter("page", "1")
            .appendQueryParameter("output", "json")
            .appendQueryParameter("sort[]", sort)
            .build()
            .toString()

        val root = getJson(uri)
        val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: JSONArray()
        val result = LinkedHashMap<String, Film>()
        for (index in 0 until docs.length()) {
            val json = docs.optJSONObject(index) ?: continue
            val film = Film.fromSearchResult(json) ?: continue
            result.putIfAbsent(film.id, film)
            if (result.size >= safeLimit) break
        }
        result.values.toList()
    }

    suspend fun resolvePlayableFile(identifier: String): PlayableMedia =
        withContext(Dispatchers.IO) {
            require(identifier.isNotBlank()) { "Не указан идентификатор фильма." }
            val metadataUri = METADATA_ENDPOINT + UriSegment.encode(identifier)
            val root = getJson(metadataUri)
            val metadata = root.optJSONObject("metadata")
                ?: error("Не удалось получить карточку фильма.")
            val license = metadata.optString("licenseurl")
            require(isCreativeCommons(license)) {
                "Перед воспроизведением не удалось подтвердить открытую лицензию."
            }

            val metadataSubjectValue = metadata.opt("subject")
            val metadataSubjects = when (metadataSubjectValue) {
                is JSONArray -> buildList {
                    for (index in 0 until metadataSubjectValue.length()) {
                        metadataSubjectValue.optString(index).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
                is String -> metadataSubjectValue.split(";").map { it.trim() }.filter { it.isNotEmpty() }
                else -> emptyList()
            }
            val metadataFilm = Film(
                id = identifier,
                title = metadata.optString("title"),
                year = metadata.optString("year"),
                description = metadata.optString("description"),
                creator = metadata.optString("creator"),
                licenseUrl = license,
                posterUrl = "https://archive.org/services/img/" + UriSegment.encode(identifier),
                downloads = metadata.optLong("downloads", 0L),
                subjects = metadataSubjects
            )
            require(metadataFilm.isSuitableForGeneralCatalog()) {
                "Эта запись не прошла фильтр каталога."
            }

            val files = root.optJSONArray("files") ?: JSONArray()
            var bestVideo: JSONObject? = null
            var bestVideoScore = Long.MIN_VALUE
            val subtitles = mutableListOf<SubtitleTrack>()

            for (index in 0 until files.length()) {
                val file = files.optJSONObject(index) ?: continue
                val name = file.optString("name")
                if (name.isBlank() || file.optString("private").equals("true", true)) continue
                val lower = name.lowercase(Locale.US)
                val format = file.optString("format").lowercase(Locale.US)

                if (lower.endsWith(".srt") || lower.endsWith(".vtt")) {
                    if (subtitles.size < 8) {
                        val mime = if (lower.endsWith(".vtt")) "text/vtt" else "application/x-subrip"
                        subtitles += SubtitleTrack(
                            url = fileUrl(identifier, name),
                            language = parseLanguage(name),
                            mimeType = mime,
                            label = name.substringAfterLast('/')
                        )
                    }
                }

                val supportedFormat = format.isBlank() ||
                    format.contains("mpeg4") || format.contains("h.264") || format.contains("mp4")
                if (!lower.endsWith(".mp4") || !supportedFormat) continue

                val width = file.optLong("width", 0L)
                val height = file.optLong("height", 0L)
                val size = file.optLong("size", 0L)
                val pixelScore = (width * height * 1_000_000L).coerceAtMost(8_000_000_000_000L)
                val score = pixelScore + size.coerceAtMost(999_999L)
                if (score > bestVideoScore) {
                    bestVideo = file
                    bestVideoScore = score
                }
            }

            val video = bestVideo ?: error("В записи не найден совместимый MP4-файл.")
            PlayableMedia(
                url = fileUrl(identifier, video.optString("name")),
                title = metadata.optString("title").ifBlank { identifier },
                licenseUrl = license,
                subtitles = subtitles
            )
        }

    private fun getJson(target: String): JSONObject {
        val connection = URL(target).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 8_000
        connection.readTimeout = 12_000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", USER_AGENT)
        try {
            val code = connection.responseCode
            val stream: InputStream? = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val body = stream?.use { input ->
                readBounded(input, MAX_RESPONSE_BYTES)
            }.orEmpty()
            if (code !in 200..299) error("Internet Archive вернул HTTP $code.")
            require(body.isNotBlank()) { "Сервис каталога вернул пустой ответ." }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun readBounded(input: InputStream, maximumBytes: Int): String {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > maximumBytes) {
                throw java.io.IOException("Ответ каталога слишком большой; запрос остановлен для защиты памяти телевизора.")
            }
            output.write(buffer, 0, count)
        }
        return output.toString(StandardCharsets.UTF_8.name())
    }

    private fun fileUrl(identifier: String, fileName: String): String {
        val encodedPath = fileName.split('/').joinToString("/") { UriSegment.encode(it) }
        return "https://archive.org/download/" + UriSegment.encode(identifier) + "/" + encodedPath
    }

    private fun parseLanguage(fileName: String): String {
        val token = fileName.substringAfterLast('/').substringBeforeLast('.')
            .split('.', '_', '-', ' ')
            .lastOrNull()
            .orEmpty()
            .lowercase(Locale.US)
        return if (token.matches(Regex("[a-z]{2,3}"))) token else "und"
    }

    private fun isCreativeCommons(value: String): Boolean {
        val lower = value.lowercase(Locale.US)
        return lower.startsWith("https://creativecommons.org/") ||
            lower.startsWith("http://creativecommons.org/")
    }

    data class SubtitleTrack(
        val url: String,
        val language: String,
        val mimeType: String,
        val label: String
    )

    data class PlayableMedia(
        val url: String,
        val title: String,
        val licenseUrl: String,
        val subtitles: List<SubtitleTrack>
    )

    companion object {
        const val SOURCE_NAME = "Internet Archive: Feature Films / Prelinger"
        private const val FEATURE_FILMS = "feature_films"
        private const val PRELINGER = "prelinger"
        private const val SEARCH_ENDPOINT = "https://archive.org/advancedsearch.php"
        private const val METADATA_ENDPOINT = "https://archive.org/metadata/"
        private const val USER_AGENT = "CinemaBoxTV/2.1 (Android TV)"
        private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
    }
}
