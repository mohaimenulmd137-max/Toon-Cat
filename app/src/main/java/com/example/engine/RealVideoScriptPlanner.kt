package com.example.engine

import com.example.domain.model.PlannedRealScene
import kotlin.math.roundToLong

/**
 * Splits a multi-scene Bengali/English real-video description or 1–10 minute script into
 * ordered scenes with curated English visual search keywords and exact scene durations.
 */
object RealVideoScriptPlanner {

    private val conceptMappings: List<Pair<List<String>, String>> = listOf(
        listOf("মহাকাশ", "নভোযান", "রকেট", "চাঁদ", "গ্রহ", "space", "rocket", "planet") to "space rocket stars",
        listOf("মঙ্গল", "mars") to "mars planet desert space",
        listOf("পানির নিচে", "সমুদ্রের নিচে", "প্রবাল", "ডুবুরি", "underwater", "coral") to "underwater ocean coral fish",
        listOf("মরুভূমি", "পিরামিড", "উট", "বালু", "desert", "pyramid") to "desert sand dunes sunset",
        listOf("আগ্নেয়গিরি", "লাভা", "volcano", "lava") to "volcano lava mountain",
        listOf("ঝরনা", "জলপ্রপাত", "waterfall") to "waterfall nature forest",
        listOf("তুষার", "বরফ", "হিমালয়", "snow", "mountain", "ice") to "snowy mountain landscape",
        listOf("পাহাড়", "mountain", "hill") to "green mountain clouds",
        listOf("সমুদ্র", "সৈকত", "সাগর", "beach", "ocean", "sea") to "ocean waves beach",
        listOf("নদী", "নৌকা", "ঘাট", "জেলে", "মাছ ধর", "জাল", "river", "boat", "fishing") to "river boat fisherman water",
        listOf("মাছ", "বেলে মাছ", "fish") to "fresh fish market",
        listOf("বাজার", "সবজি", "দাঁড়িপাল্লা", "কেনাকাটা", "বেচাকেনা", "হাট", "market", "vegetable") to "street vegetable market shopping",
        listOf("চায়ের দোকান", "চা বানা", "চা খা", "কফি", "tea", "coffee", "cafe") to "pouring hot tea cup",
        listOf("স্কুল", "ইস্কুল", "ক্লাস", "ছাত্র", "শিক্ষক", "শিক্ষিকা", "ব্ল্যাকবোর্ড", "school", "classroom", "teacher") to "classroom teacher students",
        listOf("হাসপাতাল", "ডাক্তার", "hospital", "doctor") to "hospital doctor medical",
        listOf("আদালত", "বিচারক", "কোর্ট", "court", "judge") to "courtroom judge gavel",
        listOf("মসজিদ", "ঈদগাহ", "মিনার", "mosque") to "mosque architecture dome",
        listOf("রাজপ্রাসাদ", "প্রাসাদ", "দুর্গ", "palace", "castle") to "historic palace castle",
        listOf("ট্রেন", "রেল", "স্টেশন", "train", "railway") to "train railway station",
        listOf("বিমান", "এয়ারপোর্ট", "ফ্লাইট", "airport", "airplane") to "airplane airport sky",
        listOf("গাড়ি", "বাস", "রিকশা", "ট্রাফিক", "যানজট", "রাস্তা", "car", "traffic", "street") to "city street traffic driving",
        listOf("বৃষ্টি", "বর্ষা", "rain", "rainy") to "rain drops street",
        listOf("রাত", "নিশি", "অন্ধকার", "night", "neon") to "night city lights",
        listOf("সূর্যাস্ত", "সন্ধ্যা", "বিকেল", "গোধূলি", "sunset", "evening") to "golden sunset sky",
        listOf("ভোর", "সকাল", "সূর্যোদয়", "sunrise", "morning") to "morning sunrise nature",
        listOf("গ্রাম", "বাড়ি", "কৃষক", "খেত", "ধান", "village", "farm", "rural") to "green rural village nature",
        listOf("জঙ্গল", "বন", "গাছ", "পাখি", "forest", "jungle", "tree") to "green forest sunlight trees",
        listOf("আগুন", "ক্যাম্পফায়ার", "তাঁবু", "campfire", "fire", "tent") to "campfire night forest",
        listOf("অফিস", "কম্পিউটার", "ল্যাপটপ", "কাজ", "office", "laptop", "work") to "office working laptop",
        listOf("রান্না", "খাবার", "হোটেল", "রেস্টুরেন্ট", "cooking", "food", "kitchen") to "cooking kitchen food",
        listOf("খেলা", "স্টেডিয়াম", "ফুটবল", "ক্রিকেট", "sports", "stadium", "football") to "stadium sports running",
        listOf("শহর", "ঢাকা", "দালান", "city", "urban") to "modern city skyline",
        listOf("হাঁট", "দৌড়", "মানুষ", "লোকজন", "walk", "run", "people") to "people walking city",
        listOf("কথা", "আড্ডা", "পরিবার", "বন্ধু", "family", "friends", "talking") to "friends talking smiling"
    )

