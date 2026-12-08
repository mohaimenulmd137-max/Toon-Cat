package com.example.engine

import com.example.domain.model.AnimationProject
import com.example.domain.model.AudioClip
import com.example.domain.model.AudioSourceType
import com.example.domain.model.AudioTrackType
import com.example.domain.model.CameraAnglePreset
import com.example.domain.model.CameraCutClip
import com.example.domain.model.CameraMotionType
import com.example.domain.model.CameraNode
import com.example.domain.model.CartoonCharacter
import com.example.domain.model.FaceClip
import com.example.domain.model.FacialExpression
import com.example.domain.model.LightingMood
import com.example.domain.model.MotionClip
import com.example.domain.model.MotionPreset
import com.example.domain.model.PropType
import com.example.domain.model.SceneBackground
import com.example.domain.model.SceneCharacterInstance
import com.example.domain.model.SceneProp
import com.example.domain.model.StudioScene
import com.example.domain.model.VoiceCharacterType
import com.example.domain.model.VoiceEmotion
import com.example.domain.model.WeatherType
import java.util.UUID

data class ReadyStoryTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val badgeText: String,
    val starterScript: String,
    val scenesBuilder: (Map<String, CartoonCharacter>) -> List<StudioScene>
) {
    fun toAnimationProject(characters: List<CartoonCharacter>, fps: Int = 24): AnimationProject {
        val map = characters.associateBy { it.id }
        val builtScenes = scenesBuilder(map)
        return AnimationProject(
            id = UUID.randomUUID().toString(),
            name = title,
            description = subtitle,
            fps = fps,
            scenes = builtScenes
        )
    }
}

data class ParsedDialogueLine(
    val characterInstanceId: String,
    val characterName: String,
    val text: String,
    val voiceCharacter: VoiceCharacterType,
    val voiceEmotion: VoiceEmotion,
    val startMs: Long,
    val endMs: Long
)

object EasyStoryScriptParser {

    fun parseScriptLines(
        scriptText: String,
        characters: List<SceneCharacterInstance>,
        characterLibrary: Map<String, CartoonCharacter> = emptyMap(),
        startOffsetMs: Long = 600L
    ): List<ParsedDialogueLine> {
        if (characters.isEmpty()) return emptyList()
        val rawLines = scriptText
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (rawLines.isEmpty()) return emptyList()

        val result = mutableListOf<ParsedDialogueLine>()
        var cursorMs = startOffsetMs.coerceAtLeast(0L)

        rawLines.forEachIndexed { idx, raw ->
            val colonIdx = raw.indexOfAny(charArrayOf(':', 'ঃ', '-', '—'))
            val matchedChar: SceneCharacterInstance
            val dialogueBody: String
            if (colonIdx in 1..28) {
                val speakerToken = raw.substring(0, colonIdx).trim().lowercase()
                val rest = raw.substring(colonIdx + 1).trim()
                val found = characters.firstOrNull { ch ->
                    val short = ch.name.substringBefore(" (").trim().lowercase()
                    short == speakerToken ||
                        short.contains(speakerToken) ||
                        speakerToken.contains(short.substringBefore(" "))
                }
                if (found != null && rest.isNotEmpty()) {
                    matchedChar = found
                    dialogueBody = rest
                } else {
                    matchedChar = characters[idx % characters.size]
                    dialogueBody = raw
                }
            } else {
                matchedChar = characters[idx % characters.size]
                dialogueBody = raw
            }

            val voiceChar = inferVoiceType(matchedChar, characterLibrary[matchedChar.characterId])
            val emotion = inferEmotion(dialogueBody)
            val estDur = (dialogueBody.length * 88L).coerceIn(1600L, 6500L)
            result.add(
                ParsedDialogueLine(
                    characterInstanceId = matchedChar.id,
                    characterName = matchedChar.name,
                    text = dialogueBody,
                    voiceCharacter = voiceChar,
                    voiceEmotion = emotion,
                    startMs = cursorMs,
                    endMs = cursorMs + estDur
                )
            )
            cursorMs += estDur + 350L
        }
        return result
    }

    fun inferVoiceType(
        inst: SceneCharacterInstance,
        charModel: CartoonCharacter?
    ): VoiceCharacterType {
        val n = (charModel?.name ?: inst.name).lowercase()
        return when {
            "দাদু" in n || "dada" in n || "চাচা" in n -> VoiceCharacterType.ELDER
            "দাদি" in n || "মা" in n || "মায়া" in n || "সারা" in n || "আমেনা" in n || "নাদিয়া" in n || "রিনা" in n ->
                VoiceCharacterType.FEMALE_ADULT
            "তুলি" in n || "ছাত্রী" in n -> VoiceCharacterType.CHILD_GIRL
            "পিপ" in n || "রফিক" in n || "ছাত্র" in n || "ছেলে" in n -> VoiceCharacterType.CHILD_BOY
            else -> VoiceCharacterType.MALE_ADULT
        }
    }

    fun inferEmotion(text: String): VoiceEmotion {
        val lower = text.lowercase()
        return when {
            "হাহা" in lower || "মজা" in lower || "খুশি" in lower || "দারুণ" in lower || "হাস" in lower -> VoiceEmotion.HAPPY
            "অবাক" in lower || "সত্যি!" in lower || "কী!" in lower || "!" in lower && "?" in lower -> VoiceEmotion.SURPRISED
            "রাগ" in lower || "থামো" in lower || "কেন করলে" in lower -> VoiceEmotion.ANGRY
            "দুঃখ" in lower || "কষ্ট" in lower || "মন খারাপ" in lower || "কান্না" in lower -> VoiceEmotion.SAD
            "ভয়" in lower || "সাবধান" in lower || "বাঁচাও" in lower -> VoiceEmotion.SCARED
            "তাড়াতাড়ি" in lower || "চলো" in lower || "দ্রুত" in lower -> VoiceEmotion.EXCITED
            else -> VoiceEmotion.NORMAL
        }
    }

    fun formatSceneScript(scene: StudioScene): String {
        val charMap = scene.characters.associateBy { it.id }
        val lines = scene.audioClips
            .filter { (it.trackType == AudioTrackType.DIALOGUE || it.trackType == AudioTrackType.VOICE) && it.dialogueText.isNotBlank() }
            .sortedBy { it.startTimeMs }
            .mapNotNull { clip ->
                val speaker = clip.characterInstanceId?.let { charMap[it]?.name } ?: return@mapNotNull null
                "$speaker: ${clip.dialogueText}"
            }
        return if (lines.isNotEmpty()) {
            lines.joinToString("\n")
        } else {
            val c1 = scene.characters.getOrNull(0)?.name ?: "চরিত্র ১"
            val c2 = scene.characters.getOrNull(1)?.name ?: c1
            "$c1: কেমন আছো? আজকের গল্প শুরু করি!\n$c2: হ্যাঁ, দারুণ মজার সিনেমা হবে!"
        }
    }
}

object StoryTemplateCatalog {

