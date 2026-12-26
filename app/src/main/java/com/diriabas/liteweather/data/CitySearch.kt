package com.diriabas.liteweather.data

import com.diriabas.liteweather.domain.City
import kotlinx.coroutines.CancellationException

object CitySearch {
    private fun norm(s: String): String =
        s.lowercase().replace('ё', 'е').replace(".", "").trim()

    private fun key(g: GeoDto): String = "${g.id}:${g.latitude}:${g.longitude}"

    private suspend fun safe(block: suspend () -> List<GeoDto>): List<GeoDto> = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

    private fun matches(token: String, word: String): Boolean =
        word.startsWith(token) || (token.length >= 5 && word.startsWith(token.take(5)))

    private fun score(g: GeoDto, tokens: List<String>): Int {
        val words = listOfNotNull(g.name, g.admin1, g.admin2, g.admin3, g.country)
            .flatMap { norm(it).split(' ', '-', ',') }
            .filter { it.isNotEmpty() }
        return tokens.count { t -> words.any { w -> matches(t, w) } }
    }

    suspend fun search(api: GeocodingApi, input: String): List<City> {
        val text = input.trim().replace(Regex("\\s+"), " ")
        if (text.length < 2) return emptyList()

        val all = LinkedHashMap<String, GeoDto>()
        fun add(list: List<GeoDto>) {
            list.forEach { all.putIfAbsent(key(it), it) }
        }

        add(api.search(text, 100).results)

        val hasComma = text.contains(',')
        val rawTokens = text.split(' ', ',').filter { it.isNotBlank() }
        if (rawTokens.size >= 2) {
            if (!hasComma) {
                for (k in rawTokens.size - 1 downTo 1) {
                    val place = rawTokens.take(k).joinToString(" ")
                    val qualifier = rawTokens.drop(k).joinToString(" ")
                    add(safe { api.search("$place, $qualifier", 100).results })
                }
            }
            val head = if (hasComma) text.substringBefore(',').trim() else rawTokens.first()
            add(safe { api.search(head, 100).results })
        }

        val tokens = rawTokens.map { norm(it) }.filter { it.isNotEmpty() }
        val scored = all.values.map { it to score(it, tokens) }
        val maxScore = scored.maxOfOrNull { it.second } ?: 0
        val picked = if (tokens.size >= 2 && maxScore >= 2) {
            scored.filter { it.second == maxScore }
        } else {
            scored
        }
        val ranked = picked
            .sortedWith(compareByDescending<Pair<GeoDto, Int>> { it.second }.thenByDescending { it.first.population ?: 0L })
            .map { it.first }
            .take(10)

        val dupes = ranked.groupingBy { norm(it.name) + "|" + norm(it.admin1.orEmpty()) }.eachCount()
        return ranked.map { g ->
            val k = norm(g.name) + "|" + norm(g.admin1.orEmpty())
            val region = if ((dupes[k] ?: 0) > 1) {
                listOfNotNull(g.admin1, g.admin2).filter { it.isNotBlank() }.distinct().joinToString(", ")
            } else {
                g.admin1
            }
            City(g.name, g.country, g.latitude, g.longitude, region?.takeIf { it.isNotBlank() })
        }
    }
}
