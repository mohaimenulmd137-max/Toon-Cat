package com.example.engine

import com.example.domain.model.AmbientDetail
import com.example.domain.model.BackdropElement
import com.example.domain.model.CelestialType
import com.example.domain.model.LightingMood
import com.example.domain.model.ProceduralSceneSpec
import com.example.domain.model.TerrainType

/**
 * Offline Procedural World & Scene Synthesizer.
 * Analyzes ANY natural Bengali or English description — even environments not present
 * in built-in presets (space/moon/rocket, desert/pyramids, royal palace, courtroom,
 * mosque/eidgah, underwater, volcano, waterfall, campfire, bridge at night, snow camp,
 * stadium/stage, caves, or custom sky/ground combinations) — and composes a multi-layer
 * ProceduralSceneSpec rendered directly on Canvas inside StageRenderer.
 */
object ProceduralSceneSynthesizer {

    private val customWorldTriggers: List<String> = listOf(
        "মহাকাশ", "চাঁদে", "চাঁদের দেশ", "চাঁদের মাটি", "মঙ্গল", "গ্রহ", "নক্ষত্র", "রকেট", "নভোযান", "উপগ্রহ",
        "মরুভূমি", "পিরামিড", "উট", "সাহারা", "বালুর পাহাড়",
        "রাজপ্রাসাদ", "রাজবাড়ি", "সিংহাসন", "প্রাসাদ", "দুর্গ", "জমিদার",
        "আদালত", "কোর্ট", "বিচারক", "কাঠগড়া", "উকিল",
        "মসজিদ", "ঈদগাহ", "মিনার", "গম্বুজ", "মাদ্রাসা",
        "পানির নিচে", "সমুদ্রের নিচে", "সাগরের তলে", "ডুবুরি", "প্রবাল",
        "আগ্নেয়গিরি", "লাভা", "দ্বীপ",
        "ঝরনা", "জলপ্রপাত", "গুহা", "ক্যাম্পফায়ার", "ক্যাম্প", "আগুন", "তাঁবু", "মশাল",
        "সেতু", "ব্রিজ", "সাঁকো",
        "হিমালয়", "বরফের পাহাড়", "ইগলু",
        "স্টেজ", "মঞ্চ", "কনসার্ট", "স্টেডিয়াম", "গ্যালারি"
    )

    fun requiresProceduralSynthesis(lower: String): Boolean =
        customWorldTriggers.any { it in lower }