    val templates: List<ReadyStoryTemplate> = listOf(
        ReadyStoryTemplate(
            id = "tpl_karim_bazar_30s",
            title = "করিম মিয়ার বাজার যাত্রা (৩০ সে.)",
            subtitle = "৪ দৃশ্য • বাড়ি থেকে প্যাকেট নিয়ে পথে সালাম ও দাঁড়িপাল্লায় মেপে সবজি কেনা",
            category = "দৈনন্দিন জীবন",
            badgeText = "০:৩০ • ৪ দৃশ্য",
            starterScript = "করিম মিয়া বাড়ি থেকে বের হয়ে স্ত্রীর হাত থেকে প্যাকেট নিল, পথে সালাম-কথা বলে বাজারে দাঁড়িপাল্লায় মেপে ব্যাগে সবজি ভরে টাকা দিয়ে বাড়ি ফিরল।",
            scenesBuilder = { buildKarimBazarThirtySecondScenes() }
        ),
        ReadyStoryTemplate(
            id = "tpl_bele_fish_market",
            title = "জাল ফেলে বেলে মাছ ধরা ও বিক্রি",
            subtitle = "৩ দৃশ্য • নদীতে জাল ফেলে মাছ ধরা, বাড়িতে আনা ও বাজারে মেপে বিক্রি",
            category = "দৈনন্দিন জীবন",
            badgeText = "৩ দৃশ্য • মাছ ধরা",
            starterScript = "রহিম চাচা নদীর ঘাটে জাল ফেলে বেলে মাছ ধরলো, ঝুড়িতে করে বাড়ি এনে বাজারে দাঁড়িপাল্লায় মেপে বিক্রি করলো।",
            scenesBuilder = { buildBeleFishStoryScenes() }
        ),
        ReadyStoryTemplate(
            id = "tpl_school_tea_stall",
            title = "স্কুলে পাঠদান ও চায়ের দোকানে আড্ডা",
            subtitle = "২ দৃশ্য • শাড়ি পরা শিক্ষিকা বেঞ্চে বসা ছাত্রদের পড়াচ্ছেন ও চায়ের দোকানে চা বানানো",
            category = "দৈনন্দিন জীবন",
            badgeText = "২ দৃশ্য • স্কুল+চা",
            starterScript = "ক্লাসরুমে শিক্ষিকা ব্ল্যাকবোর্ডে পড়াচ্ছেন ও ছাত্ররা হাত তুলে উত্তর দিচ্ছে, এরপর চায়ের দোকানে আড্ডা ও চা পরিবেশন।",
            scenesBuilder = { buildSchoolAndTeaStallScenes() }
        ),
        ReadyStoryTemplate(
            id = "tpl_parcel_mission_5min",
            title = "রেলস্টেশনের পার্সেল মিশন (৫ মিনিট)",
            subtitle = "৫ দৃশ্য • ৩০০ সেকেন্ডের পূর্ণ অ্যাকশন মুভি (ভয়েস ছাড়া ভিজুয়াল)",
            category = "অ্যাকশন মুভি",
            badgeText = "৫:০০ • ৫ দৃশ্য",
            starterScript = "১ম মিনিট: শান্ত সকাল ও পার্সেল ছিনতাই • ২য় মিনিট: বাজার ও ছাদের দৌড় • ৩য় মিনিট: নির্মাণাধীন ভবন • ৪র্থ মিনিট: ট্রাক ও বাইক ধাওয়া • ৫ম মিনিট: রেলস্টেশনে শেষ মুহূর্ত!",
            scenesBuilder = {
                buildParcelMissionFiveMinuteScenes()
            }
        ),
        ReadyStoryTemplate(
            id = "tpl_tea_stall",
            title = "চায়ের দোকানের মজার আড্ডা",
            subtitle = "২ দৃশ্য • গ্রামের টং দোকান ও বাড়ির উঠানে চা-আড্ডা",
            category = "বাংলাদেশ",
            badgeText = "২ দৃশ্য • সহজ",
            starterScript = "রহিম চাচা ও মামুন ভাইয়ের চায়ের দোকানে নীরব ভিজুয়াল আড্ডা ও হাসি-খুশি অঙ্গভঙ্গি।",
            scenesBuilder = {
                val rahim1 = SceneCharacterInstance("t_tea_rahim1", "char_farmer_rahim", "রহিম চাচা", x = 0.30f, y = 0.77f, facingRight = true, zOrder = 2)
                val mamun1 = SceneCharacterInstance("t_tea_mamun1", "char_tea_mamun", "মামুন ভাই", x = 0.68f, y = 0.77f, facingRight = false, zOrder = 3)

                val scene1 = StudioScene(
                    id = UUID.randomUUID().toString(),
                    name = "দৃশ্য ১: চায়ের দোকানে দেখা",
                    background = SceneBackground.BD_TEA_STALL,
                    lighting = LightingMood.DAYLIGHT,
                    durationMs = 7500L,
                    characters = listOf(rahim1, mamun1),
                    props = listOf(
                        SceneProp(UUID.randomUUID().toString(), PropType.TEA_CUP, "চায়ের কাপ", x = 0.60f, y = 0.62f, attachedCharacterId = mamun1.id, zOrder = 4)
                    ),
                    motionClips = listOf(
                        MotionClip(UUID.randomUUID().toString(), rahim1.id, MotionPreset.WALK, 0L, 1800L),
                        MotionClip(UUID.randomUUID().toString(), rahim1.id, MotionPreset.TALK_SILENT, 1800L, 4200L),
                        MotionClip(UUID.randomUUID().toString(), mamun1.id, MotionPreset.DRINK, 4200L, 7000L)
                    ),
                    faceClips = listOf(
                        FaceClip(UUID.randomUUID().toString(), rahim1.id, FacialExpression.SMILE, startTimeMs = 0L, endTimeMs = 7500L),
                        FaceClip(UUID.randomUUID().toString(), mamun1.id, FacialExpression.LAUGH, startTimeMs = 0L, endTimeMs = 7500L)
                    ),
                    audioClips = listOf(
                        sfxClip("footstep_concrete", "হাঁটার শব্দ", 0L, 1800L),
                        musicClip("music_happy", "গ্রামের মিষ্টি সুর")
                    ),
                    cameras = defaultThreeCameras(rahim1, mamun1)
                ).let { AutomationEngine.generateAutoCameraCuts(it) }

                val rahim2 = SceneCharacterInstance("t_tea_rahim2", "char_farmer_rahim", "রহিম চাচা", x = 0.36f, y = 0.77f, facingRight = true, zOrder = 2)
                val nadia2 = SceneCharacterInstance("t_tea_nadia2", "char_nadia", "আমেনা", x = 0.66f, y = 0.77f, facingRight = false, zOrder = 3)

                val scene2 = StudioScene(
                    id = UUID.randomUUID().toString(),
                    name = "দৃশ্য ২: বাড়ির উঠানে গল্প",
                    background = SceneBackground.BD_VILLAGE_HOME,
                    lighting = LightingMood.GOLDEN_HOUR,
                    durationMs = 6800L,
                    characters = listOf(rahim2, nadia2),
                    motionClips = listOf(
                        MotionClip(UUID.randomUUID().toString(), nadia2.id, MotionPreset.WAVE, 0L, 1600L),
                        MotionClip(UUID.randomUUID().toString(), nadia2.id, MotionPreset.TALK_SILENT, 1600L, 3800L),
                        MotionClip(UUID.randomUUID().toString(), rahim2.id, MotionPreset.TALK_SILENT, 3800L, 6500L)
                    ),
                    faceClips = listOf(
                        FaceClip(UUID.randomUUID().toString(), rahim2.id, FacialExpression.SMILE, startTimeMs = 0L, endTimeMs = 6800L),
                        FaceClip(UUID.randomUUID().toString(), nadia2.id, FacialExpression.SMILE, startTimeMs = 0L, endTimeMs = 6800L)
                    ),
                    audioClips = listOf(
                        musicClip("music_happy", "সন্ধ্যা সুর")
                    ),
                    cameras = defaultThreeCameras(rahim2, nadia2)
                ).let { AutomationEngine.generateAutoCameraCuts(it) }

                listOf(scene1, scene2)
            }
        ),
        ReadyStoryTemplate(
            id = "tpl_mom_son",
            title = "মা ও ছেলের ভালোবাসার গল্প",
            subtitle = "২ দৃশ্য • স্কুল থেকে ফিরে মায়ের হাতে খাবার খাওয়া",
            category = "পরিবার",
            badgeText = "২ দৃশ্য • জনপ্রিয়",
            starterScript = "স্কুল থেকে ফিরে রফিকের সাথে মায়ের আনন্দের অঙ্গভঙ্গি ও খাবার টেবিলের দৃশ্য।",
            scenesBuilder = {
                val mom1 = SceneCharacterInstance("t_mom1", "char_nadia", "নাদিয়া (মা)", x = 0.66f, y = 0.77f, facingRight = false, zOrder = 2)
                val son1 = SceneCharacterInstance("t_son1", "char_student_rafiq", "রফিক", x = 0.30f, y = 0.77f, facingRight = true, zOrder = 3)

                val scene1 = StudioScene(
                    id = UUID.randomUUID().toString(),
                    name = "দৃশ্য ১: স্কুল থেকে ফেরা",
                    background = SceneBackground.BD_VILLAGE_HOME,
                    durationMs = 6500L,
                    characters = listOf(son1, mom1),
                    motionClips = listOf(
                        MotionClip(UUID.randomUUID().toString(), son1.id, MotionPreset.WALK, 0L, 1800L),
                        MotionClip(UUID.randomUUID().toString(), mom1.id, MotionPreset.WAVE, 400L, 2000L),
                        MotionClip(UUID.randomUUID().toString(), mom1.id, MotionPreset.TALK_SILENT, 2000L, 4200L),
                        MotionClip(UUID.randomUUID().toString(), son1.id, MotionPreset.EMOTION_HAPPY, 4200L, 6200L)
                    ),
                    faceClips = listOf(
                        FaceClip(UUID.randomUUID().toString(), mom1.id, FacialExpression.SMILE, startTimeMs = 0L, endTimeMs = 6500L),
                        FaceClip(UUID.randomUUID().toString(), son1.id, FacialExpression.LAUGH, startTimeMs = 0L, endTimeMs = 6500L)
                    ),
                    audioClips = listOf(
                        musicClip("music_happy", "ঘরোয়া সুর")
                    ),
                    cameras = defaultThreeCameras(son1, mom1)
                ).let { AutomationEngine.generateAutoCameraCuts(it) }

                val mom2 = SceneCharacterInstance("t_mom2", "char_nadia", "নাদিয়া (মা)", x = 0.68f, y = 0.77f, facingRight = false, zOrder = 2)
                val son2 = SceneCharacterInstance("t_son2", "char_student_rafiq", "রফিক", x = 0.34f, y = 0.77f, facingRight = true, zOrder = 3)

                val scene2 = StudioScene(
                    id = UUID.randomUUID().toString(),
                    name = "দৃশ্য ২: খাবার টেবিলে",
                    background = SceneBackground.BD_DINING,
                    durationMs = 6800L,
                    characters = listOf(son2, mom2),
                    props = listOf(
                        SceneProp(UUID.randomUUID().toString(), PropType.RICE_PLATE, "ভাতের থালা", x = 0.39f, y = 0.62f, attachedCharacterId = son2.id, zOrder = 4)
                    ),
                    motionClips = listOf(
                        MotionClip(UUID.randomUUID().toString(), mom2.id, MotionPreset.TALK_SILENT, 600L, 3200L),
                        MotionClip(UUID.randomUUID().toString(), son2.id, MotionPreset.EAT, 3400L, 6400L)
                    ),
                    faceClips = listOf(
                        FaceClip(UUID.randomUUID().toString(), mom2.id, FacialExpression.SMILE, startTimeMs = 0L, endTimeMs = 6800L),
                        FaceClip(UUID.randomUUID().toString(), son2.id, FacialExpression.SMILE, startTimeMs = 0L, endTimeMs = 6800L)
                    ),
                    audioClips = listOf(
                        sfxClip("everyday_eat", "খাওয়ার শব্দ", 3500L, 1800L),
                        musicClip("music_happy", "মিষ্টি সুর")
                    ),
                    cameras = defaultThreeCameras(son2, mom2)
                ).let { AutomationEngine.generateAutoCameraCuts(it) }

                listOf(scene1, scene2)
            }
        ),
        ReadyStoryTemplate(
            id = "tpl_rickshaw_dhaka",
            title = "ঢাকার রাস্তায় রিকশা ও শহরের গল্প",
            subtitle = "২ দৃশ্য • রিকশায় শহর ঘোরা ও পার্কে গল্প",
            category = "শহর",
            badgeText = "২ দৃশ্য • রিকশা",
            starterScript = "রিকশাচালক করিম ভাই ও লিওর শহর ঘোরার ভিজুয়াল দৃশ্য।",
            scenesBuilder = {
                val karim = SceneCharacterInstance("t_rick_karim", "char_rickshaw_karim", "করিম ভাই", x = 0.25f, y = 0.77f, facingRight = true, zOrder = 2)
                val leo = SceneCharacterInstance("t_rick_leo", "char_leo", "লিও", x = 0.74f, y = 0.77f, facingRight = false, zOrder = 3)

                val scene1 = StudioScene(
                    id = UUID.randomUUID().toString(),
                    name = "দৃশ্য ১: ঢাকার রাস্তায় রিকশা",
                    background = SceneBackground.BD_CITY_STREET,
                    durationMs = 7000L,
                    characters = listOf(karim, leo),
                    props = listOf(
                        SceneProp(UUID.randomUUID().toString(), PropType.RICKSHAW, "রিকশা", x = 0.25f, y = 0.78f, attachedCharacterId = karim.id, attachJoint = com.example.domain.model.RigJoint.HIP, zOrder = 1)
                    ),
                    motionClips = listOf(
                        MotionClip(UUID.randomUUID().toString(), karim.id, MotionPreset.RIDE_RICKSHAW, 0L, 4200L),
                        MotionClip(UUID.randomUUID().toString(), leo.id, MotionPreset.WAVE, 500L, 2400L),
                        MotionClip(UUID.randomUUID().toString(), leo.id, MotionPreset.TALK_SILENT, 2600L, 5200L)
                    ),
                    audioClips = listOf(
                        musicClip("music_comedy", "শহরের তালে")
                    ),
                    cameras = defaultThreeCameras(karim, leo)
                ).let { AutomationEngine.generateAutoCameraCuts(it) }

                val leo2 = SceneCharacterInstance("t_park_leo2", "char_leo", "লিও", x = 0.35f, y = 0.77f, facingRight = true, zOrder = 2)
                val maya2 = SceneCharacterInstance("t_park_maya2", "char_maya", "মায়া", x = 0.67f, y = 0.77f, facingRight = false, zOrder = 3)
                val scene2 = StudioScene(
                    id = UUID.randomUUID().toString(),
                    name = "দৃশ্য ২: পার্কে বন্ধুর সাথে দেখা",
                    background = SceneBackground.PARK,
                    durationMs = 6000L,
                    characters = listOf(leo2, maya2),
                    motionClips = listOf(
                        MotionClip(UUID.randomUUID().toString(), leo2.id, MotionPreset.TALK_SILENT, 600L, 2600L),
                        MotionClip(UUID.randomUUID().toString(), maya2.id, MotionPreset.CLAP, 2600L, 4800L)
                    ),
                    audioClips = listOf(
                        musicClip("music_happy", "পার্কে সুর")
                    ),
                    cameras = defaultThreeCameras(leo2, maya2)
                ).let { AutomationEngine.generateAutoCameraCuts(it) }

                listOf(scene1, scene2)
            }
        ),
        ReadyStoryTemplate(
            id = "tpl_school_friends",
            title = "স্কুল মাঠের বন্ধুত্ব",
            subtitle = "১ দৃশ্য • রফিক ও তুলির মজার গল্প ও পড়াশোনা",
            category = "শিক্ষা ও মজা",
            badgeText = "১ দৃশ্য • মজার",
            starterScript = "স্কুল মাঠে রফিক ও তুলির খুশিতে লাফানো ও হাততালির দৃশ্য।",
            scenesBuilder = {
                val rafiq = SceneCharacterInstance("t_sch_r", "char_student_rafiq", "রফিক", x = 0.32f, y = 0.77f, facingRight = true, zOrder = 2)
                val tuli = SceneCharacterInstance("t_sch_t", "char_student_tuli", "তুলি", x = 0.68f, y = 0.77f, facingRight = false, zOrder = 3)
                val scene = StudioScene(
                    id = UUID.randomUUID().toString(),
                    name = "দৃশ্য ১: স্কুল মাঠে বন্ধুদের আড্ডা",
                    background = SceneBackground.BD_SCHOOL,
                    durationMs = 6800L,
                    characters = listOf(rafiq, tuli),
                    motionClips = listOf(
                        MotionClip(UUID.randomUUID().toString(), tuli.id, MotionPreset.EMOTION_HAPPY, 400L, 2200L),
                        MotionClip(UUID.randomUUID().toString(), tuli.id, MotionPreset.TALK_SILENT, 2200L, 3600L),
                        MotionClip(UUID.randomUUID().toString(), rafiq.id, MotionPreset.CLAP, 3600L, 5800L)
                    ),
                    faceClips = listOf(
                        FaceClip(UUID.randomUUID().toString(), tuli.id, FacialExpression.LAUGH, startTimeMs = 0L, endTimeMs = 6800L),
                        FaceClip(UUID.randomUUID().toString(), rafiq.id, FacialExpression.SMILE, startTimeMs = 0L, endTimeMs = 6800L)
                    ),
                    audioClips = listOf(
                        musicClip("music_happy", "স্কুল আনন্দ সুর")
                    ),
                    cameras = defaultThreeCameras(rafiq, tuli)
                ).let { AutomationEngine.generateAutoCameraCuts(it) }
                listOf(scene)
            }
        ),
        ReadyStoryTemplate(
            id = "tpl_river_story",
            title = "নদীর ঘাটে বিকেলের গল্প",
            subtitle = "১ দৃশ্য • দাদুর কাছে নাতনির মজার রূপকথার গল্প শোনা",
            category = "গল্প ও প্রকৃতি",
            badgeText = "১ দৃশ্য • বিকেল",
            starterScript = "নদীর ঘাটে সোনালি বিকেলে দাদু ও তুলির নীরব গল্প বলার দৃশ্য।",
            scenesBuilder = {
                val dada = SceneCharacterInstance("t_riv_dada", "char_dada", "হাজী দাদু", x = 0.34f, y = 0.77f, facingRight = true, zOrder = 2)
                val tuli = SceneCharacterInstance("t_riv_tuli", "char_student_tuli", "তুলি", x = 0.66f, y = 0.77f, facingRight = false, zOrder = 3)
                val scene = StudioScene(
                    id = UUID.randomUUID().toString(),
                    name = "দৃশ্য ১: নদীর ঘাটে গল্প",
                    background = SceneBackground.BD_RIVER_BOAT,
                    lighting = LightingMood.GOLDEN_HOUR,
                    weather = WeatherType.LEAVES,
                    durationMs = 7200L,
                    characters = listOf(dada, tuli),
                    motionClips = listOf(
                        MotionClip(UUID.randomUUID().toString(), tuli.id, MotionPreset.TALK_SILENT, 600L, 3000L),
                        MotionClip(UUID.randomUUID().toString(), dada.id, MotionPreset.TALK_SILENT, 3200L, 6800L)
                    ),
                    faceClips = listOf(
                        FaceClip(UUID.randomUUID().toString(), dada.id, FacialExpression.SMILE, startTimeMs = 0L, endTimeMs = 7200L),
                        FaceClip(UUID.randomUUID().toString(), tuli.id, FacialExpression.SURPRISED, startTimeMs = 3400L, endTimeMs = 7200L)
                    ),
                    audioClips = listOf(
                        musicClip("music_sad", "নদীর শান্ত সুর")
                    ),
                    cameras = defaultThreeCameras(dada, tuli)
                ).let { AutomationEngine.generateAutoCameraCuts(it) }
                listOf(scene)
            }
        ),
        ReadyStoryTemplate(
            id = "tpl_phone_comedy",
            title = "ফোনে অবাক করা খবর!",
            subtitle = "১ দৃশ্য • মোবাইলে জরুরি কল ও মজার প্রতিক্রিয়া",
            category = "কমেডি",
            badgeText = "১ দৃশ্য • কল",
            starterScript = "মোবাইলে জরুরি কল শুনে মায়া ও লিওর অবাক হওয়ার মজার দৃশ্য।",
            scenesBuilder = {
                val maya = SceneCharacterInstance("t_ph_maya", "char_maya", "মায়া", x = 0.30f, y = 0.77f, facingRight = true, zOrder = 2)
                val leo = SceneCharacterInstance("t_ph_leo", "char_leo", "লিও", x = 0.68f, y = 0.77f, facingRight = false, zOrder = 3)
                val scene = StudioScene(
                    id = UUID.randomUUID().toString(),
                    name = "দৃশ্য ১: সারপ্রাইজ ফোন কল",
                    background = SceneBackground.LIVING_ROOM,
                    durationMs = 6800L,
                    characters = listOf(maya, leo),
                    props = listOf(
                        SceneProp(UUID.randomUUID().toString(), PropType.PHONE, "স্মার্টফোন", x = 0.35f, y = 0.50f, attachedCharacterId = maya.id, zOrder = 4),
                        SceneProp(UUID.randomUUID().toString(), PropType.PHONE, "মোবাইল ফোন", x = 0.63f, y = 0.50f, attachedCharacterId = leo.id, zOrder = 4)
                    ),
                    motionClips = listOf(
                        MotionClip(UUID.randomUUID().toString(), maya.id, MotionPreset.TALK_ON_PHONE, 0L, 3200L),
                        MotionClip(UUID.randomUUID().toString(), leo.id, MotionPreset.TALK_ON_PHONE, 2600L, 5400L),
                        MotionClip(UUID.randomUUID().toString(), leo.id, MotionPreset.EMOTION_SURPRISED, 5400L, 6700L)
                    ),
                    faceClips = listOf(
                        FaceClip(UUID.randomUUID().toString(), maya.id, FacialExpression.LAUGH, startTimeMs = 0L, endTimeMs = 6800L),
                        FaceClip(UUID.randomUUID().toString(), leo.id, FacialExpression.SURPRISED, startTimeMs = 2800L, endTimeMs = 6800L)
                    ),
                    audioClips = listOf(
                        musicClip("music_comedy", "কমেডি থিম")
                    ),
                    cameras = defaultThreeCameras(maya, leo)
                ).let { AutomationEngine.generateAutoCameraCuts(it) }
                listOf(scene)
            }
        )
    )

