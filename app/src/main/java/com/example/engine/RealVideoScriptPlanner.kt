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
        listOf("শুকনো খাল", "শুকিয়ে", "ফাটা কাদা", "ফাটা মাটি", "খরা", "drought", "dry") to "dry earth cracked mud drought",
        listOf("বাঁধ ভেঙে", "পানি ছুট", "পানি আসছে", "প্রবাহমান", "স্রোত", "কলকল", "ছলাৎ") to "flowing water river stream",
        listOf("খাল", "জলাশয়", "canal", "stream", "creek") to "canal water rural stream",
        listOf("ধানের চারা", "ধান", "ক্ষেত", "ফসল", "সবুজ ধানের মাঠ", "rice", "paddy", "crop") to "green rice paddy field agriculture",
        listOf("পাথর", "ডালপালা", "বাঁধ", "ঝোপঝাড়", "rock", "boulder", "branches") to "rocks forest branches stream",
        listOf("কোদাল", "কাদা", "দড়ি", "পরিশ্রম", "টান", "খনন", "dig", "mud", "rope") to "farmers digging soil teamwork",
        listOf("নদী", "নৌকা", "ঘাট", "জেলে", "মাছ ধর", "জাল", "river", "boat", "fishing") to "river boat fisherman water",
        listOf("মাছ", "বেলে মাছ", "fish") to "fresh fish market",
        listOf("বাজার", "সবজি", "দাঁড়িপাল্লা", "কেনাকাটা", "বেচাকেনা", "হাট", "market", "vegetable") to "vegetable market street shopping",
        listOf("চায়ের দোকান", "চা বানা", "চা খা", "কফি", "tea", "coffee", "cafe") to "tea cup pouring hot",
        listOf("স্কুল", "ইস্কুল", "ক্লাস", "ছাত্র", "শিক্ষক", "শিক্ষিকা", "ব্ল্যাকবোর্ড", "school", "classroom", "teacher") to "classroom teacher students",
        listOf("হাসপাতাল", "ডাক্তার", "hospital", "doctor") to "hospital doctor medical",
        listOf("আদালত", "বিচারক", "কোর্ট", "court", "judge") to "courtroom judge gavel",
        listOf("মসজিদ", "ঈদগাহ", "মিনার", "mosque") to "mosque architecture dome",
        listOf("রাজপ্রাসাদ", "প্রাসাদ", "দুর্গ", "palace", "castle") to "palace castle historic",
        listOf("ট্রেন", "রেল", "স্টেশন", "train", "railway") to "train railway station",
        listOf("বিমান", "এয়ারপোর্ট", "ফ্লাইট", "airport", "airplane") to "airplane airport sky",
        listOf("গাড়ি", "বাস", "রিকশা", "ট্রাফিক", "যানজট", "রাস্তা", "car", "traffic", "street") to "city street traffic driving",
        listOf("বৃষ্টি", "বর্ষা", "rain", "rainy") to "rain drops street",
        listOf("রাত", "নিশি", "অন্ধকার", "night", "neon") to "night city lights",
        listOf("সূর্যাস্ত", "সন্ধ্যা", "বিকেল", "গোধূলি", "sunset", "evening") to "sunset golden sky",
        listOf("ভোর", "সকাল", "সূর্যোদয়", "sunrise", "morning") to "sunrise morning nature",
        listOf("গ্রাম", "বাড়ি", "কৃষক", "উঠোন", "উঠান", "village", "farm", "rural") to "village green rural nature",
        listOf("পাখি", "প্রজাপতি", "পাতা", "bird", "butterfly") to "birds flying nature trees",
        listOf("জঙ্গল", "বন", "গাছ", "forest", "jungle", "tree") to "forest green trees sunlight",
        listOf("আগুন", "ক্যাম্পফায়ার", "তাঁবু", "campfire", "fire", "tent") to "campfire night forest",
        listOf("অফিস", "কম্পিউটার", "ল্যাপটপ", "কাজ", "office", "laptop", "work") to "office laptop working",
        listOf("রান্না", "খাবার", "হোটেল", "রেস্টুরেন্ট", "cooking", "food", "kitchen") to "cooking food kitchen",
        listOf("খেলা", "স্টেডিয়াম", "ফুটবল", "ক্রিকেট", "sports", "stadium", "football") to "stadium sports running",
        listOf("শহর", "ঢাকা", "দালান", "city", "urban") to "city skyline modern",
        listOf("হাঁট", "দৌড়", "মানুষ", "লোকজন", "অভিযান", "walk", "run", "people") to "people walking outdoors",
        listOf("স্বস্তি", "আনন্দ", "খুশি", "সমাপ্তি", "কথা", "আড্ডা", "পরিবার", "বন্ধু", "family", "friends", "happy") to "happy people rural smiling"
    )

    private fun normalizeDigits(text: String): String = text.map { ch ->
        when (ch) {
            '০' -> '0'; '১' -> '1'; '২' -> '2'; '৩' -> '3'; '৪' -> '4'
            '৫' -> '5'; '৬' -> '6'; '৭' -> '7'; '৮' -> '8'; '৯' -> '9'
            else -> ch
        }
    }.joinToString("")

    private fun parseSpanDurationMs(spanText: String?): Long? {
        if (spanText.isNullOrBlank()) return null
        val norm = normalizeDigits(spanText)
        val times = Regex("""(\d{1,2})\s*:\s*(\d{2})""").findAll(norm).map { m ->
            val min = m.groupValues[1].toLongOrNull() ?: 0L
            val sec = m.groupValues[2].toLongOrNull() ?: 0L
            (min * 60L + sec) * 1000L
        }.toList()
        if (times.size >= 2 && times.last() > times.first()) {
            return (times.last() - times.first()).coerceIn(4_000L, 180_000L)
        }
        return null
    }

    fun planScenesFromScript(
        rawScript: String,
        requestedTotalDurationMs: Long? = null
    ): List<PlannedRealScene> {
        val text = rawScript.trim().ifBlank {
            "সকালে সবুজ গ্রাম ও নদীর দৃশ্য, তারপর শহরের ব্যস্ত রাস্তা এবং সন্ধ্যায় প্রাকৃতিক সূর্যাস্ত"
        }
        val detectedDuration = SmartVoiceDirectorEngine.detectTargetDurationMs(text.lowercase())
        val explicitTotalMs = requestedTotalDurationMs ?: detectedDuration

        val rawSegments = splitIntoSceneSegments(text)
        val rawPlanned = rawSegments.mapIndexed { idx, seg ->
            val cleanText = seg.description.trim()
            val (primaryQuery, fallbacks) = buildVisualSearchQueries(seg.visualPriorityText)
            val baseDur = seg.explicitDurationMs ?: when {
                cleanText.length > 90 -> 14_000L
                cleanText.length > 45 -> 11_000L
                else -> 8_000L
            }
            PlannedRealScene(
                index = idx,
                title = seg.title,
                description = cleanText,
                searchQueryEn = primaryQuery,
                fallbackQueriesEn = fallbacks,
                targetDurationMs = baseDur
            )
        }

        val targetTotalMs = explicitTotalMs?.coerceIn(8_000L, 600_000L)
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

    private data class ParsedSegment(
        val title: String,
        val description: String,
        val visualPriorityText: String,
        val explicitDurationMs: Long? = null
    )

    private fun splitIntoSceneSegments(text: String): List<ParsedSegment> {
        val sceneHeaderRegex = Regex(
            """^\s*(?:দৃশ্য|scene)\s*([০-৯0-9]+)\s*(?:\(([^)]*)\))?\s*(?:[:ঃ\-—]\s*(.*)|\s+(.*))?$""",
            RegexOption.IGNORE_CASE
        )
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }

        if (lines.any { sceneHeaderRegex.matches(it) }) {
            data class Acc(
                val title: String,
                val headerDesc: String,
                val explicitDurMs: Long?,
                val allLines: MutableList<String>,
                val envLines: MutableList<String>
            )
            val out = mutableListOf<Acc>()
            for (line in lines) {
                val match = sceneHeaderRegex.matchEntire(line)
                if (match != null) {
                    val num = match.groupValues[1]
                    val timeSpan = match.groupValues[2].trim().takeIf { it.isNotBlank() }
                    val durMs = parseSpanDurationMs(timeSpan)
                    val rest = (match.groupValues[3].ifBlank { match.groupValues[4] }).trim()
                    val title = if (rest.isNotBlank()) "দৃশ্য $num: ${rest.take(30)}" else "দৃশ্য $num"
                    val acc = Acc(
                        title = title,
                        headerDesc = rest,
                        explicitDurMs = durMs,
                        allLines = mutableListOf<String>().apply { if (rest.isNotBlank()) add(rest) },
                        envLines = mutableListOf<String>().apply { if (rest.isNotBlank()) add(rest) }
                    )
                    out += acc
                } else {
                    if (out.isEmpty()) {
                        out += Acc("দৃশ্য ১", "", null, mutableListOf(line), mutableListOf(line))
                    } else {
                        val last = out.last()
                        last.allLines += line
                        val low = line.lowercase()
                        if (low.startsWith("পরিবেশ") || low.startsWith("আলো") || low.startsWith("ক্যামেরা") || ":" !in line) {
                            last.envLines += line
                        }
                    }
                }
            }
            return out.take(24).mapIndexed { idx, acc ->
                val cleanDesc = acc.allLines.joinToString("। ").ifBlank { "দৃশ্য ${idx + 1}" }
                val visualPriority = (acc.envLines + acc.allLines).joinToString(" । ")
                ParsedSegment(
                    title = acc.title,
                    description = cleanDesc,
                    visualPriorityText = visualPriority,
                    explicitDurationMs = acc.explicitDurMs
                )
            }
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

        if (parts.isEmpty()) return listOf(ParsedSegment("দৃশ্য ১", text, text))
        return parts.mapIndexed { idx, p -> ParsedSegment("দৃশ্য ${idx + 1}", p, p) }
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
            matchedTopics.size >= 2 -> {
                val topWords = matchedTopics.take(2)
                    .flatMap { topic -> topic.split(" ").take(2) }
                    .distinct()
                (topWords + matchedTopics.first().split(" "))
                    .distinct()
                    .take(4)
                    .joinToString(" ")
            }
            matchedTopics.isNotEmpty() -> {
                matchedTopics.first()
                    .split(" ")
                    .distinct()
                    .take(4)
                    .joinToString(" ")
            }
            asciiWords.isNotEmpty() -> asciiWords.joinToString(" ")
            else -> "nature landscape village"
        }

        val fallbacks = buildList {
            matchedTopics.forEach { topic ->
                val parts = topic.split(" ")
                if (parts.size >= 2) add("${parts[0]} ${parts[1]}")
                if (parts.isNotEmpty()) add(parts.first())
            }
            if (asciiWords.isNotEmpty()) add(asciiWords.first())
            add("rural nature landscape")
            add("nature river trees")
        }.distinct().filter { it != primary }

        return primary to fallbacks
    }
}