    fun synthesizeFromDescription(
        description: String,
        lightingHint: LightingMood? = null
    ): ProceduralSceneSpec {
        val raw = description.trim()
        val lower = raw.lowercase()
        val isNight = lightingHint == LightingMood.NIGHT ||
            listOf("রাত", "নিশি", "অন্ধকার", "জ্যোৎস্না", "চাঁদনী", "তারা", "নক্ষত্র", "মহাকাশ", "গুহা").any { it in lower }
        val isSunset = lightingHint == LightingMood.GOLDEN_HOUR ||
            listOf("সন্ধ্যা", "বিকেল", "গোধূলি", "ভোর", "সূর্যাস্ত").any { it in lower }

        // 1. Space / Moon / Mars / Rocket / Alien Planet
        if (listOf("মহাকাশ", "চাঁদে", "চাঁদের দেশ", "চাঁদের মাটি", "মঙ্গল", "গ্রহ", "রকেট", "নভোযান", "উপগ্রহ").any { it in lower }) {
            val isMars = "মঙ্গল" in lower || "লাল গ্রহ" in lower
            val isNebula = "নেবুলা" in lower || "ছায়াপথ" in lower || "গ্যালাক্সি" in lower
            val elements = buildList {
                add(BackdropElement.SPACESHIP)
                if ("রকেট" in lower || "লঞ্চ" in lower || "উৎক্ষেপণ" in lower) add(BackdropElement.ROCKET_LAUNCHPAD)
                if ("পাহাড়" in lower) add(BackdropElement.MOUNTAIN_PEAKS)
            }
            return ProceduralSceneSpec(
                themeLabel = if (isMars) "মঙ্গল গ্রহের অভিযাত্রা" else "মহাকাশ ও চাঁদের জগত",
                sourcePrompt = raw,
                skyTopHex = if (isMars) 0xFF2B1018 else 0xFF050816,
                skyHorizonHex = if (isMars) 0xFF7C2D12 else 0xFF172554,
                groundHex = if (isMars) 0xFFB45309 else 0xFF64748B,
                groundAccentHex = if (isMars) 0xFF78350F else 0xFF334155,
                celestial = if (isNebula) CelestialType.NEBULA_GALAXY else CelestialType.SPACE_PLANETS,
                terrain = TerrainType.MOON_CRATERS,
                backdropElements = elements,
                ambientDetails = listOf(AmbientDetail.TWINKLING_STARS, AmbientDetail.SHOOTING_STARS)
            )
        }

        // 2. Underwater / Coral / Bubbles / Ocean floor
        if (listOf("পানির নিচে", "সমুদ্রের নিচে", "সাগরের তলে", "ডুবুরি", "প্রবাল").any { it in lower }) {
            return ProceduralSceneSpec(
                themeLabel = "সাগরের তলদেশ",
                sourcePrompt = raw,
                skyTopHex = 0xFF0369A1,
                skyHorizonHex = 0xFF0284C7,
                groundHex = 0xFFD9B97C,
                groundAccentHex = 0xFF0E7490,
                celestial = CelestialType.NONE,
                terrain = TerrainType.UNDERWATER_SEABED,
                backdropElements = listOf(BackdropElement.CORAL_REEFS),
                ambientDetails = listOf(AmbientDetail.RISING_BUBBLES, AmbientDetail.WATER_RIPPLES)
            )
        }

        // 3. Desert / Pyramids / Dunes / Campfire
        if (listOf("মরুভূমি", "পিরামিড", "সাহারা", "উট", "বালুর পাহাড়").any { it in lower }) {
            val elements = buildList {
                add(BackdropElement.PYRAMIDS)
                if ("তাঁবু" in lower || "ক্যাম্প" in lower) add(BackdropElement.TENT_CAMP)
                if ("আগুন" in lower || "ক্যাম্পফায়ার" in lower || isNight) add(BackdropElement.CAMPFIRE)
                add(BackdropElement.PALM_TREES)
            }
            return ProceduralSceneSpec(
                themeLabel = "মরুভূমি ও পিরামিড",
                sourcePrompt = raw,
                skyTopHex = when {
                    isNight -> 0xFF0F172A
                    isSunset -> 0xFF9A3412
                    else -> 0xFF38BDF8
                },
                skyHorizonHex = when {
                    isNight -> 0xFF1E293B
                    isSunset -> 0xFFFDBA74
                    else -> 0xFFFDE68A
                },
                groundHex = if (isNight) 0xFF926E3C else 0xFFE6BE7A,
                groundAccentHex = if (isNight) 0xFF78350F else 0xFFD97706,
                celestial = if (isNight) CelestialType.CRESCENT_MOON else if (isSunset) CelestialType.GOLDEN_SUNSET else CelestialType.SUN,
                terrain = TerrainType.DESERT_DUNES,
                backdropElements = elements,
                ambientDetails = buildList {
                    if (isNight) add(AmbientDetail.TWINKLING_STARS) else add(AmbientDetail.DRIFTING_CLOUDS)
                    if (BackdropElement.CAMPFIRE in elements) add(AmbientDetail.FLICKERING_FIRE)
                }
            )
        }

        // 4. Royal Palace / Castle / Throne / Jamidar Bari
        if (listOf("রাজপ্রাসাদ", "রাজবাড়ি", "সিংহাসন", "প্রাসাদ", "দুর্গ", "জমিদার").any { it in lower }) {
            val isIndoorThrone = "ভিতরে" in lower || "সিংহাসন" in lower || "দরবার" in lower
            return ProceduralSceneSpec(
                themeLabel = if (isIndoorThrone) "রাজদরবার ও সিংহাসন" else "রাজপ্রাসাদ ও দুর্গ",
                sourcePrompt = raw,
                skyTopHex = if (isIndoorThrone) 0xFF451A03 else if (isNight) 0xFF0F172A else 0xFF2563EB,
                skyHorizonHex = if (isIndoorThrone) 0xFF78350F else if (isSunset) 0xFFFDBA74 else 0xFFBAE6FD,
                groundHex = if (isIndoorThrone) 0xFF991B1B else 0xFF65A30D,
                groundAccentHex = 0xFFD97706,
                celestial = if (isIndoorThrone) CelestialType.NONE else if (isNight) CelestialType.FULL_MOON else CelestialType.SUN,
                terrain = if (isIndoorThrone) TerrainType.MARBLE_HALL else TerrainType.FLAT_GRASS,
                backdropElements = buildList {
                    add(BackdropElement.PALACE_CASTLE)
                    if ("লণ্ঠন" in lower || "বাতি" in lower || isNight || isIndoorThrone) add(BackdropElement.LANTERNS)
                    if (!isIndoorThrone) add(BackdropElement.LUSH_TREES)
                },
                ambientDetails = buildList {
                    if (isNight && !isIndoorThrone) add(AmbientDetail.TWINKLING_STARS)
                    if (!isIndoorThrone && !isNight) add(AmbientDetail.DRIFTING_CLOUDS)
                    if (isNight || isIndoorThrone) add(AmbientDetail.GLOWING_FIREFLIES)
                }
            )
        }

        // 5. Courtroom / Judge
        if (listOf("আদালত", "কোর্ট", "বিচারক", "কাঠগড়া", "উকিল").any { it in lower }) {
            return ProceduralSceneSpec(
                themeLabel = "আদালত কক্ষ",
                sourcePrompt = raw,
                skyTopHex = 0xFF292524,
                skyHorizonHex = 0xFF57534E,
                groundHex = 0xFF78350F,
                groundAccentHex = 0xFF451A03,
                celestial = CelestialType.NONE,
                terrain = TerrainType.WOODEN_FLOOR,
                backdropElements = listOf(BackdropElement.COURTROOM_BENCH),
                ambientDetails = emptyList()
            )
        }

        // 6. Mosque / Eidgah / Minar
        if (listOf("মসজিদ", "ঈদগাহ", "মিনার", "গম্বুজ", "মাদ্রাসা").any { it in lower }) {
            return ProceduralSceneSpec(
                themeLabel = "মসজিদ ও ঈদগাহ প্রাঙ্গণ",
                sourcePrompt = raw,
                skyTopHex = if (isNight) 0xFF0B132B else if (isSunset) 0xFFEA580C else 0xFF0EA5E9,
                skyHorizonHex = if (isNight) 0xFF1E3A5F else if (isSunset) 0xFFFDE047 else 0xFFE0F2FE,
                groundHex = 0xFF4ADE80,
                groundAccentHex = 0xFF166534,
                celestial = if (isNight) CelestialType.CRESCENT_MOON else if (isSunset) CelestialType.GOLDEN_SUNSET else CelestialType.SUN,
                terrain = TerrainType.DIRT_PATH,
                backdropElements = buildList {
                    add(BackdropElement.MOSQUE_DOMES)
                    add(BackdropElement.PALM_TREES)
                    if (isNight || "বাতি" in lower || "আলো" in lower) add(BackdropElement.LANTERNS)
                },
                ambientDetails = buildList {
                    if (isNight) add(AmbientDetail.TWINKLING_STARS) else add(AmbientDetail.DRIFTING_CLOUDS)
                }
            )
        }

        // 7. Volcano / Lava / Island
        if (listOf("আগ্নেয়গিরি", "লাভা", "জ্বালামুখ").any { it in lower }) {
            return ProceduralSceneSpec(
                themeLabel = "আগ্নেয়গিরি ও লাভা উপত্যকা",
                sourcePrompt = raw,
                skyTopHex = 0xFF1C1917,
                skyHorizonHex = 0xFF9A3412,
                groundHex = 0xFF292524,
                groundAccentHex = 0xFFEA580C,
                celestial = CelestialType.NONE,
                terrain = TerrainType.MOON_CRATERS,
                backdropElements = listOf(BackdropElement.VOLCANO, BackdropElement.MOUNTAIN_PEAKS, BackdropElement.CAMPFIRE),
                ambientDetails = listOf(AmbientDetail.FLICKERING_FIRE)
            )
        }

        // 8. Stage / Concert / Stadium / Spotlight
        if (listOf("স্টেজ", "মঞ্চ", "কনসার্ট", "স্টেডিয়াম", "গ্যালারি").any { it in lower }) {
            val isStadium = "স্টেডিয়াম" in lower || "গ্যালারি" in lower || "খেলা" in lower
            return ProceduralSceneSpec(
                themeLabel = if (isStadium) "স্টেডিয়াম ও মাঠ" else "মঞ্চ ও আলোকসজ্জা",
                sourcePrompt = raw,
                skyTopHex = 0xFF090D16,
                skyHorizonHex = if (isStadium) 0xFF1E3A8A else 0xFF311042,
                groundHex = if (isStadium) 0xFF16A34A else 0xFF1E293B,
                groundAccentHex = if (isStadium) 0xFFF8FAFC else 0xFFEAB308,
                celestial = if (isStadium) CelestialType.FULL_MOON else CelestialType.NONE,
                terrain = if (isStadium) TerrainType.FLAT_GRASS else TerrainType.MARBLE_HALL,
                backdropElements = listOf(
                    if (isStadium) BackdropElement.STADIUM_LIGHTS else BackdropElement.STAGE_SPOTLIGHTS
                ),
                ambientDetails = listOf(AmbientDetail.STAGE_BEAMS, AmbientDetail.TWINKLING_STARS)
            )
        }

        // 9. Bridge / Waterfall / Campfire / Cave / Snow Camp / General Dynamic Composer
        val elements = mutableListOf<BackdropElement>()
        val ambient = mutableListOf<AmbientDetail>()

        if ("পাহাড়" in lower || "হিমালয়" in lower || "পর্বত" in lower) elements += BackdropElement.MOUNTAIN_PEAKS
        if ("টিলা" in lower || "সবুজ" in lower || "প্রান্তর" in lower) elements += BackdropElement.ROLLING_HILLS
        if ("ঝরনা" in lower || "জলপ্রপাত" in lower) {
            elements += BackdropElement.WATERFALL
            ambient += AmbientDetail.WATER_RIPPLES
        }
        if ("সেতু" in lower || "ব্রিজ" in lower || "সাঁকো" in lower) {
            elements += BackdropElement.BRIDGE_ARCH
            ambient += AmbientDetail.WATER_RIPPLES
        }
        if ("তাঁবু" in lower || "ক্যাম্প" in lower || "ইগলু" in lower) elements += BackdropElement.TENT_CAMP
        if ("আগুন" in lower || "ক্যাম্পফায়ার" in lower || "মশাল" in lower) {
            elements += BackdropElement.CAMPFIRE
            ambient += AmbientDetail.FLICKERING_FIRE
        }
        if ("গুহা" in lower) elements += BackdropElement.CAVE_ROCKS
        if ("শহর" in lower || "দালান" in lower || "অট্টালিকা" in lower) elements += BackdropElement.CITY_SKYLINE
        if ("গ্রাম" in lower || "কুঁড়েঘর" in lower || "বাড়ি" in lower) elements += BackdropElement.VILLAGE_HUTS
        if ("পাইন" in lower || "জঙ্গল" in lower || "বন" in lower) elements += BackdropElement.PINE_FOREST
        else if ("গাছ" in lower || "বাগান" in lower || "দ্বীপ" in lower) elements += BackdropElement.LUSH_TREES
        if ("নারকেল" in lower || "তাল" in lower || "খেজুর" in lower || "দ্বীপ" in lower) elements += BackdropElement.PALM_TREES
        if ("হারিকেন" in lower || "লণ্ঠন" in lower || "বাতি" in lower) elements += BackdropElement.LANTERNS

        if (elements.isEmpty()) {
            elements += BackdropElement.ROLLING_HILLS
            elements += BackdropElement.LUSH_TREES
            if ("শহর" in lower) elements += BackdropElement.CITY_SKYLINE
        }

        val hasWater = "নদী" in lower || "সমুদ্র" in lower || "সাগর" in lower || "পুকুর" in lower || "ঝিল" in lower || "সেতু" in lower || "দ্বীপ" in lower
        val isSnow = "বরফ" in lower || "তুষার" in lower || "হিমালয়" in lower
        val isCave = "গুহা" in lower

        val terrain = when {
            isSnow -> TerrainType.SNOW_FIELD
            hasWater && ("সেতু" in lower || "ঘাট" in lower || "তীর" in lower) -> TerrainType.RIVER_BANK
            hasWater -> TerrainType.OCEAN_WATER
            "রাস্তা" in lower || "সড়ক" in lower -> TerrainType.ROAD_ASPHALT
            isCave -> TerrainType.MOON_CRATERS
            else -> TerrainType.DIRT_PATH
        }

        val celestial = when {
            isCave -> CelestialType.NONE
            isNight && "অর্ধচাঁদ" in lower -> CelestialType.CRESCENT_MOON
            isNight -> CelestialType.FULL_MOON
            isSunset -> CelestialType.GOLDEN_SUNSET
            else -> CelestialType.SUN
        }

        if (isNight && !isCave) ambient += AmbientDetail.TWINKLING_STARS
        if (isNight && !isSnow) ambient += AmbientDetail.GLOWING_FIREFLIES
        if (!isNight && !isCave) ambient += AmbientDetail.DRIFTING_CLOUDS

        val (skyTop, skyBot) = extractCustomSkyColors(lower, isNight, isSunset, isSnow, isCave)
        val (ground, groundAcc) = extractCustomGroundColors(lower, isSnow, isNight, hasWater, isCave)

        val themeLabel = when {
            "ঝরনা" in lower -> "পাহাড়ি ঝরনা ও প্রান্তর"
            "সেতু" in lower || "ব্রিজ" in lower -> if (isNight) "রাতের সেতু ও নদী" else "সেতু ও নদীর দৃশ্য"
            "তাঁবু" in lower || "ক্যাম্প" in lower -> "পাহাড়ে ক্যাম্পিং ও আগুন"
            "গুহা" in lower -> "রহস্যময় পাহাড়ি গুহা"
            "দ্বীপ" in lower -> "সাগরের সবুজ দ্বীপ"
            isSnow -> "বরফের পাহাড় ও তুষার"
            else -> "AI অটো নির্মিত দৃশ্য"
        }

        return ProceduralSceneSpec(
            themeLabel = themeLabel,
            sourcePrompt = raw,
            skyTopHex = skyTop,
            skyHorizonHex = skyBot,
            groundHex = ground,
            groundAccentHex = groundAcc,
            celestial = celestial,
            terrain = terrain,
            backdropElements = elements.distinct(),
            ambientDetails = ambient.distinct()
        )
    }