    private fun buildParcelMissionFiveMinuteScenes(): List<StudioScene> {
        // Scene 1 (0:00 - 1:00 = 60,000 ms): শান্ত সকাল ও হঠাৎ ছোঁ মেরে নেওয়া
        val s1Arif = SceneCharacterInstance("pm_s1_arif", "char_arif_courier", "আরিফ", x = 0.16f, y = 0.77f, facingRight = true, zOrder = 3)
        val s1Masud = SceneCharacterInstance("pm_s1_masud", "char_masud", "মাসুদ ভাই", x = 0.50f, y = 0.77f, facingRight = false, zOrder = 2)
        val s1Coat1 = SceneCharacterInstance("pm_s1_coat1", "char_blackcoat_1", "কালো কোট নেতা", x = 0.78f, y = 0.77f, facingRight = false, zOrder = 4)
        val s1Coat2 = SceneCharacterInstance("pm_s1_coat2", "char_blackcoat_2", "কালো কোট সঙ্গী", x = 0.86f, y = 0.77f, facingRight = false, zOrder = 4)
        val scene1 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "১ম মিনিট: শান্ত সকাল ও পার্সেল ছিনতাই (০:০০–১:০০)",
            background = SceneBackground.BD_TEA_STALL,
            lighting = LightingMood.OVERCAST,
            durationMs = 60_000L,
            characters = listOf(s1Arif, s1Masud, s1Coat1, s1Coat2),
            props = listOf(
                SceneProp(UUID.randomUUID().toString(), PropType.BICYCLE, "সাইকেল", x = 0.16f, y = 0.78f, attachedCharacterId = s1Arif.id, attachJoint = com.example.domain.model.RigJoint.HIP, startTimeMs = 0L, endTimeMs = 24_000L, zOrder = 1),
                SceneProp(UUID.randomUUID().toString(), PropType.PARCEL, "জরুরি পার্সেল", x = 0.50f, y = 0.62f, attachedCharacterId = s1Masud.id, startTimeMs = 0L, endTimeMs = 22_000L, zOrder = 5),
                SceneProp(UUID.randomUUID().toString(), PropType.PARCEL, "ছিনতাই করা পার্সেল", x = 0.78f, y = 0.62f, attachedCharacterId = s1Coat1.id, startTimeMs = 22_000L, endTimeMs = 60_000L, zOrder = 5),
                SceneProp(UUID.randomUUID().toString(), PropType.CRATE, "গলির ঝুড়ি", x = 0.66f, y = 0.79f, startTimeMs = 0L, endTimeMs = 60_000L, zOrder = 2)
            ),
            motionClips = listOf(
                MotionClip(UUID.randomUUID().toString(), s1Arif.id, MotionPreset.RIDE_BIKE, 0L, 14_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s1Masud.id, MotionPreset.TALK_SILENT, 12_000L, 21_000L),
                MotionClip(UUID.randomUUID().toString(), s1Arif.id, MotionPreset.TALK_SILENT, 14_000L, 21_000L),
                MotionClip(UUID.randomUUID().toString(), s1Coat1.id, MotionPreset.SNATCH, 21_000L, 25_000L, direction = -1),
                MotionClip(UUID.randomUUID().toString(), s1Coat2.id, MotionPreset.SPRINT, 23_000L, 42_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s1Coat1.id, MotionPreset.SPRINT, 25_000L, 44_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s1Masud.id, MotionPreset.EMOTION_SURPRISED, 22_000L, 30_000L),
                MotionClip(UUID.randomUUID().toString(), s1Arif.id, MotionPreset.RUN, 25_000L, 38_000L, direction = 1, autoFootsteps = true),
                MotionClip(UUID.randomUUID().toString(), s1Arif.id, MotionPreset.SLIDE, 38_000L, 46_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s1Arif.id, MotionPreset.JUMP, 46_000L, 52_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s1Arif.id, MotionPreset.SPRINT, 52_000L, 60_000L, direction = 1)
            ),
            faceClips = listOf(
                FaceClip(UUID.randomUUID().toString(), s1Arif.id, FacialExpression.SMILE, startTimeMs = 0L, endTimeMs = 21_000L),
                FaceClip(UUID.randomUUID().toString(), s1Arif.id, FacialExpression.SHOCKED, startTimeMs = 21_000L, endTimeMs = 30_000L),
                FaceClip(UUID.randomUUID().toString(), s1Arif.id, FacialExpression.ANGRY, startTimeMs = 30_000L, endTimeMs = 60_000L),
                FaceClip(UUID.randomUUID().toString(), s1Coat1.id, FacialExpression.ANGRY, startTimeMs = 0L, endTimeMs = 60_000L)
            ),
            audioClips = listOf(
                sfxClip("footstep_concrete", "দৌড় ও ধাওয়ার শব্দ", 25_000L, 4000L),
                musicClip("music_comedy", "সকালের তাড়া ও অ্যাকশন সুর")
            ),
            cameras = defaultThreeCameras(s1Arif, s1Coat1)
        ).let { AutomationEngine.generateAutoCameraCuts(it) }