    fun planScenesFromScript(
        rawScript: String,
        requestedTotalDurationMs: Long? = null
    ): List<PlannedRealScene> {
        val text = rawScript.trim().ifBlank {
            "সকালে সবুজ গ্রাম ও নদীর দৃশ্য, তারপর শহরের ব্যস্ত রাস্তা এবং সন্ধ্যায় প্রাকৃতিক সূর্যাস্ত"
        }
        val detectedDuration = SmartVoiceDirectorEngine.detectTargetDurationMs(text.lowercase())
        val targetTotalMs = (requestedTotalDurationMs ?: detectedDuration)?.coerceIn(8_000L, 600_000L)

        val rawSegments = splitIntoSceneSegments(text)
        val rawPlanned = rawSegments.mapIndexed { idx, seg ->
            val cleanText = seg.second.trim()
            val (primaryQuery, fallbacks) = buildVisualSearchQueries(cleanText)
            val baseDur = when {
                cleanText.length > 90 -> 14_000L
                cleanText.length > 45 -> 11_000L
                else -> 8_000L
            }
            PlannedRealScene(
                index = idx,
                title = seg.first,
                description = cleanText,
                searchQueryEn = primaryQuery,
                fallbackQueriesEn = fallbacks,
                targetDurationMs = baseDur
            )
        }

        if (targetTotalMs == null || rawPlanned.isEmpty()) return rawPlanned

        val totalRaw = rawPlanned.sumOf { it.targetDurationMs }.coerceAtLeast(1L)
        var accumulated = 0L
        return rawPlanned.mapIndexed { idx, sc ->
            val scaled = if (idx == rawPlanned.lastIndex) {
                (targetTotalMs - accumulated).coerceAtLeast(3_000L)
            } else {
                ((sc.targetDurationMs.toDouble() / totalRaw.toDouble()) * targetTotalMs).roundToLong()
                    .coerceAtLeast(3_000L)
            }
            accumulated += scaled
            sc.copy(targetDurationMs = scaled)
        }
    }

    private fun splitIntoSceneSegments(text: String): List<Pair<String, String>> {
        val sceneHeaderRegex = Regex("""^\s*(?:দৃশ্য|scene)\s*([০-৯0-9]+)\s*(?:[:ঃ\-—]\s*(.*)|\s+(.*))?$""", RegexOption.IGNORE_CASE)
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }

        if (lines.any { sceneHeaderRegex.matches(it) }) {
            val out = mutableListOf<Pair<String, StringBuilder>>()
            for (line in lines) {
                val match = sceneHeaderRegex.matchEntire(line)
                if (match != null) {
                    val num = match.groupValues[1]
                    val rest = (match.groupValues[2].ifBlank { match.groupValues[3] }).trim()
                    val title = if (rest.isNotBlank()) "দৃশ্য $num: ${rest.take(28)}" else "দৃশ্য $num"
                    val sb = StringBuilder()
                    if (rest.isNotBlank()) sb.append(rest)
                    out += title to sb
                } else {
                    if (out.isEmpty()) {
                        out += "দৃশ্য ১" to StringBuilder(line)
                    } else {
                        val last = out.last().second
                        if (last.isNotEmpty()) last.append("। ")
                        last.append(line)
                    }
                }
            }
            return out
                .mapIndexed { idx, pair -> pair.first to pair.second.toString().ifBlank { "দৃশ্য ${idx + 1}" } }
                .take(24)
        }

        val normalized = text
            .replace("\n", " । ")
            .replace("তারপর", " । তারপর")
            .replace("এরপর", " । এরপর")
            .replace("এবার", " । এবার")
        val parts = normalized.split(Regex("""[।|,.;\n]+"""))
            .map { it.trim() }
            .filter { part ->
                part.isNotBlank() && !isPureDurationClause(part.lowercase())
            }
            .take(18)

        if (parts.isEmpty()) return listOf("দৃশ্য ১" to text)
        return parts.mapIndexed { idx, p -> "দৃশ্য ${idx + 1}" to p }
    }

    private fun isPureDurationClause(lower: String): Boolean {
        val hasTimeUnit = "সেকেন্ড" in lower || "মিনিট" in lower || "sec" in lower || "min" in lower
        return hasTimeUnit && lower.length <= 32 && conceptMappings.none { (keys, _) -> keys.any { it in lower } }
    }

    fun buildVisualSearchQueries(description: String): Pair<String, List<String>> {
        val lower = description.lowercase()
        val matchedTopics = mutableListOf<String>()
        conceptMappings.forEach { (keywords, queryEn) ->
            if (keywords.any { it in lower }) {
                matchedTopics += queryEn
            }
        }

        // Extract any existing ASCII/English descriptive words too
        val asciiWords = Regex("""[a-zA-Z]{3,}""")
            .findAll(lower)
            .map { it.value }
            .filterNot { it in setOf("the", "and", "with", "for", "scene", "min", "minute", "minutes", "sec", "second", "seconds") }
            .distinct()
            .take(4)
            .toList()

        val primary = when {
            matchedTopics.isNotEmpty() -> {
                matchedTopics.take(2)
                    .flatMap { it.split(" ") }
                    .distinct()
                    .take(4)
                    .joinToString(" ")
            }
            asciiWords.isNotEmpty() -> asciiWords.joinToString(" ")
            else -> "nature landscape city"
        }

        val fallbacks = buildList {
            matchedTopics.forEach { topic ->
                val parts = topic.split(" ")
                if (parts.size >= 2) add("${parts[0]} ${parts[1]}")
                if (parts.isNotEmpty()) add(parts.first())
            }
            if (asciiWords.isNotEmpty()) add(asciiWords.first())
            add("nature landscape")
        }.distinct().filter { it != primary }

        return primary to fallbacks
    }
}