    private fun extractCustomSkyColors(
        lower: String,
        isNight: Boolean,
        isSunset: Boolean,
        isSnow: Boolean,
        isCave: Boolean
    ): Pair<Long, Long> {
        if (isCave) return 0xFF111827L to 0xFF1F2937L
        return when {
            "বেগুনি আকাশ" in lower || "বেগুনি সন্ধ্যা" in lower -> 0xFF4C1D95L to 0xFFC084FCL
            "গোলাপি আকাশ" in lower || "গোলাপী আকাশ" in lower -> 0xFF9D174DL to 0xFFF9A8D4L
            "লাল আকাশ" in lower -> 0xFF991B1BL to 0xFFFCA5A5L
            "সবুজ আকাশ" in lower -> 0xFF065F46L to 0xFF6EE7B7L
            isNight -> 0xFF0B132BL to 0xFF1E3A5FL
            isSunset -> 0xFFC2410CL to 0xFFFDE047L
            isSnow -> 0xFF47769EL to 0xFFDCEBF7L
            else -> 0xFF2563EBL to 0xFFBAE6FDL
        }
    }

    private fun extractCustomGroundColors(
        lower: String,
        isSnow: Boolean,
        isNight: Boolean,
        hasWater: Boolean,
        isCave: Boolean
    ): Pair<Long, Long> = when {
        isCave -> 0xFF374151L to 0xFF1F2937L
        isSnow -> 0xFFE2E8F0L to 0xFF94A3B8L
        hasWater -> 0xFF0284C7L to 0xFF166534L
        "লাল মাটি" in lower -> 0xFFB45309L to 0xFF78350FL
        "বালু" in lower -> 0xFFE5C17AL to 0xFFB45309L
        isNight -> 0xFF1E3A2FL to 0xFF0F241CL
        else -> 0xFF4D9F50L to 0xFF2E6F36L
    }
}