        // Scene 2 (1:00 - 2:00 = 60,000 ms): বাজারের জঞ্জাল ও ছাদের দৌড়
        val s2Arif = SceneCharacterInstance("pm_s2_arif", "char_arif_courier", "আরিফ", x = 0.22f, y = 0.77f, facingRight = true, zOrder = 3)
        val s2Coat1 = SceneCharacterInstance("pm_s2_coat1", "char_blackcoat_1", "কালো কোট নেতা", x = 0.62f, y = 0.77f, facingRight = true, zOrder = 4)
        val s2Coat2 = SceneCharacterInstance("pm_s2_coat2", "char_blackcoat_2", "কালো কোট সঙ্গী", x = 0.74f, y = 0.77f, facingRight = true, zOrder = 4)
        val scene2 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "২য় মিনিট: বাজারের জঞ্জাল ও ছাদের দৌড় (১:০০–২:০০)",
            background = SceneBackground.MARKET,
            lighting = LightingMood.DAYLIGHT,
            durationMs = 60_000L,
            characters = listOf(s2Arif, s2Coat1, s2Coat2),
            props = listOf(
                SceneProp(UUID.randomUUID().toString(), PropType.CRATE, "সবজির ক্যারেট", x = 0.44f, y = 0.79f, zOrder = 2),
                SceneProp(UUID.randomUUID().toString(), PropType.CART, "ঠেলাগাড়ি", x = 0.56f, y = 0.78f, zOrder = 2),
                SceneProp(UUID.randomUUID().toString(), PropType.PARCEL, "পার্সেল বক্স", x = 0.64f, y = 0.62f, attachedCharacterId = s2Coat1.id, zOrder = 5),
                SceneProp(UUID.randomUUID().toString(), PropType.SCAFFOLD, "ছাদের রড", x = 0.80f, y = 0.54f, zOrder = 1)
            ),
            motionClips = listOf(
                MotionClip(UUID.randomUUID().toString(), s2Coat1.id, MotionPreset.RUN, 0L, 18_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s2Coat2.id, MotionPreset.PUSH, 8_000L, 16_000L, direction = -1),
                MotionClip(UUID.randomUUID().toString(), s2Arif.id, MotionPreset.SPRINT, 0L, 18_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s2Arif.id, MotionPreset.SOMERSAULT, 18_000L, 28_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s2Arif.id, MotionPreset.JUMP, 28_000L, 38_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s2Arif.id, MotionPreset.HANG_ROD, 38_000L, 52_000L),
                MotionClip(UUID.randomUUID().toString(), s2Coat1.id, MotionPreset.SPRINT, 30_000L, 58_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s2Arif.id, MotionPreset.JUMP, 52_000L, 60_000L, direction = 1)
            ),
            faceClips = listOf(
                FaceClip(UUID.randomUUID().toString(), s2Arif.id, FacialExpression.ANGRY, startTimeMs = 0L, endTimeMs = 38_000L),
                FaceClip(UUID.randomUUID().toString(), s2Arif.id, FacialExpression.SURPRISED, startTimeMs = 38_000L, endTimeMs = 60_000L)
            ),
            audioClips = listOf(
                sfxClip("footstep_wood", "ছাদের কাঠ ও লাফ", 18_000L, 4000L),
                musicClip("music_comedy", "বাজার ধাওয়ার তালে")
            ),
            cameras = defaultThreeCameras(s2Arif, s2Coat1)
        ).let { AutomationEngine.generateAutoCameraCuts(it) }

        // Scene 3 (2:00 - 3:00 = 60,000 ms): নির্মাণাধীন ভবনে সংঘাত
        val s3Arif = SceneCharacterInstance("pm_s3_arif", "char_arif_courier", "আরিফ", x = 0.28f, y = 0.77f, facingRight = true, zOrder = 3)
        val s3Coat1 = SceneCharacterInstance("pm_s3_coat1", "char_blackcoat_1", "কালো কোট নেতা", x = 0.64f, y = 0.77f, facingRight = false, zOrder = 4)
        val s3Coat2 = SceneCharacterInstance("pm_s3_coat2", "char_blackcoat_2", "কালো কোট সঙ্গী", x = 0.78f, y = 0.77f, facingRight = false, zOrder = 4)
        val scene3 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "৩য় মিনিট: নির্মাণাধীন ভবনে সংঘাত (২:০০–৩:০০)",
            background = SceneBackground.CONSTRUCTION_SITE,
            lighting = LightingMood.DAYLIGHT,
            durationMs = 60_000L,
            characters = listOf(s3Arif, s3Coat1, s3Coat2),
            props = listOf(
                SceneProp(UUID.randomUUID().toString(), PropType.SCAFFOLD, "বাঁশের মাচা", x = 0.48f, y = 0.72f, zOrder = 1),
                SceneProp(UUID.randomUUID().toString(), PropType.SANDBAG, "বালির বস্তা", x = 0.40f, y = 0.79f, zOrder = 2),
                SceneProp(UUID.randomUUID().toString(), PropType.PARCEL, "পার্সেল বক্স", x = 0.62f, y = 0.62f, attachedCharacterId = s3Coat1.id, startTimeMs = 0L, endTimeMs = 40_000L, zOrder = 5),
                SceneProp(UUID.randomUUID().toString(), PropType.PARCEL, "উদ্ধার করা পার্সেল", x = 0.34f, y = 0.62f, attachedCharacterId = s3Arif.id, startTimeMs = 40_000L, endTimeMs = 60_000L, zOrder = 5)
            ),
            motionClips = listOf(
                MotionClip(UUID.randomUUID().toString(), s3Arif.id, MotionPreset.ROLL_PUSH, 0L, 14_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s3Coat2.id, MotionPreset.FALL, 12_000L, 20_000L),
                MotionClip(UUID.randomUUID().toString(), s3Arif.id, MotionPreset.PULL, 18_000L, 30_000L),
                MotionClip(UUID.randomUUID().toString(), s3Coat1.id, MotionPreset.THROW, 32_000L, 40_000L),
                MotionClip(UUID.randomUUID().toString(), s3Arif.id, MotionPreset.CATCH, 40_000L, 48_000L),
                MotionClip(UUID.randomUUID().toString(), s3Arif.id, MotionPreset.HANG_ROD, 48_000L, 60_000L)
            ),
            faceClips = listOf(
                FaceClip(UUID.randomUUID().toString(), s3Arif.id, FacialExpression.ANGRY, startTimeMs = 0L, endTimeMs = 40_000L),
                FaceClip(UUID.randomUUID().toString(), s3Arif.id, FacialExpression.SHOCKED, startTimeMs = 40_000L, endTimeMs = 60_000L)
            ),
            audioClips = listOf(
                sfxClip("footstep_concrete", "নির্মাণস্থলের ধাক্কা", 10_000L, 4000L),
                musicClip("music_comedy", "চরম উত্তেজনার সুর")
            ),
            cameras = defaultThreeCameras(s3Arif, s3Coat1)
        ).let { AutomationEngine.generateAutoCameraCuts(it) }

        // Scene 4 (3:00 - 4:00 = 60,000 ms): চলন্ত ট্রাক ও মোটরসাইকেল ধাওয়া
        val s4Arif = SceneCharacterInstance("pm_s4_arif", "char_arif_courier", "আরিফ", x = 0.42f, y = 0.77f, facingRight = true, zOrder = 3)
        val s4Coat1 = SceneCharacterInstance("pm_s4_coat1", "char_blackcoat_1", "কালো কোট নেতা", x = 0.18f, y = 0.77f, facingRight = true, zOrder = 4)
        val s4Coat2 = SceneCharacterInstance("pm_s4_coat2", "char_blackcoat_2", "কালো কোট সঙ্গী", x = 0.78f, y = 0.77f, facingRight = false, zOrder = 4)
        val scene4 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "৪র্থ মিনিট: চলন্ত ট্রাক ও বাইক ধাওয়া (৩:০০–৪:০০)",
            background = SceneBackground.BD_CITY_STREET,
            lighting = LightingMood.DAYLIGHT,
            durationMs = 60_000L,
            characters = listOf(s4Arif, s4Coat1, s4Coat2),
            props = listOf(
                SceneProp(UUID.randomUUID().toString(), PropType.TRUCK, "মালবাহী ট্রাক", x = 0.42f, y = 0.78f, attachedCharacterId = s4Arif.id, attachJoint = com.example.domain.model.RigJoint.HIP, startTimeMs = 0L, endTimeMs = 34_000L, zOrder = 1),
                SceneProp(UUID.randomUUID().toString(), PropType.MOTORBIKE, "মোটরসাইকেল", x = 0.18f, y = 0.78f, attachedCharacterId = s4Coat1.id, attachJoint = com.example.domain.model.RigJoint.HIP, startTimeMs = 14_000L, endTimeMs = 54_000L, zOrder = 2),
                SceneProp(UUID.randomUUID().toString(), PropType.PARCEL, "পার্সেল বক্স", x = 0.46f, y = 0.62f, attachedCharacterId = s4Arif.id, zOrder = 5)
            ),
            motionClips = listOf(
                MotionClip(UUID.randomUUID().toString(), s4Arif.id, MotionPreset.FALL, 0L, 6_000L),
                MotionClip(UUID.randomUUID().toString(), s4Arif.id, MotionPreset.LANDING, 6_000L, 12_000L),
                MotionClip(UUID.randomUUID().toString(), s4Coat1.id, MotionPreset.RIDE_BIKE, 14_000L, 50_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s4Arif.id, MotionPreset.DODGE, 22_000L, 34_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s4Arif.id, MotionPreset.JUMP, 34_000L, 42_000L),
                MotionClip(UUID.randomUUID().toString(), s4Arif.id, MotionPreset.SPRINT, 42_000L, 60_000L, direction = 1)
            ),
            faceClips = listOf(
                FaceClip(UUID.randomUUID().toString(), s4Arif.id, FacialExpression.SURPRISED, startTimeMs = 0L, endTimeMs = 15_000L),
                FaceClip(UUID.randomUUID().toString(), s4Arif.id, FacialExpression.ANGRY, startTimeMs = 15_000L, endTimeMs = 60_000L)
            ),
            audioClips = listOf(
                sfxClip("footstep_concrete", "রাস্তায় ধাওয়ার শব্দ", 20_000L, 4000L),
                musicClip("music_comedy", "হাই-স্পিড অ্যাকশন সুর")
            ),
            cameras = defaultThreeCameras(s4Arif, s4Coat1)
        ).let { AutomationEngine.generateAutoCameraCuts(it) }

        // Scene 5 (4:00 - 5:00 = 60,000 ms): রেলস্টেশনে শেষ মুহূর্ত ও ডেলিভারি
        val s5Arif = SceneCharacterInstance("pm_s5_arif", "char_arif_courier", "আরিফ", x = 0.24f, y = 0.77f, facingRight = true, zOrder = 3)
        val s5Masud = SceneCharacterInstance("pm_s5_masud", "char_masud", "মাসুদ ভাই", x = 0.72f, y = 0.77f, facingRight = false, zOrder = 2)
        val s5Coat1 = SceneCharacterInstance("pm_s5_coat1", "char_blackcoat_1", "কালো কোট নেতা", x = 0.12f, y = 0.77f, facingRight = true, zOrder = 4)
        val scene5 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "৫ম মিনিট: রেলস্টেশনে শেষ মুহূর্ত ও জয় (৪:০০–৫:০০)",
            background = SceneBackground.TRAIN_STATION,
            lighting = LightingMood.GOLDEN_HOUR,
            durationMs = 60_000L,
            characters = listOf(s5Arif, s5Masud, s5Coat1),
            props = listOf(
                SceneProp(UUID.randomUUID().toString(), PropType.TRAIN, "মালগাড়ি / ট্রেন", x = 0.78f, y = 0.72f, startTimeMs = 0L, endTimeMs = 60_000L, zOrder = 1),
                SceneProp(UUID.randomUUID().toString(), PropType.PARCEL, "সফল পার্সেল", x = 0.30f, y = 0.62f, attachedCharacterId = s5Arif.id, startTimeMs = 0L, endTimeMs = 42_000L, zOrder = 5),
                SceneProp(UUID.randomUUID().toString(), PropType.PARCEL, "ডেলিভারি পার্সেল", x = 0.68f, y = 0.62f, attachedCharacterId = s5Masud.id, startTimeMs = 42_000L, endTimeMs = 60_000L, zOrder = 5)
            ),
            motionClips = listOf(
                MotionClip(UUID.randomUUID().toString(), s5Coat1.id, MotionPreset.RUN, 0L, 26_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s5Arif.id, MotionPreset.SPRINT, 0L, 18_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s5Arif.id, MotionPreset.CREEP_GAP, 18_000L, 32_000L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), s5Arif.id, MotionPreset.GIVE_OBJECT, 34_000L, 44_000L),
                MotionClip(UUID.randomUUID().toString(), s5Masud.id, MotionPreset.RECEIVE_OBJECT, 34_000L, 44_000L),
                MotionClip(UUID.randomUUID().toString(), s5Coat1.id, MotionPreset.EMOTION_ANGRY, 36_000L, 48_000L),
                MotionClip(UUID.randomUUID().toString(), s5Arif.id, MotionPreset.PANT_SMILE, 45_000L, 60_000L),
                MotionClip(UUID.randomUUID().toString(), s5Masud.id, MotionPreset.WAVE, 46_000L, 60_000L)
            ),
            faceClips = listOf(
                FaceClip(UUID.randomUUID().toString(), s5Arif.id, FacialExpression.ANGRY, startTimeMs = 0L, endTimeMs = 34_000L),
                FaceClip(UUID.randomUUID().toString(), s5Arif.id, FacialExpression.LAUGH, startTimeMs = 34_000L, endTimeMs = 60_000L),
                FaceClip(UUID.randomUUID().toString(), s5Masud.id, FacialExpression.LAUGH, startTimeMs = 34_000L, endTimeMs = 60_000L)
            ),
            audioClips = listOf(
                sfxClip("footstep_concrete", "স্টেশনের প্ল্যাটফর্ম", 0L, 4000L),
                musicClip("music_happy", "বিজয়ের সোনালি বিকেল সুর")
            ),
            cameras = defaultThreeCameras(s5Arif, s5Masud)
        ).let { AutomationEngine.generateAutoCameraCuts(it) }

        return listOf(scene1, scene2, scene3, scene4, scene5)
    }

    private fun sfxClip(assetId: String, title: String, startMs: Long, durMs: Long): AudioClip = AudioClip(
        id = UUID.randomUUID().toString(),
        title = title,
        trackType = AudioTrackType.SFX,
        sourceType = AudioSourceType.BUILTIN,
        assetId = assetId,
        startTimeMs = startMs,
        trimStartMs = 0L,
        trimEndMs = durMs,
        originalDurationMs = durMs,
        volume = 0.65f,
        loop = true
    )

    private fun musicClip(assetId: String, title: String): AudioClip = AudioClip(
        id = UUID.randomUUID().toString(),
        title = title,
        trackType = AudioTrackType.MUSIC,
        sourceType = AudioSourceType.BUILTIN,
        assetId = assetId,
        startTimeMs = 0L,
        trimStartMs = 0L,
        trimEndMs = 4000L,
        originalDurationMs = 4000L,
        volume = 0.25f,
        loop = true
    )

    private fun buildKarimBazarThirtySecondScenes(): List<StudioScene> {
        val karim1 = SceneCharacterInstance("kb_s1_karim", "char_rickshaw_karim", "করিম মিয়া", x = 0.28f, y = 0.77f, facingRight = true, zOrder = 3)
        val wife1 = SceneCharacterInstance("kb_s1_wife", "char_nadia", "স্ত্রী", x = 0.46f, y = 0.77f, facingRight = false, zOrder = 2)
        val child1 = SceneCharacterInstance("kb_s1_child", "char_pip", "সন্তান", x = 0.62f, y = 0.77f, facingRight = false, zOrder = 2)
        val baseS1 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "দৃশ্য ১: বাড়ি থেকে প্যাকেট নিয়ে রওনা (০:০০–০:০৭)",
            background = SceneBackground.BD_VILLAGE_HOME,
            lighting = LightingMood.DAYLIGHT,
            durationMs = 7500L,
            characters = listOf(karim1, wife1, child1),
            motionClips = listOf(
                MotionClip(UUID.randomUUID().toString(), child1.id, MotionPreset.WAVE, 400L, 2800L),
                MotionClip(UUID.randomUUID().toString(), karim1.id, MotionPreset.WALK, 4200L, 7300L, direction = 1)
            ),
            audioClips = listOf(
                sfxClip("footstep_grass", "উঠানে হাঁটা", 4200L, 2800L),
                musicClip("music_ambient", "সকালের শান্ত সুর")
            ),
            cameras = defaultThreeCameras(karim1, wife1)
        )
        val scene1 = AutomationEngine.applyPacketHandoffAutomation(baseS1, wife1.id, karim1.id, 1200L, PropType.PARCEL)
            .copy(durationMs = 7500L)
            .let { AutomationEngine.generateAutoCameraCuts(it) }

        val karim2 = SceneCharacterInstance("kb_s2_karim", "char_rickshaw_karim", "করিম মিয়া", x = 0.18f, y = 0.77f, facingRight = true, zOrder = 3)
        val friend2 = SceneCharacterInstance("kb_s2_friend", "char_arif", "প্রতিবেশী", x = 0.62f, y = 0.77f, facingRight = false, zOrder = 2)
        val scene2 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "দৃশ্য ২: রাস্তায় সালাম ও কথাবার্তা (০:০৭–০:১৫)",
            background = SceneBackground.BD_CITY_STREET,
            lighting = LightingMood.DAYLIGHT,
            durationMs = 7500L,
            characters = listOf(karim2, friend2),
            props = listOf(
                SceneProp(UUID.randomUUID().toString(), PropType.PARCEL, "হাতের প্যাকেট", scale = 0.85f, attachedCharacterId = karim2.id, startTimeMs = 0L, endTimeMs = 7500L, zOrder = 5)
            ),
            motionClips = listOf(
                MotionClip(UUID.randomUUID().toString(), karim2.id, MotionPreset.WALK, 0L, 2200L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), karim2.id, MotionPreset.GREET_SALAM, 2200L, 3800L),
                MotionClip(UUID.randomUUID().toString(), friend2.id, MotionPreset.GREET_SALAM, 2400L, 3900L),
                MotionClip(UUID.randomUUID().toString(), karim2.id, MotionPreset.TALK_SILENT, 3900L, 5600L),
                MotionClip(UUID.randomUUID().toString(), friend2.id, MotionPreset.TALK_SILENT, 5600L, 7300L)
            ),
            audioClips = listOf(
                sfxClip("footstep_concrete", "রাস্তার পায়ের শব্দ", 0L, 2200L),
                musicClip("music_ambient", "রাস্তার পরিবেশ সুর")
            ),
            cameras = defaultThreeCameras(karim2, friend2)
        ).let { AutomationEngine.generateAutoCameraCuts(it) }

        val seller3 = SceneCharacterInstance("kb_s3_seller", "char_tea_mamun", "সবজি দোকানদার", x = 0.34f, y = 0.77f, facingRight = true, zOrder = 2)
        val karim3 = SceneCharacterInstance("kb_s3_karim", "char_rickshaw_karim", "করিম মিয়া", x = 0.60f, y = 0.77f, facingRight = false, zOrder = 3)
        val crowd3 = SceneCharacterInstance("kb_s3_crowd", "char_sara", "ক্রেতা", x = 0.82f, y = 0.77f, facingRight = false, zOrder = 1)
        val baseS3 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "দৃশ্য ৩: বাজারে দাঁড়িপাল্লায় মেপে কেনাকাটা (০:১৫–০:২৪)",
            background = SceneBackground.MARKET,
            lighting = LightingMood.DAYLIGHT,
            durationMs = 9000L,
            characters = listOf(seller3, karim3, crowd3),
            props = listOf(
                SceneProp(UUID.randomUUID().toString(), PropType.CRATE, "সবজির ক্যারেট", x = 0.24f, y = 0.79f, zOrder = 2),
                SceneProp(UUID.randomUUID().toString(), PropType.VEGETABLE_BASKET, "তাজা সবজি", x = 0.36f, y = 0.77f, zOrder = 2)
            ),
            motionClips = listOf(
                MotionClip(UUID.randomUUID().toString(), crowd3.id, MotionPreset.TALK_SILENT, 400L, 4200L)
            ),
            audioClips = listOf(musicClip("music_happy", "ব্যস্ত বাজারের সুর")),
            cameras = defaultThreeCameras(seller3, karim3)
        )
        val scene3 = AutomationEngine.applyWeighingAndBuyingAutomation(baseS3, seller3.id, karim3.id, 1200L, isFish = false)
            .copy(durationMs = 9000L)
            .let { AutomationEngine.generateAutoCameraCuts(it) }

        val karim4 = SceneCharacterInstance("kb_s4_karim", "char_rickshaw_karim", "করিম মিয়া", x = 0.22f, y = 0.77f, facingRight = true, zOrder = 3)
        val wife4 = SceneCharacterInstance("kb_s4_wife", "char_nadia", "স্ত্রী", x = 0.68f, y = 0.77f, facingRight = false, zOrder = 2)
        val scene4 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "দৃশ্য ৪: বাজারের ব্যাগ নিয়ে বাড়ি ফেরা (০:২৪–০:৩০)",
            background = SceneBackground.BD_VILLAGE_HOME,
            lighting = LightingMood.GOLDEN_HOUR,
            durationMs = 6000L,
            characters = listOf(karim4, wife4),
            props = listOf(
                SceneProp(UUID.randomUUID().toString(), PropType.BAG, "ভর্তি বাজারের ব্যাগ", colorHex = 0xFF059669, attachedCharacterId = karim4.id, zOrder = 5)
            ),
            motionClips = listOf(
                MotionClip(UUID.randomUUID().toString(), karim4.id, MotionPreset.WALK, 0L, 3200L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), wife4.id, MotionPreset.WAVE, 2600L, 5400L),
                MotionClip(UUID.randomUUID().toString(), karim4.id, MotionPreset.EMOTION_HAPPY, 3600L, 5800L)
            ),
            audioClips = listOf(
                sfxClip("footstep_grass", "বাড়ির পথে হাঁটা", 0L, 3200L),
                musicClip("music_happy", "বাড়ি ফেরার সুখের সুর")
            ),
            cameras = defaultThreeCameras(karim4, wife4)
        ).let { AutomationEngine.generateAutoCameraCuts(it) }

        return listOf(scene1, scene2, scene3, scene4)
    }

    private fun buildBeleFishStoryScenes(): List<StudioScene> {
        val fisher1 = SceneCharacterInstance("bf_s1_fisher", "char_farmer_rahim", "রহিম চাচা", x = 0.34f, y = 0.77f, facingRight = true, zOrder = 3)
        val baseS1 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "দৃশ্য ১: নদীতে জাল ফেলে বেলে মাছ ধরা",
            background = SceneBackground.BD_RIVER_BOAT,
            lighting = LightingMood.DAYLIGHT,
            durationMs = 6500L,
            characters = listOf(fisher1),
            motionClips = listOf(
                MotionClip(UUID.randomUUID().toString(), fisher1.id, MotionPreset.WALK, 0L, 1400L),
                MotionClip(UUID.randomUUID().toString(), fisher1.id, MotionPreset.EMOTION_HAPPY, 4600L, 6200L)
            ),
            audioClips = listOf(musicClip("music_ambient", "নদীর ঘাটের সুর")),
            cameras = defaultThreeCameras(fisher1, fisher1)
        )
        val scene1 = AutomationEngine.applyFishingNetAutomation(baseS1, fisher1.id, 1500L, 2800L)
            .copy(durationMs = 6500L)
            .let { AutomationEngine.generateAutoCameraCuts(it) }

        val fisher2 = SceneCharacterInstance("bf_s2_fisher", "char_farmer_rahim", "রহিম চাচা", x = 0.28f, y = 0.77f, facingRight = true, zOrder = 3)
        val wife2 = SceneCharacterInstance("bf_s2_wife", "char_nadia", "গৃহিণী", x = 0.66f, y = 0.77f, facingRight = false, zOrder = 2)
        val scene2 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "দৃশ্য ২: মাছের ঝুড়ি বাড়ি আনা",
            background = SceneBackground.BD_VILLAGE_HOME,
            lighting = LightingMood.DAYLIGHT,
            durationMs = 5500L,
            characters = listOf(fisher2, wife2),
            props = listOf(
                SceneProp(UUID.randomUUID().toString(), PropType.FISH_BASKET, "বেলে মাছের ঝুড়ি", attachedCharacterId = fisher2.id, zOrder = 5)
            ),
            motionClips = listOf(
                MotionClip(UUID.randomUUID().toString(), fisher2.id, MotionPreset.WALK, 0L, 2600L, direction = 1),
                MotionClip(UUID.randomUUID().toString(), wife2.id, MotionPreset.CLAP, 2600L, 4800L)
            ),
            audioClips = listOf(musicClip("music_happy", "বাড়ির আনন্দ সুর")),
            cameras = defaultThreeCameras(fisher2, wife2)
        ).let { AutomationEngine.generateAutoCameraCuts(it) }

        val seller3 = SceneCharacterInstance("bf_s3_seller", "char_farmer_rahim", "রহিম চাচা", x = 0.34f, y = 0.77f, facingRight = true, zOrder = 2)
        val buyer3 = SceneCharacterInstance("bf_s3_buyer", "char_arif", "ক্রেতা", x = 0.62f, y = 0.77f, facingRight = false, zOrder = 3)
        val baseS3 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "দৃশ্য ৩: বাজারে দাঁড়িপাল্লায় মেপে মাছ বিক্রি",
            background = SceneBackground.MARKET,
            lighting = LightingMood.GOLDEN_HOUR,
            durationMs = 8000L,
            characters = listOf(seller3, buyer3),
            props = listOf(
                SceneProp(UUID.randomUUID().toString(), PropType.FISH_BASKET, "মাছের ডালা", x = 0.25f, y = 0.78f, zOrder = 2)
            ),
            audioClips = listOf(musicClip("music_happy", "মাছ বাজারের সুর")),
            cameras = defaultThreeCameras(seller3, buyer3)
        )
        val scene3 = AutomationEngine.applyWeighingAndBuyingAutomation(baseS3, seller3.id, buyer3.id, 1000L, isFish = true)
            .copy(durationMs = 8000L)
            .let { AutomationEngine.generateAutoCameraCuts(it) }

        return listOf(scene1, scene2, scene3)
    }

    private fun buildSchoolAndTeaStallScenes(): List<StudioScene> {
        val teacher = SceneCharacterInstance("st_s1_teacher", "char_maya", "শিক্ষিকা (শাড়ি)", x = 0.24f, y = 0.77f, facingRight = true, zOrder = 3)
        val st1 = SceneCharacterInstance("st_s1_st1", "char_student_rafiq", "রফিক", x = 0.56f, y = 0.77f, facingRight = false, zOrder = 2)
        val st2 = SceneCharacterInstance("st_s1_st2", "char_student_tuli", "তুলি", x = 0.72f, y = 0.77f, facingRight = false, zOrder = 2)
        val st3 = SceneCharacterInstance("st_s1_st3", "char_pip", "পিপ", x = 0.86f, y = 0.77f, facingRight = false, zOrder = 2)
        val baseS1 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "দৃশ্য ১: স্কুলে পাঠদান ও ছাত্রদের উত্তর",
            background = SceneBackground.CLASSROOM,
            lighting = LightingMood.DAYLIGHT,
            durationMs = 7000L,
            characters = listOf(teacher, st1, st2, st3),
            audioClips = listOf(musicClip("music_ambient", "স্কুল ক্লাসের সুর")),
            cameras = defaultThreeCameras(teacher, st1)
        )
        val scene1 = AutomationEngine.applyClassroomTeachAutomation(
            scene = baseS1,
            teacherId = teacher.id,
            studentIds = listOf(st1.id, st2.id, st3.id),
            startTimeMs = 600L
        ).copy(durationMs = 7000L).let { AutomationEngine.generateAutoCameraCuts(it) }

        val vendor = SceneCharacterInstance("st_s2_vendor", "char_tea_mamun", "চা দোকানদার", x = 0.34f, y = 0.77f, facingRight = true, zOrder = 2)
        val cust1 = SceneCharacterInstance("st_s2_cust1", "char_dada", "মুরব্বি", x = 0.58f, y = 0.77f, facingRight = false, zOrder = 3)
        val cust2 = SceneCharacterInstance("st_s2_cust2", "char_arif", "আরিফ", x = 0.78f, y = 0.77f, facingRight = false, zOrder = 3)
        val baseS2 = StudioScene(
            id = UUID.randomUUID().toString(),
            name = "দৃশ্য ২: চায়ের দোকানে চা বানানো ও আড্ডা",
            background = SceneBackground.BD_TEA_STALL,
            lighting = LightingMood.GOLDEN_HOUR,
            durationMs = 7000L,
            characters = listOf(vendor, cust1, cust2),
            motionClips = listOf(
                MotionClip(UUID.randomUUID().toString(), cust2.id, MotionPreset.TALK_SILENT, 800L, 4200L),
                MotionClip(UUID.randomUUID().toString(), cust1.id, MotionPreset.TALK_SILENT, 4200L, 6500L)
            ),
            audioClips = listOf(musicClip("music_happy", "চায়ের আড্ডার সুর")),
            cameras = defaultThreeCameras(vendor, cust1)
        )
        val scene2 = AutomationEngine.applyTeaStallServeAutomation(baseS2, vendor.id, cust1.id, 800L)
            .copy(durationMs = 7000L)
            .let { AutomationEngine.generateAutoCameraCuts(it) }

        return listOf(scene1, scene2)
    }

    private fun defaultThreeCameras(c1: SceneCharacterInstance, c2: SceneCharacterInstance): List<CameraNode> {
        val (p1x, p1y, z1) = AnimationEvaluator.clampCameraToBounds(c1.x - 0.5f, -0.10f, 1.6f)
        val (p2x, p2y, z2) = AnimationEvaluator.clampCameraToBounds(c2.x - 0.5f, -0.10f, 1.6f)
        return listOf(
            CameraNode("cam1", "ক্যামেরা ১: পুরো দৃশ্য", zoom = CameraAnglePreset.WIDE_SHOT.zoom, anglePreset = CameraAnglePreset.WIDE_SHOT),
            CameraNode("cam2", "ক্যামেরা ২: ${c1.name}", panX = p1x, panY = p1y, zoom = z1, anglePreset = CameraAnglePreset.CLOSE_UP, followCharacterId = c1.id),
            CameraNode("cam3", "ক্যামেরা ৩: ${c2.name}", panX = p2x, panY = p2y, zoom = z2, anglePreset = CameraAnglePreset.CLOSE_UP, followCharacterId = c2.id)
        )
    }
}
