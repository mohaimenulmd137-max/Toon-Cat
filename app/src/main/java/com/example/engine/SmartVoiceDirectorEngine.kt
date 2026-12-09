package com.example.engine

import com.example.domain.model.AnimationProject
import com.example.domain.model.AudioClip
import com.example.domain.model.AudioSourceType
import com.example.domain.model.AudioTrackType
import com.example.domain.model.BodyAccessory
import com.example.domain.model.BodyConfig
import com.example.domain.model.BodyShape
import com.example.domain.model.BottomClothingStyle
import com.example.domain.model.CameraCutClip
import com.example.domain.model.CameraMotionType
import com.example.domain.model.CameraNode
import com.example.domain.model.CartoonCharacter
import com.example.domain.model.CharacterStyle
import com.example.domain.model.CharacterViewAngle
import com.example.domain.model.ClothingConfig
import com.example.domain.model.EasingType
import com.example.domain.model.ExportAspectRatio
import com.example.domain.model.EyeDirection
import com.example.domain.model.EyeShape
import com.example.domain.model.EyebrowStyle
import com.example.domain.model.FaceClip
import com.example.domain.model.FaceConfig
import com.example.domain.model.FaceShape
import com.example.domain.model.FacialExpression
import com.example.domain.model.GlassesStyle
import com.example.domain.model.HairConfig
import com.example.domain.model.HairStyle
import com.example.domain.model.HatStyle
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeTargetType
import com.example.domain.model.LightingMood
import com.example.domain.model.MotionClip
import com.example.domain.model.MotionPreset
import com.example.domain.model.ProceduralSceneSpec
import com.example.domain.model.PropType
import com.example.domain.model.SceneBackground
import com.example.domain.model.SceneCharacterInstance
import com.example.domain.model.SceneProp
import com.example.domain.model.ShoesStyle
import com.example.domain.model.StudioScene
import com.example.domain.model.TopClothingStyle
import com.example.domain.model.VoiceCharacterType
import com.example.domain.model.VoiceEmotion
import com.example.domain.model.WeatherType
import com.example.ui.StudioDestination
import java.util.UUID

enum class VoiceDirectorMode(val label: String) {
    AUTO_SMART("অটো স্মার্ট"),
    FULL_MOVIE_STORY("পুরো গল্প / ভিডিও"),
    CURRENT_SCENE_ACTION("চলতি দৃশ্যে অ্যাকশন"),
    SYSTEM_CONTROL("অ্যাপ কন্ট্রোল")
}

sealed interface VoiceControlAction {
    enum class PlaybackOp { PLAY, PAUSE, STOP, RESTART, TOGGLE_LOOP, SPEED_DOWN, SPEED_UP, STEP_FORWARD, STEP_BACK }
    enum class EditOp { UNDO, REDO, SPLIT, DELETE, DUPLICATE }
    enum class CameraOp { ZOOM_IN, ZOOM_OUT, WIDE_RESET, PAN_LEFT, PAN_RIGHT, FOCUS_CHARACTER, AUTO_CAMERA }

    data class PlaybackCommand(val op: PlaybackOp, val explicitSpeed: Float? = null) : VoiceControlAction
    data class TimelineEditCommand(val op: EditOp) : VoiceControlAction
    data class NavigateCommand(val destination: StudioDestination) : VoiceControlAction
    data class ThemeCommand(val darkMode: Boolean) : VoiceControlAction
    data class CameraCommand(val op: CameraOp, val characterHint: String? = null) : VoiceControlAction
    data class EnvironmentCommand(
        val background: SceneBackground? = null,
        val lighting: LightingMood? = null,
        val weather: WeatherType? = null,
        val proceduralSpec: ProceduralSceneSpec? = null
    ) : VoiceControlAction
    data class AddPropCommand(val propType: PropType) : VoiceControlAction
    data class AddCharacterCommand(val character: CartoonCharacter, val actionHint: MotionPreset? = null) : VoiceControlAction
    data class DirectCharacterActionCommand(
        val targetHint: String? = null,
        val preset: MotionPreset? = null,
        val expression: FacialExpression? = null,
        val eyeDirection: EyeDirection? = null,
        val viewAngle: CharacterViewAngle? = null,
        val facingRight: Boolean? = null,
        val speed: Float = 1.0f,
        val scaleMultiplier: Float? = null,
        val propType: PropType? = null,
        val durationMs: Long = 2600L
    ) : VoiceControlAction
    data class ExportCommand(val startImmediately: Boolean = false) : VoiceControlAction
    data class BuildStoryMovieCommand(val result: VoiceStoryBuildResult) : VoiceControlAction
}

data class VoiceStoryBuildResult(
    val project: AnimationProject,
    val createdCharacters: List<CartoonCharacter>,
    val breakdownSteps: List<String>,
    val summary: String
)

data class CharacterLookSpec(
    val explicitName: String? = null,
    val baseRole: String? = null,
    val isFemale: Boolean = false,
    val isChild: Boolean = false,
    val isElder: Boolean = false,
    val isHero: Boolean = false,
    val isPolice: Boolean = false,
    val isDoctor: Boolean = false,
    val isFarmer: Boolean = false,
    val isStudent: Boolean = false,
    val heightScale: Float = 1.0f,
    val widthScale: Float = 1.0f,
    val bodyShape: BodyShape? = null,
    val hairStyle: HairStyle? = null,
    val hairColorHex: Long? = null,
    val topStyle: TopClothingStyle? = null,
    val topColorHex: Long? = null,
    val bottomStyle: BottomClothingStyle? = null,
    val bottomColorHex: Long? = null,
    val hatStyle: HatStyle? = null,
    val glassesStyle: GlassesStyle? = null,
    val accessory: BodyAccessory? = null,
    val style: CharacterStyle = CharacterStyle.MODERN_2D,
    val defaultExpression: FacialExpression? = null
) {
    fun hasCustomLookTraits(): Boolean =
        topStyle != null || topColorHex != null || hairStyle != null || hairColorHex != null ||
            hatStyle != null || glassesStyle != null || accessory != null || bodyShape != null ||
            heightScale != 1.0f || widthScale != 1.0f || explicitName != null
}

/**
 * Pure offline in-app Bengali Voice AI Director & Universal Command Brain.
 * Zero external cloud APIs or keys required.
 */
object SmartVoiceDirectorEngine {

    private val colorKeywords: List<Pair<List<String>, Long>> = listOf(
        listOf("লাল", "red", "lal") to 0xFFE11D48,
        listOf("নীল", "blue", "neel", "nil") to 0xFF2563EB,
        listOf("আকাশি", "আকাশী", "sky", "cyan") to 0xFF0EA5E9,
        listOf("সবুজ", "green", "sobuj") to 0xFF059669,
        listOf("হলুদ", "yellow", "holud") to 0xFFEAB308,
        listOf("সোনালি", "সোনালী", "gold") to 0xFFF59E0B,
        listOf("কমলা", "orange", "komola") to 0xFFF97316,
        listOf("গোলাপি", "গোলাপী", "pink", "golapi") to 0xFFEC4899,
        listOf("বেগুনি", "purple", "violet") to 0xFF7C3AED,
        listOf("সাদা", "white", "sada") to 0xFFF8FAFC,
        listOf("কালো", "black", "kalo") to 0xFF1E293B,
        listOf("বাদামি", "brown", "badami") to 0xFF78350F,
        listOf("ধূসর", "ছাই", "grey", "gray") to 0xFF64748B
    )

    private val knownNames: List<String> = listOf(
        "রাতুল", "মিনা", "টুকু", "দাদাভাই",
        "আরিফ", "মাসুদ", "রহিম", "করিম", "মামুন", "রফিক", "তুলি", "লিও", "মায়া", "নাদিয়া",
        "সারা", "টনি", "মন্টু", "কবির", "তারিক", "পিপ", "নোভা", "রিনা", "হাসান", "সাকিব",
        "মিম", "তানিয়া", "জামাল", "সুমন", "নাহিদ", "আকাশ", "মেঘ", "রিয়া"
    )

    private val sceneLocationTriggers: List<String> = listOf(
        "বাড়ি", "বাড়িতে", "বাসা", "বাসায়", "ঘরে", "বসার ঘর", "শোবার ঘর", "রান্নাঘর", "ডাইনিং",
        "চায়ের দোকান", "টং", "বাজারগঞ্জ", "বাজার", "বাজারে", "ইস্কুল", "স্কুল", "বিদ্যালয়", "ক্লাস",
        "রেলস্টেশন", "স্টেশন", "নদীর ঘাট", "নদী", "নৌকা", "পুকুর", "হাসপাতাল", "অফিস", "পার্ক",
        "খেলার মাঠ", "জঙ্গল", "বন", "সমুদ্র", "পাহাড়", "ঢাকা", "শহর", "গ্রাম", "গ্রামে",
        "রাস্তা", "রাস্তায়", "দৃশ্য ২", "পরের দৃশ্য", "দ্বিতীয় দৃশ্য"
    )

    fun interpretVoiceInput(
        spokenText: String,
        mode: VoiceDirectorMode,
        availableCharacters: List<CartoonCharacter>,
        activeScene: StudioScene? = null,
        fps: Int = 24
    ): VoiceControlAction {
        val text = spokenText.trim()
        val lower = text.lowercase()

        if (mode == VoiceDirectorMode.FULL_MOVIE_STORY) {
            return VoiceControlAction.BuildStoryMovieCommand(
                buildStoryProjectFromVoice(text, availableCharacters, fps)
            )
        }

        if (mode == VoiceDirectorMode.AUTO_SMART) {
            if (isNarrativeStoryPrompt(lower)) {
                return VoiceControlAction.BuildStoryMovieCommand(
                    buildStoryProjectFromVoice(text, availableCharacters, fps)
                )
            }
        }

        // Try direct system control command parsing first
        parseSystemCommand(text, lower, availableCharacters, activeScene)?.let { cmd ->
            if (mode == VoiceDirectorMode.CURRENT_SCENE_ACTION &&
                (cmd is VoiceControlAction.PlaybackCommand || cmd is VoiceControlAction.NavigateCommand)
            ) {
                // Fall through if user explicitly forced current scene action unless clear
                return cmd
            }
            return cmd
        }

        // Fallback: if spoken text describes scene/character/story in AUTO_SMART, generate scene/movie
        return if (mode == VoiceDirectorMode.SYSTEM_CONTROL) {
            VoiceControlAction.DirectCharacterActionCommand(
                preset = detectMotionPreset(lower) ?: MotionPreset.STAND,
                expression = detectExpression(lower),
                speed = detectSpeedModifier(lower)
            )
        } else {
            VoiceControlAction.BuildStoryMovieCommand(
                buildStoryProjectFromVoice(text, availableCharacters, fps)
            )
        }
    }

    fun isNarrativeStoryPrompt(lower: String): Boolean {
        if ("দৃশ্য ১" in lower || "দৃশ্য ২" in lower || "scene 1" in lower || "চরিত্র:" in lower || "চরিত্র তালিকা" in lower) {
            return true
        }
        val clauseSeparators = listOf(
            "।", ",", "তারপর", "এরপর", "পরে ", "তখন", "শেষে", "একটা চরিত্র", "আরেকটা চরিত্র",
            "একজন ", "মুখোমুখি", "উত্তর", "বিদায়", "লোকজন", "গল্প", "দৃশ্য ২", "সিনেমা",
            "স্ক্রিপ্ট", "সেকেন্ড", "মিনিট", "বাজার", "ইস্কুল", "স্কুল", "দোকান", "মাছ", "\n"
        )
        val sepHits = clauseSeparators.count { it in lower }
        val actionVerbs = listOf(
            "আসবে", "আসে", "হাঁট", "দাঁড়া", "কথা বল", "উত্তর", "বিদায়", "চলে গে", "যাবে",
            "চালা", "হাস", "কাঁদ", "খাব", "পান", "দৌড়", "নাচ", "বস", "কিনবে", "মাপে",
            "দেবে", "নেবে", "ধরছে", "বিক্র", "শিক্ষা দি", "বানাচ্ছে"
        )
        val verbHits = actionVerbs.count { it in lower }
        return sepHits >= 2 || verbHits >= 2 || lower.length > 56
    }

    private fun parseSystemCommand(
        rawText: String,
        lower: String,
        availableCharacters: List<CartoonCharacter>,
        activeScene: StudioScene?
    ): VoiceControlAction? {
        // 1. Export
        if ("এক্সপোর্ট" in lower || "mp4" in lower || "ভিডিও বানা" in lower || "ভিডিও রেন্ডার" in lower || "সেভ ভিডিও" in lower) {
            val startNow = "শুরু" in lower || "এখনই" in lower || "রেন্ডার" in lower
            return VoiceControlAction.ExportCommand(startImmediately = startNow)
        }

        // 2. Navigation
        when {
            "হোম" in lower && ("যা" in lower || "খোল" in lower || lower.length < 18) ->
                return VoiceControlAction.NavigateCommand(StudioDestination.HOME)
            "প্রজেক্ট" in lower && ("যা" in lower || "খোল" in lower || "দেখ" in lower) ->
                return VoiceControlAction.NavigateCommand(StudioDestination.PROJECTS)
            ("ক্যারেক্টার স্টুডিও" in lower || "চরিত্র স্টুডিও" in lower || "চরিত্র ডিজাইন" in lower) ->
                return VoiceControlAction.NavigateCommand(StudioDestination.CHARACTER_STUDIO)
            "টাইমলাইন" in lower && ("যা" in lower || "খোল" in lower || "দেখ" in lower) ->
                return VoiceControlAction.NavigateCommand(StudioDestination.TIMELINE_EDITOR)
            "সেটিংস" in lower && ("যা" in lower || "খোল" in lower) ->
                return VoiceControlAction.NavigateCommand(StudioDestination.SETTINGS)
            "স্টুডিও" in lower && ("যা" in lower || "খোল" in lower) && "ক্যারেক্টার" !in lower ->
                return VoiceControlAction.NavigateCommand(StudioDestination.ANIMATION_STUDIO)
        }

        // 3. Theme
        if ("ডার্ক মোড" in lower || "কালো থিম" in lower) {
            return VoiceControlAction.ThemeCommand(darkMode = true)
        }
        if ("লাইট মোড" in lower || "সাদা থিম" in lower) {
            return VoiceControlAction.ThemeCommand(darkMode = false)
        }

        // 4. Undo / Redo / Timeline Clip Edits
        when {
            "আনডু" in lower || "আগের ধাপ" in lower || "ফিরিয়ে আন" in lower || "undo" in lower ->
                return VoiceControlAction.TimelineEditCommand(VoiceControlAction.EditOp.UNDO)
            "রিডু" in lower || "পরের ধাপ" in lower || "redo" in lower ->
                return VoiceControlAction.TimelineEditCommand(VoiceControlAction.EditOp.REDO)
            "ভাগ কর" in lower || "স্প্লিট" in lower || "কাট" in lower && "ক্লিপ" in lower ->
                return VoiceControlAction.TimelineEditCommand(VoiceControlAction.EditOp.SPLIT)
            "মুছে ফেল" in lower || "ডিলিট" in lower ->
                return VoiceControlAction.TimelineEditCommand(VoiceControlAction.EditOp.DELETE)
            "কপি কর" in lower || "ডুপ্লিকেট" in lower ->
                return VoiceControlAction.TimelineEditCommand(VoiceControlAction.EditOp.DUPLICATE)
        }

        // 5. Playback
        when {
            "থামাও" in lower || "পজ" in lower || "থাম" == lower || "pause" in lower ->
                return VoiceControlAction.PlaybackCommand(VoiceControlAction.PlaybackOp.PAUSE)
            "প্রথম থেকে" in lower || "শুরু থেকে" in lower || "রিস্টার্ট" in lower ->
                return VoiceControlAction.PlaybackCommand(VoiceControlAction.PlaybackOp.RESTART)
            "প্লে" in lower || "চালাও" in lower || "চালু কর" in lower || "play" in lower ->
                return VoiceControlAction.PlaybackCommand(VoiceControlAction.PlaybackOp.PLAY)
            "লুপ" in lower ->
                return VoiceControlAction.PlaybackCommand(VoiceControlAction.PlaybackOp.TOGGLE_LOOP)
            "স্লো" in lower || "ধীরে চালা" in lower || "গতি কমা" in lower || "আস্তে চালা" in lower ->
                return VoiceControlAction.PlaybackCommand(VoiceControlAction.PlaybackOp.SPEED_DOWN)
            "দ্রুত চালা" in lower || "ফাস্ট" in lower || "গতি বাড়া" in lower ->
                return VoiceControlAction.PlaybackCommand(VoiceControlAction.PlaybackOp.SPEED_UP)
            "পরের ফ্রেম" in lower ->
                return VoiceControlAction.PlaybackCommand(VoiceControlAction.PlaybackOp.STEP_FORWARD)
            "আগের ফ্রেম" in lower ->
                return VoiceControlAction.PlaybackCommand(VoiceControlAction.PlaybackOp.STEP_BACK)
        }

        // 6. Camera Commands
        when {
            "অটো ক্যামেরা" in lower ->
                return VoiceControlAction.CameraCommand(VoiceControlAction.CameraOp.AUTO_CAMERA)
            "জুম ইন" in lower || "কাছে আন" in lower || "ক্লোজআপ" in lower || "ক্লোজ-আপ" in lower ->
                return VoiceControlAction.CameraCommand(
                    VoiceControlAction.CameraOp.ZOOM_IN,
                    extractCharacterReference(rawText, lower, activeScene)
                )
            "জুম আউট" in lower || "পুরো দৃশ্য" in lower || "ওয়াইড" in lower || "দূরে সরা" in lower ->
                return VoiceControlAction.CameraCommand(VoiceControlAction.CameraOp.WIDE_RESET)
            "ক্যামেরা" in lower && ("বাম" in lower || "বাঁ" in lower) ->
                return VoiceControlAction.CameraCommand(VoiceControlAction.CameraOp.PAN_LEFT)
            "ক্যামেরা" in lower && "ডান" in lower ->
                return VoiceControlAction.CameraCommand(VoiceControlAction.CameraOp.PAN_RIGHT)
            "ফোকাস" in lower || ("ক্যামেরা" in lower && "দিকে" in lower) ->
                return VoiceControlAction.CameraCommand(
                    VoiceControlAction.CameraOp.FOCUS_CHARACTER,
                    extractCharacterReference(rawText, lower, activeScene)
                )
        }

        // 7. Add Character with Look Description ("লাল পাঞ্জাবি পরা দাদু আনো")
        val wantsAddChar = ("আনো" in lower || "যোগ কর" in lower || "যুক্ত কর" in lower || "বানাও" in lower || "তৈরি কর" in lower) &&
            hasCharacterIndicator(lower)
        if (wantsAddChar) {
            val spec = parseCharacterSpec(rawText, lower)
            val charModel = resolveOrBuildCharacter(spec, availableCharacters, allowCreateCustom = true)
            val actionHint = detectMotionPreset(lower)
            return VoiceControlAction.AddCharacterCommand(charModel, actionHint)
        }

        // 8. Pure Environment Change (weather / lighting / background or procedural unseen world)
        val envLight = detectLighting(lower)
        val envWeather = detectWeather(lower)
        val needsProcEnv = ProceduralSceneSynthesizer.requiresProceduralSynthesis(lower)
        val envProcSpec = if (needsProcEnv) ProceduralSceneSynthesizer.synthesizeFromDescription(rawText, envLight) else null
        val envBg = if (needsProcEnv) SceneBackground.DYNAMIC_PROCEDURAL else detectBackground(lower)
        val detectedMotion = detectMotionPreset(lower)
        val detectedExpr = detectExpression(lower)
        val detectedProp = detectPropType(lower)

        if ((envBg != null || envLight != null || envWeather != null || envProcSpec != null) &&
            detectedMotion == null && detectedExpr == null && detectedProp == null
        ) {
            return VoiceControlAction.EnvironmentCommand(envBg, envLight, envWeather, envProcSpec)
        }

        // 9. Add Prop only (unless user explicitly requested riding/operating it)
        val explicitPropAction = "চালা" in lower || "চড়" in lower || "কথা বল" in lower || "পান কর" in lower || "খা" in lower
        if (detectedProp != null && !explicitPropAction && ("দাও" in lower || "যোগ" in lower || "রাখ" in lower || "আনো" in lower)) {
            return VoiceControlAction.AddPropCommand(detectedProp)
        }

        // 10. Direct Action / Expression / Transform on Active or Named Character
        if (detectedMotion != null || detectedExpr != null ||
            "বড় কর" in lower || "ছোট কর" in lower || "ডানে ঘোর" in lower || "বামে ঘোর" in lower ||
            "সামনে তাক" in lower || "পিছনে ঘোর" in lower
        ) {
            val scaleMul = when {
                "বড় কর" in lower -> 1.22f
                "ছোট কর" in lower -> 0.82f
                else -> null
            }
            val viewAngle = when {
                "সামনে তাক" in lower || "সামনের দিক" in lower -> CharacterViewAngle.FRONT
                "পিছনে ঘোর" in lower || "পিছনের দিক" in lower -> CharacterViewAngle.BACK
                "পাশের দিক" in lower -> CharacterViewAngle.SIDE
                else -> null
            }
            val facing = when {
                "ডানে ঘোর" in lower || "ডান দিকে" in lower -> true
                "বামে ঘোর" in lower || "বাম দিকে" in lower || "বাঁ দিকে" in lower -> false
                else -> null
            }
            return VoiceControlAction.DirectCharacterActionCommand(
                targetHint = extractCharacterReference(rawText, lower, activeScene),
                preset = detectedMotion,
                expression = detectedExpr,
                viewAngle = viewAngle,
                facingRight = facing,
                speed = detectSpeedModifier(lower),
                scaleMultiplier = scaleMul,
                propType = detectedProp
            )
        }

        return null
    }

    /**
     * Parses spoken Bengali descriptions of a character's look, role, outfit, color,
     * glasses, hat, hair, body build, and name into a structured CharacterLookSpec.
     */
    fun parseCharacterSpec(
        rawClause: String,
        lower: String = rawClause.lowercase(),
        overrideName: String? = null
    ): CharacterLookSpec {
        val explicitName = overrideName?.takeIf { it.isNotBlank() } ?: knownNames.firstOrNull { it.lowercase() in lower }
        val isFemale = listOf(
            "মা", "নাদিয়া", "মায়া", "সারা", "রিনা", "তুলি", "মিনা", "দাদি", "মেয়ে", "মহিলা",
            "ছাত্রী", "বোন", "আপা", "শাড়ি", "শাড়ী", "সালোয়ার", "বউ", "স্ত্রী", "শিক্ষিকা", "ম্যাডাম", "ভাবি"
        ).any { it in lower }
        val isTeacher = listOf("শিক্ষক", "শিক্ষিকা", "স্যার", "ম্যাডাম", "মাস্টার", "শিক্ষা দি").any { it in lower }
        val isShopkeeper = listOf("দোকানদার", "বিক্রেতা", "চা-ওয়ালা", "চা ওয়ালা").any { it in lower }
        val isFisherman = listOf("জেলে", "মাঝি").any { it in lower }
        val isChild = listOf("শিশু", "বাচ্চা", "ছোট ছেলে", "ছোট মেয়ে", "খোকা", "খুকু", "পিপ", "টুকু").any { it in lower }
        val isElder = listOf("বৃদ্ধ", "দাদু", "দাদা", "দাদি", "নানা", "নানি", "বয়স্ক", "সাদা চুল").any { it in lower }
        val isPolice = listOf("পুলিশ", "অফিসার", "দারোগা", "কবির").any { it in lower }
        val isDoctor = listOf("ডাক্তার", "চিকিৎসক", "নার্স", "তারিক").any { it in lower }
        val isFarmer = listOf("কৃষক", "চাষি", "মাথাল", "রহিম").any { it in lower } || isFisherman
        val isStudent = !isTeacher && listOf("ছাত্র", "ছাত্রী", "ইউনিফর্ম", "রফিক", "তুলি").any { it in lower }
        val isHero = listOf("সুপারহিরো", "হিরো", "ক্যাপ্টেন", "কেপ", "মাস্ক", "নোভা").any { it in lower }

        val topStyle = when {
            "পাঞ্জাবি" in lower || "পাঞ্জাবী" in lower -> TopClothingStyle.PUNJABI
            "শাড়ি" in lower || "শাড়ী" in lower || (isTeacher && isFemale) -> TopClothingStyle.SAREE
            "সালোয়ার" in lower || "কামিজ" in lower -> TopClothingStyle.SALWAR_KAMEEZ
            "ফতুয়া" in lower || isShopkeeper || isFisherman -> TopClothingStyle.FOTUA
            "হুডি" in lower -> TopClothingStyle.HOODIE
            "জ্যাকেট" in lower || "কোট" in lower -> TopClothingStyle.JACKET
            "ইউনিফর্ম" in lower || isPolice || isStudent -> TopClothingStyle.UNIFORM
            ("শার্ট" in lower && "টি-শার্ট" !in lower) || isTeacher -> TopClothingStyle.SHIRT
            "টি-শার্ট" in lower || "গেঞ্জি" in lower -> TopClothingStyle.TSHIRT
            "ড্রেস" in lower || "ফ্রক" in lower -> TopClothingStyle.DRESS
            else -> null
        }
        val bottomStyle = when {
            "লুঙ্গি" in lower -> BottomClothingStyle.LUNGI
            "পায়জামা" in lower -> BottomClothingStyle.PAJAMA
            "স্কার্ট" in lower -> BottomClothingStyle.SKIRT
            "শর্টস" in lower || "হাফপ্যান্ট" in lower -> BottomClothingStyle.SHORTS
            "শাড়ি" in lower -> BottomClothingStyle.SAREE_DRAPE
            "প্যান্ট" in lower -> BottomClothingStyle.PANTS
            else -> null
        }

        // Detect colors near outfit or anywhere in clause
        val mentionedColor = colorKeywords.firstOrNull { (keys, _) -> keys.any { it in lower } }?.second
        val hatStyle = when {
            "মাথাল" in lower -> HatStyle.MATHAL
            "নামাজি টুপি" in lower || ("টুপি" in lower && (isElder || topStyle == TopClothingStyle.PUNJABI)) -> HatStyle.TUPI
            "হেলমেট" in lower -> HatStyle.HELMET
            "হ্যাট" in lower -> HatStyle.FEDORA
            "ক্যাপ" in lower || "টুপি" in lower -> HatStyle.CAP
            else -> null
        }
        val glassesStyle = when {
            "সানগ্লাস" in lower || "রোদচশমা" in lower || "কালো চশমা" in lower -> GlassesStyle.SUNGLASSES
            "গোল চশমা" in lower -> GlassesStyle.ROUND
            "চশমা" in lower -> GlassesStyle.SQUARE
            "মাস্ক" in lower -> GlassesStyle.HERO_MASK
            else -> null
        }
        val accessory = when {
            "ব্যাগ" in lower || "ব্যাকপ্যাক" in lower -> BodyAccessory.BACKPACK
            "কেপ" in lower || isHero -> BodyAccessory.CAPE
            "স্কার্ফ" in lower || "ওড়না" in lower -> BodyAccessory.SCARF
            "ঘড়ি" in lower -> BodyAccessory.WATCH
            else -> null
        }
        val hairStyle = when {
            "টাক" in lower -> HairStyle.BALD
            "কোঁকড়ানো" in lower -> HairStyle.CURLY
            "লম্বা চুল" in lower -> HairStyle.LONG
            "ঝুঁটি" in lower || "পনিটেইল" in lower -> HairStyle.PONYTAIL
            "বব" in lower -> HairStyle.BOB
            "স্পাইকি" in lower -> HairStyle.SPIKY
            else -> null
        }
        val hairColor = when {
            "সাদা চুল" in lower || "পাকা চুল" in lower || isElder -> 0xFFE2E8F0
            "সোনালি চুল" in lower -> 0xFFD97706
            else -> null
        }
        val heightScale = when {
            "লম্বা" in lower -> 1.12f
            "খাটো" in lower || isChild -> 0.84f
            else -> 1.0f
        }
        val widthScale = when {
            "মোটা" in lower || "গোলুমোলু" in lower -> 1.18f
            "চিকন" in lower || "পাতলা" in lower -> 0.88f
            else -> 1.0f
        }
        val bodyShape = when {
            "মোটা" in lower || "গোলুমোলু" in lower -> BodyShape.ROUND
            "চিকন" in lower || "পাতলা" in lower -> BodyShape.SLIM
            isHero || isPolice -> BodyShape.ATHLETIC
            else -> null
        }
        val style = when {
            isChild -> CharacterStyle.CHIBI
            isHero -> CharacterStyle.COMIC_HERO
            "অ্যানিমে" in lower -> CharacterStyle.ANIME_LITE
            else -> CharacterStyle.MODERN_2D
        }
        val roleLabel = when {
            explicitName != null -> explicitName
            isTeacher && isFemale -> "শিক্ষিকা"
            isTeacher -> "শিক্ষক"
            isShopkeeper -> "দোকানদার"
            isFisherman -> "জেলে"
            isElder && isFemale -> "দাদিমা"
            isElder -> "বৃদ্ধ দাদু"
            isChild -> "ছোট্ট শিশু"
            isPolice -> "অফিসার"
            isDoctor -> "ডাক্তার"
            isFarmer -> "কৃষক"
            isStudent && isFemale -> "ছাত্রী"
            isStudent -> "ছাত্র"
            isHero -> "সুপারহিরো"
            isFemale -> "মায়া"
            else -> null
        }

        val defaultExpr = detectExpression(lower) ?: when {
            "হাসিখুশি" in lower || "উৎফুল্ল" in lower -> FacialExpression.SMILE
            "গম্ভীর" in lower || "শান্ত" in lower -> FacialExpression.NEUTRAL
            "দুষ্টু" in lower || "খুশি" in lower -> FacialExpression.LAUGH
            else -> null
        }

        return CharacterLookSpec(
            explicitName = explicitName,
            baseRole = roleLabel,
            isFemale = isFemale,
            isChild = isChild,
            isElder = isElder,
            isHero = isHero,
            isPolice = isPolice,
            isDoctor = isDoctor,
            isFarmer = isFarmer,
            isStudent = isStudent,
            heightScale = heightScale,
            widthScale = widthScale,
            bodyShape = bodyShape,
            hairStyle = hairStyle,
            hairColorHex = hairColor,
            topStyle = topStyle,
            topColorHex = mentionedColor,
            bottomStyle = bottomStyle,
            hatStyle = hatStyle,
            glassesStyle = glassesStyle,
            accessory = accessory,
            style = style,
            defaultExpression = defaultExpr
        )
    }

    /**
     * Finds the closest matching existing library character and applies any spoken
     * customization (outfit, colors, glasses, hat, hair, body build), creating a distinct
     * standalone CartoonCharacter so per-character layers stay completely independent.
     */
    fun resolveOrBuildCharacter(
        spec: CharacterLookSpec,
        library: List<CartoonCharacter>,
        excludeIds: Set<String> = emptySet(),
        fallbackIndex: Int = 0,
        allowCreateCustom: Boolean = true
    ): CartoonCharacter {
        val pool = library.filterNot { it.id in excludeIds }.ifEmpty { library }

        // Match by name or archetype first
        val base = spec.explicitName?.let { exp ->
            pool.firstOrNull { it.name.contains(exp, ignoreCase = true) }
        } ?: when {
            spec.isElder && spec.isFemale -> pool.firstOrNull { it.id == "char_dadi" }
            spec.isElder -> pool.firstOrNull { it.id == "char_dada" }
            spec.isChild -> pool.firstOrNull { it.id == "char_pip" }
            spec.isPolice -> pool.firstOrNull { it.id == "char_kabir" }
            spec.isDoctor -> pool.firstOrNull { it.id == "char_tariq" }
            spec.isFarmer -> pool.firstOrNull { it.id == "char_farmer_rahim" }
            spec.isStudent && spec.isFemale -> pool.firstOrNull { it.id == "char_student_tuli" }
            spec.isStudent -> pool.firstOrNull { it.id == "char_student_rafiq" }
            spec.isHero -> pool.firstOrNull { it.id == "char_nova" }
            spec.isFemale -> pool.firstOrNull {
                it.id in setOf("char_nadia", "char_maya", "char_sara", "char_rina", "char_student_tuli")
            }
            else -> null
        } ?: pool.getOrNull(fallbackIndex % pool.size.coerceAtLeast(1))
        ?: CartoonCharacter(id = "custom_hero_${UUID.randomUUID().toString().take(5)}", name = "আরিফ")

        if (!allowCreateCustom && !spec.hasCustomLookTraits()) return base

        val needsCustomClone = spec.hasCustomLookTraits()
        if (!needsCustomClone) return base

        val nextTop = spec.topStyle ?: base.clothing.topStyle
        val nextBottom = spec.bottomStyle ?: when (nextTop) {
            TopClothingStyle.PUNJABI -> BottomClothingStyle.PAJAMA
            TopClothingStyle.SAREE -> BottomClothingStyle.SAREE_DRAPE
            TopClothingStyle.DRESS -> BottomClothingStyle.NONE
            TopClothingStyle.FOTUA -> BottomClothingStyle.LUNGI
            else -> base.clothing.bottomStyle
        }

        val customLabel = spec.explicitName
            ?: spec.baseRole
            ?: base.name.substringBefore(" (")

        return base.copy(
            id = if (spec.hasCustomLookTraits()) "voice_char_${UUID.randomUUID().toString().take(6)}" else base.id,
            name = customLabel,
            style = if (spec.isChild || spec.isHero) spec.style else base.style,
            hair = base.hair.copy(
                style = spec.hairStyle ?: if (spec.isFemale && base.hair.style == HairStyle.SHORT) HairStyle.LONG else base.hair.style,
                colorHex = spec.hairColorHex ?: base.hair.colorHex
            ),
            body = base.body.copy(
                heightScale = if (spec.heightScale != 1.0f) spec.heightScale else base.body.heightScale,
                widthScale = if (spec.widthScale != 1.0f) spec.widthScale else base.body.widthScale,
                bodyShape = spec.bodyShape ?: base.body.bodyShape
            ),
            clothing = base.clothing.copy(
                topStyle = nextTop,
                topColorHex = spec.topColorHex ?: base.clothing.topColorHex,
                bottomStyle = nextBottom,
                hatStyle = spec.hatStyle ?: base.clothing.hatStyle,
                glassesStyle = spec.glassesStyle ?: base.clothing.glassesStyle,
                accessory = spec.accessory ?: base.clothing.accessory
            ),
            isTemplate = false
        )
    }

    private data class CastEntry(
        val model: CartoonCharacter,
        val defaultExpression: FacialExpression? = null
    )

    private enum class ClauseRole {
        STAGE_ENV,
        STAGE_CAM_SFX,
        STAGE_POS_POSE,
        DIALOGUE_OR_ACTION
    }

    private data class StoryClause(
        val speakerName: String? = null,
        val text: String,
        val role: ClauseRole = ClauseRole.DIALOGUE_OR_ACTION,
        val spokenQuote: String? = null
    )

    private data class ScreenplaySceneBlock(
        val explicitTitle: String? = null,
        val explicitDurationMs: Long? = null,
        val clauses: List<StoryClause>,
        val fullSceneText: String
    )

    /**
     * Full AI-like Multi-Scene Narrative Story & 5–10 Minute Movie Builder.
     * Supports both natural free-form spoken Bengali AND structured scene-by-scene
     * movie screenplays ("চরিত্র:" cast definitions, "দৃশ্য ১:", "নাম: সংলাপ/কাজ"),
     * plus offline ProceduralSceneSynthesizer for any world not in built-in presets.
     */
    fun buildStoryProjectFromVoice(
        spokenStory: String,
        availableCharacters: List<CartoonCharacter>,
        fps: Int = 24
    ): VoiceStoryBuildResult {
        val raw = spokenStory.trim().ifBlank {
            "একটা চরিত্র আসবে আস্তে আস্তে হাঁটবে পরে আরেকটা চরিত্র আসবে তার মুখোমুখি দাঁড়াবে কথা বলবে উত্তর দিবে একে অপরকে বিদায় দিবে চলে গেল"
        }
        val targetDurationMs = detectTargetDurationMs(raw.lowercase())

        val createdCharacters = mutableListOf<CartoonCharacter>()
        val usedLibraryIds = mutableSetOf<String>()
        val (castRegistry, scriptBody) = extractCastRegistryAndBody(
            raw = raw,
            library = availableCharacters,
            usedLibraryIds = usedLibraryIds,
            createdCharacters = createdCharacters
        )
        val sceneBlocks = parseScreenplayBlocks(scriptBody, raw.lowercase())
        preScanScreenplayCast(
            sceneBlocks = sceneBlocks,
            library = availableCharacters,
            usedLibraryIds = usedLibraryIds,
            createdCharacters = createdCharacters,
            castRegistry = castRegistry
        )

        val builtScenes = mutableListOf<StudioScene>()
        val breakdownSteps = mutableListOf<String>()

        var primaryHeroModel: CartoonCharacter? = castRegistry.values.firstOrNull()?.model
        var heroCarriedPropType: PropType? = null
        var previousBackground: SceneBackground? = null

        sceneBlocks.forEachIndexed { sceneIdx, block ->
            val chunkText = block.fullSceneText
            val chunkLower = chunkText.lowercase()
            val lighting = detectLighting(chunkLower) ?: LightingMood.DAYLIGHT
            val weather = detectWeather(chunkLower) ?: WeatherType.CLEAR
            val presetBg = detectBackground(chunkLower)
            val requiresProc = ProceduralSceneSynthesizer.requiresProceduralSynthesis(chunkLower)

            val bg: SceneBackground
            val procSpec: ProceduralSceneSpec?
            if (requiresProc || presetBg == null) {
                procSpec = ProceduralSceneSynthesizer.synthesizeFromDescription(chunkText, lighting)
                bg = SceneBackground.DYNAMIC_PROCEDURAL
            } else {
                procSpec = null
                bg = presetBg
            }

            val sceneBuilder = MutableSceneTimeline(
                sceneIndex = sceneIdx,
                background = bg,
                proceduralSpec = procSpec,
                lighting = lighting,
                weather = weather,
                library = availableCharacters,
                usedLibraryIds = usedLibraryIds,
                createdCharacters = createdCharacters,
                castRegistry = castRegistry,
                sceneSpeakerNames = block.clauses.mapNotNull { it.speakerName }.distinct(),
                initialHeroCarriedProp = heroCarriedPropType
            )

            // Carry primary hero into subsequent free-form scenes only when script has no explicit cast/speakers
            val hasExplicitSpeakers = block.clauses.any { it.speakerName != null }
            val hasScriptCast = castRegistry.isNotEmpty()
            val switchesToSeparateSetting = sceneIdx > 0 &&
                (bg == SceneBackground.CLASSROOM || bg == SceneBackground.BD_TEA_STALL) &&
                ("শিক্ষিকা" in chunkLower || "শিক্ষক" in chunkLower || "চায়ের দোকান" in chunkLower) &&
                primaryHeroModel != null &&
                primaryHeroModel.name !in chunkText
            val carriedHero = primaryHeroModel
            if (sceneIdx > 0 && !hasExplicitSpeakers && !hasScriptCast && carriedHero != null && !switchesToSeparateSetting) {
                sceneBuilder.addExistingHero(carriedHero, startX = 0.24f, facingRight = true, startMs = 0L)
                heroCarriedPropType?.let { sceneBuilder.attachHeroCarriedProp(0, it, 0L) }
            }

            block.clauses.forEach { clause ->
                sceneBuilder.applyStoryClause(clause)
            }

            if (sceneIdx == 0 && primaryHeroModel == null) {
                primaryHeroModel = sceneBuilder.firstHeroModel()
            }
            sceneBuilder.latestHeroCarriedProp()?.let { heroCarriedPropType = it }

            val finishedScene = sceneBuilder.finalizeScene(
                title = block.explicitTitle?.takeIf { it.isNotBlank() }
                    ?: buildSceneTitle(sceneIdx, bg, procSpec, previousBackground),
                explicitDurationMs = block.explicitDurationMs
            )
            previousBackground = bg
            builtScenes += finishedScene
        }

        val finalScenes = if (targetDurationMs != null && builtScenes.isNotEmpty()) {
            scaleProjectToTargetDuration(builtScenes, targetDurationMs)
        } else {
            builtScenes
        }

        finalScenes.forEachIndexed { sceneIdx, sc ->
            val bgDesc = sc.proceduralSpec?.themeLabel ?: sc.background.label
            breakdownSteps += "দৃশ্য ${sceneIdx + 1} ($bgDesc): ${sc.characters.size} জন চরিত্র, ${sc.motionClips.size}টি অ্যাকশন, ${sc.props.size}টি প্রপ, ${"%.1f".format(sc.durationMs / 1000f)} সে."
        }

        val projName = "ভয়েস AI গল্প: ${raw.take(22).trim()}"
        val project = AnimationProject(
            id = UUID.randomUUID().toString(),
            name = projName,
            description = raw,
            fps = fps,
            aspectRatio = ExportAspectRatio.LANDSCAPE_16_9,
            activeSceneIndex = 0,
            scenes = finalScenes
        )

        val totalSec = finalScenes.sumOf { it.durationMs } / 1000f
        val summary = "${finalScenes.size}টি দৃশ্য (${"%.1f".format(totalSec)} সে.), ${finalScenes.sumOf { it.characters.size }}টি চরিত্র ও ${finalScenes.sumOf { it.motionClips.size }}টি অ্যাকশন তৈরি হয়েছে।"
        return VoiceStoryBuildResult(
            project = project,
            createdCharacters = createdCharacters,
            breakdownSteps = breakdownSteps,
            summary = summary
        )
    }

    private fun extractCastRegistryAndBody(
        raw: String,
        library: List<CartoonCharacter>,
        usedLibraryIds: MutableSet<String>,
        createdCharacters: MutableList<CartoonCharacter>
    ): Pair<MutableMap<String, CastEntry>, String> {
        val registry = linkedMapOf<String, CastEntry>()
        val lines = raw.lines()
        val bodyLines = mutableListOf<String>()

        val castHeaderRegex = Regex("""^\s*(?:চরিত্র\s*(?:তালিকা)?|characters?|cast)\s*[:ঃ]?\s*$""", RegexOption.IGNORE_CASE)
        val sceneHeaderRegex = Regex("""^\s*(?:দৃশ্য|scene)\s*[০-৯0-9]+.*$""", RegexOption.IGNORE_CASE)
        val castEntryRegex = Regex("""^\s*([^:\-—ঃ\n]{1,26})\s*[:\-—ঃ]\s*(.+)$""")

        var inCastBlock = false
        for (line in lines) {
            val trimmed = line.trim()
            if (castHeaderRegex.matches(trimmed)) {
                inCastBlock = true
                continue
            }
            if (inCastBlock) {
                if (trimmed.isBlank() || sceneHeaderRegex.matches(trimmed)) {
                    inCastBlock = false
                    if (trimmed.isNotBlank()) bodyLines += line
                    continue
                }
                val m = castEntryRegex.matchEntire(trimmed)
                if (m != null) {
                    val name = m.groupValues[1].trim()
                    val desc = m.groupValues[2].trim()
                    val spec = parseCharacterSpec(desc, desc.lowercase(), overrideName = name)
                    val model = resolveOrBuildCharacter(
                        spec = spec,
                        library = library,
                        excludeIds = usedLibraryIds,
                        fallbackIndex = registry.size,
                        allowCreateCustom = true
                    )
                    usedLibraryIds += model.id
                    if (!model.isTemplate && createdCharacters.none { it.id == model.id }) {
                        createdCharacters += model
                    }
                    registry[name.lowercase()] = CastEntry(model, spec.defaultExpression)
                } else {
                    inCastBlock = false
                    bodyLines += line
                }
            } else {
                bodyLines += line
            }
        }
        return registry to bodyLines.joinToString("\n").trim().ifBlank { raw }
    }

    private fun isGroupSpeakerToken(low: String): Boolean =
        low in setOf("সবাই", "সবাই একসাথে", "সকলে", "সবাই মিলে", "সবজন", "সবাই মিলে একসাথে", "everyone", "all")

    private fun normalizeVoiceSpeakerLabel(rawLabel: String): String? {
        val trimmed = rawLabel.trim()
        if (trimmed.isBlank()) return null
        val voWithInner = Regex(
            """^\s*(?:ভয়েস[\s\-]*ওভার|নেপথ্য(?:\s*কণ্ঠ)?|কথক|narrator|voice[\s\-]*over)\s*\(([^)]+)\)\s*$""",
            RegexOption.IGNORE_CASE
        ).matchEntire(trimmed)
        if (voWithInner != null) {
            return voWithInner.groupValues[1].trim().takeIf { it.isNotBlank() }
        }
        val bareVo = Regex(
            """^\s*(?:ভয়েস[\s\-]*ওভার|নেপথ্য(?:\s*কণ্ঠ)?|কথক|narrator|voice[\s\-]*over)\s*$""",
            RegexOption.IGNORE_CASE
        ).matches(trimmed)
        if (bareVo) return null
        val parenCleaned = trimmed.substringBefore(" (").trim()
        return parenCleaned.takeIf { it.isNotBlank() && isMetaSectionLabel(it) == null }
    }

    private fun splitSpeakerNames(rawLabel: String): List<String> {
        val normalized = normalizeVoiceSpeakerLabel(rawLabel) ?: return emptyList()
        if (isGroupSpeakerToken(normalized.lowercase())) return emptyList()
        return normalized.split(Regex("""\s*(?:,|\s+ও\s+|\s+এবং\s+|&)\s*"""))
            .mapNotNull { normalizeVoiceSpeakerLabel(it) }
            .filter { !isGroupSpeakerToken(it.lowercase()) }
            .distinct()
    }

    private fun preScanScreenplayCast(
        sceneBlocks: List<ScreenplaySceneBlock>,
        library: List<CartoonCharacter>,
        usedLibraryIds: MutableSet<String>,
        createdCharacters: MutableList<CartoonCharacter>,
        castRegistry: MutableMap<String, CastEntry>
    ) {
        val discoveredNames = linkedSetOf<String>()
        sceneBlocks.forEach { block ->
            block.clauses.forEach { cl ->
                cl.speakerName?.let { raw ->
                    discoveredNames += splitSpeakerNames(raw)
                }
            }
        }
        if (discoveredNames.isEmpty()) return

        val lookClauses = sceneBlocks.flatMap { it.clauses }.filter {
            it.role == ClauseRole.STAGE_POS_POSE || it.role == ClauseRole.DIALOGUE_OR_ACTION
        }

        discoveredNames.forEach { name ->
            val key = name.lowercase()
            if (key in castRegistry) return@forEach

            // Gather specific outfit/description clauses mentioning this character across all scenes
            val descriptorParts = mutableListOf<String>()
            lookClauses.forEach { cl ->
                if (cl.speakerName == name) {
                    // Only take non-quoted parenthetical/action hints if not a group monologue
                    val parenNotes = Regex("""\(([^)]+)\)""").findAll(cl.text).map { it.groupValues[1] }.joinToString(" ")
                    if (parenNotes.isNotBlank()) descriptorParts += parenNotes
                } else if (cl.role == ClauseRole.STAGE_POS_POSE || cl.speakerName == null) {
                    // Split into sentences and keep only sentences specifically describing this character (without other cast names bleeding traits)
                    cl.text.split("।", ";").forEach { sentence ->
                        val sTrim = sentence.trim()
                        val sLow = sTrim.lowercase()
                        if (sTrim.isNotBlank() && key in sLow) {
                            val otherNamesPresent = discoveredNames.any { other ->
                                !other.equals(name, ignoreCase = true) && other.lowercase() in sLow
                            }
                            if (!otherNamesPresent) {
                                descriptorParts += sTrim
                            }
                        }
                    }
                }
            }
            val combinedDesc = descriptorParts.distinct().joinToString(" । ").ifBlank { name }
            val spec = parseCharacterSpec(combinedDesc, combinedDesc.lowercase(), overrideName = name)
            val model = resolveOrBuildCharacter(
                spec = spec,
                library = library,
                excludeIds = usedLibraryIds,
                fallbackIndex = castRegistry.size,
                allowCreateCustom = true
            )
            usedLibraryIds += model.id
            if (!model.isTemplate && createdCharacters.none { it.id == model.id }) {
                createdCharacters += model
            }
            castRegistry[key] = CastEntry(model, spec.defaultExpression)
        }
    }

    private fun isMetaSectionLabel(label: String): ClauseRole? {
        val l = label.trim().lowercase()
        return when {
            l in setOf("পরিবেশ ও আলো", "পরিবেশ", "আলো ও পরিবেশ", "আলো", "সময় ও পরিবেশ", "সেটিং", "environment", "setting") ->
                ClauseRole.STAGE_ENV
            l in setOf("ক্যামেরা ও সাউন্ড", "ক্যামেরা", "সাউন্ড", "শব্দ", "আবহ", "camera", "sound", "audio") ->
                ClauseRole.STAGE_CAM_SFX
            l in setOf("কে কোথায় ও হাত-ভঙ্গি", "কে কোথায়", "অবস্থান ও ভঙ্গি", "অবস্থান", "হাত-ভঙ্গি", "staging", "blocking") ->
                ClauseRole.STAGE_POS_POSE
            l in setOf("সংলাপ ও কাজ", "সংলাপ", "কথোপকথন", "অ্যাকশন", "dialogue", "dialogues") ->
                ClauseRole.DIALOGUE_OR_ACTION
            else -> null
        }
    }

    private fun extractQuotedSpeech(content: String): String? {
        val m = Regex("""[“"‘']([^”"’'\n]{2,})[”"’']""").find(content)
        return m?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun parseTimeSpanDurationMs(spanText: String?): Long? {
        if (spanText.isNullOrBlank()) return null
        val norm = normalizeBengaliDigits(spanText)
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

    private fun normalizeBengaliDigits(text: String): String = text.map { ch ->
        when (ch) {
            '০' -> '0'; '১' -> '1'; '২' -> '2'; '৩' -> '3'; '৪' -> '4'
            '৫' -> '5'; '৬' -> '6'; '৭' -> '7'; '৮' -> '8'; '৯' -> '9'
            else -> ch
        }
    }.joinToString("")

    private fun parseScreenplayBlocks(body: String, fullLower: String): List<ScreenplaySceneBlock> {
        val sceneHeaderRegex = Regex(
            """^\s*(?:দৃশ্য|scene)\s*([০-৯0-9]+)\s*(?:\(([^)]*)\))?\s*(?:[:ঃ\-—]\s*(.*)|\s+(.*))?$""",
            RegexOption.IGNORE_CASE
        )
        val speakerLineRegex = Regex("""^\s*([^:\nঃ]{1,36})\s*[:ঃ]\s*(.*)$""")
        val lines = body.lines()
        val hasExplicitScenes = lines.any { sceneHeaderRegex.matches(it.trim()) }

        fun parseSceneLinesIntoClauses(actionLines: List<String>, fallbackSetting: String?): List<StoryClause> {
            val clauses = mutableListOf<StoryClause>()
            var activeRole = ClauseRole.DIALOGUE_OR_ACTION

            for (rawLine in actionLines) {
                val l = rawLine.trim()
                if (l.isBlank() || isPureDurationMetaClause(l.lowercase())) continue
                val m = speakerLineRegex.matchEntire(l)
                if (m != null) {
                    val label = m.groupValues[1].trim()
                    val content = m.groupValues[2].trim()
                    val sectionSwitch = isMetaSectionLabel(label)
                    if (sectionSwitch != null) {
                        activeRole = sectionSwitch
                        if (content.isNotBlank()) {
                            clauses += StoryClause(
                                speakerName = null,
                                text = content,
                                role = sectionSwitch
                            )
                        }
                        continue
                    }

                    // Skip anything resembling scene/cast meta if malformed
                    if (label.lowercase().startsWith("দৃশ্য") || label.lowercase().startsWith("scene")) continue

                    val quote = extractQuotedSpeech(content)
                    val normalizedSpeaker = if (isGroupSpeakerToken(label.lowercase())) {
                        label
                    } else {
                        normalizeVoiceSpeakerLabel(label)
                    }

                    if (activeRole == ClauseRole.STAGE_POS_POSE && quote == null) {
                        // Blocking/pose line: keep whole description intact per actor without splitting
                        clauses += StoryClause(
                            speakerName = normalizedSpeaker,
                            text = content.ifBlank { "দাঁড়িয়ে থাকবে" },
                            role = ClauseRole.STAGE_POS_POSE,
                            spokenQuote = null
                        )
                    } else if (quote != null) {
                        // Spoken dialogue line with optional stage note in parentheses
                        clauses += StoryClause(
                            speakerName = normalizedSpeaker,
                            text = content,
                            role = ClauseRole.DIALOGUE_OR_ACTION,
                            spokenQuote = quote
                        )
                    } else {
                        splitIntoStoryClauses(content).forEach { sub ->
                            clauses += StoryClause(
                                speakerName = normalizedSpeaker,
                                text = sub,
                                role = ClauseRole.DIALOGUE_OR_ACTION
                            )
                        }
                    }
                } else {
                    if (activeRole == ClauseRole.STAGE_ENV || activeRole == ClauseRole.STAGE_CAM_SFX) {
                        clauses += StoryClause(speakerName = null, text = l, role = activeRole)
                    } else {
                        splitIntoStoryClauses(l).forEach { sub ->
                            clauses += StoryClause(speakerName = null, text = sub, role = activeRole)
                        }
                    }
                }
            }
            return clauses.ifEmpty {
                listOf(StoryClause(null, fallbackSetting ?: "দৃশ্য", ClauseRole.DIALOGUE_OR_ACTION))
            }
        }

        if (!hasExplicitScenes) {
            val hasSpeakerLines = lines.any {
                val t = it.trim()
                t.isNotBlank() && !isPureDurationMetaClause(t.lowercase()) && speakerLineRegex.matches(t)
            }
            if (hasSpeakerLines) {
                val clauses = parseSceneLinesIntoClauses(lines.map { it.trim() }, body)
                if (clauses.isNotEmpty()) {
                    return listOf(
                        ScreenplaySceneBlock(
                            explicitTitle = null,
                            explicitDurationMs = null,
                            clauses = clauses,
                            fullSceneText = clauses.joinToString(" । ") { it.text }
                        )
                    )
                }
            }
            val rawClauses = splitIntoStoryClauses(body)
            val sceneChunks = groupClausesIntoScenes(rawClauses, fullLower)
            return sceneChunks.map { chunk ->
                ScreenplaySceneBlock(
                    explicitTitle = null,
                    explicitDurationMs = null,
                    clauses = chunk.map { StoryClause(null, it) },
                    fullSceneText = chunk.joinToString(" । ")
                )
            }
        }

        // Structured Multi-Scene Screenplay Mode ("দৃশ্য ১ (০:০০ – ০:১৫): ...", "দৃশ্য ২: ...")
        data class RawSceneAcc(
            val title: String,
            val headerSetting: String?,
            val explicitDurationMs: Long?,
            val lines: MutableList<String>
        )
        val blocks = mutableListOf<RawSceneAcc>()
        var current: RawSceneAcc? = null

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isBlank()) continue
            val hMatch = sceneHeaderRegex.matchEntire(trimmed)
            if (hMatch != null) {
                val num = hMatch.groupValues[1]
                val timeSpan = hMatch.groupValues[2].trim().takeIf { it.isNotBlank() }
                val durMs = parseTimeSpanDurationMs(timeSpan)
                val rest = (hMatch.groupValues[3].ifBlank { hMatch.groupValues[4] }).trim()
                val title = if (rest.isNotBlank()) "দৃশ্য $num: $rest" else "দৃশ্য $num"
                current = RawSceneAcc(title, rest.takeIf { it.isNotBlank() }, durMs, mutableListOf())
                blocks += current
            } else {
                if (current == null) {
                    current = RawSceneAcc("দৃশ্য ১", null, null, mutableListOf())
                    blocks += current
                }
                current.lines += trimmed
            }
        }

        return blocks.map { acc ->
            val actionLines = buildList {
                acc.headerSetting?.let { setting ->
                    if (acc.lines.isEmpty() || detectMotionPreset(setting.lowercase()) != null) {
                        add(setting)
                    }
                }
                addAll(acc.lines)
            }
            val clauses = parseSceneLinesIntoClauses(actionLines, acc.headerSetting ?: acc.title)
            val fullTextParts = buildList {
                acc.headerSetting?.let { add(it) }
                addAll(acc.lines)
            }
            ScreenplaySceneBlock(
                explicitTitle = acc.title,
                explicitDurationMs = acc.explicitDurationMs,
                clauses = clauses,
                fullSceneText = fullTextParts.joinToString(" । ")
            )
        }
    }

    fun detectTargetDurationMs(lower: String): Long? {
        val normalized = lower.map { ch ->
            when (ch) {
                '০' -> '0'
                '১' -> '1'
                '২' -> '2'
                '৩' -> '3'
                '৪' -> '4'
                '৫' -> '5'
                '৬' -> '6'
                '৭' -> '7'
                '৮' -> '8'
                '৯' -> '9'
                else -> ch
            }
        }.joinToString("")

        val secMatch = Regex("""(\d+(?:\s*(?:[-–]|বা|থেকে)\s*\d+)*)\s*(?:সেকেন্ড|সে\.|sec|seconds?)""")
            .find(normalized)
        if (secMatch != null) {
            val nums = Regex("""\d+""").findAll(secMatch.groupValues[1]).mapNotNull { it.value.toLongOrNull() }.toList()
            val sec = nums.lastOrNull()
            if (sec != null && sec in 4L..600L) {
                return sec * 1000L
            }
        }
        val minMatch = Regex("""(\d+(?:\s*(?:[-–]|বা|থেকে)\s*\d+)*)\s*(?:মিনিট|min|minutes?)""")
            .find(normalized)
        if (minMatch != null) {
            val nums = Regex("""\d+""").findAll(minMatch.groupValues[1]).mapNotNull { it.value.toLongOrNull() }.toList()
            val min = nums.lastOrNull()
            if (min != null && min in 1L..10L) {
                return min * 60_000L
            }
        }
        return null
    }

    private fun scaleProjectToTargetDuration(scenes: List<StudioScene>, targetTotalMs: Long): List<StudioScene> {
        val rawTotal = scenes.sumOf { it.durationMs }.coerceAtLeast(1L)
        if (kotlin.math.abs(targetTotalMs - rawTotal) <= 400L) return scenes

        val factor = targetTotalMs.toDouble() / rawTotal.toDouble()
        var accumulatedMs = 0L

        return scenes.mapIndexed { idx, scene ->
            val targetDur = if (idx == scenes.lastIndex) {
                (targetTotalMs - accumulatedMs).coerceAtLeast(1500L)
            } else {
                (scene.durationMs * factor).toLong().coerceAtLeast(1500L)
            }
            accumulatedMs += targetDur
            val sceneScale = targetDur.toDouble() / scene.durationMs.coerceAtLeast(1L).toDouble()
            fun st(t: Long): Long = (t * sceneScale).toLong().coerceIn(0L, targetDur)

            val lastKfTimeByKey = mutableMapOf<Pair<String, KeyframeTargetType>, Pair<Long, Long>>()
            val scaledKeyframes = scene.keyframes.sortedBy { it.timeMs }.map { kf ->
                val key = kf.targetId to kf.targetType
                val prev = lastKfTimeByKey[key]
                val scaledTime = if (prev != null && prev.first + 1L == kf.timeMs) {
                    (prev.second + 1L).coerceAtMost(targetDur)
                } else {
                    st(kf.timeMs)
                }
                lastKfTimeByKey[key] = kf.timeMs to scaledTime
                kf.copy(timeMs = scaledTime)
            }

            val scaledMotions = scene.motionClips.map { clip ->
                val s = st(clip.startTimeMs)
                val e = st(clip.endTimeMs).coerceAtLeast((s + 220L).coerceAtMost(targetDur))
                clip.copy(startTimeMs = s, endTimeMs = e)
            }
            val scaledFaces = scene.faceClips.map { fc ->
                val s = st(fc.startTimeMs)
                val e = st(fc.endTimeMs).coerceAtLeast((s + 220L).coerceAtMost(targetDur))
                fc.copy(startTimeMs = s, endTimeMs = e)
            }
            val scaledChars = scene.characters.map { ch ->
                val s = st(ch.startTimeMs)
                val rawEnd = ch.endTimeMs
                val newEnd = when {
                    rawEnd == null -> targetDur
                    rawEnd >= scene.durationMs - 80L -> targetDur
                    else -> st(rawEnd).coerceAtLeast((s + 300L).coerceAtMost(targetDur))
                }
                ch.copy(startTimeMs = s, endTimeMs = newEnd)
            }
            val scaledProps = scene.props.map { prop ->
                val s = st(prop.startTimeMs)
                val rawEnd = prop.endTimeMs
                val newEnd = when {
                    rawEnd == null -> targetDur
                    rawEnd >= scene.durationMs - 80L -> targetDur
                    else -> st(rawEnd).coerceAtLeast((s + 250L).coerceAtMost(targetDur))
                }
                prop.copy(startTimeMs = s, endTimeMs = newEnd)
            }
            val scaledCuts = scene.cameraCuts.map { cut ->
                val s = st(cut.startTimeMs)
                val e = st(cut.endTimeMs).coerceAtLeast((s + 220L).coerceAtMost(targetDur))
                cut.copy(startTimeMs = s, endTimeMs = e)
            }
            val scaledAudio = scene.audioClips.map { audio ->
                val s = st(audio.startTimeMs)
                val maxClipDur = (targetDur - s).coerceAtLeast(350L)
                val scaledTrim = (audio.trimEndMs * sceneScale).toLong().coerceIn(300L, minOf(audio.originalDurationMs.coerceAtLeast(300L), maxClipDur))
                audio.copy(startTimeMs = s, trimEndMs = scaledTrim)
            }

            scene.copy(
                durationMs = targetDur,
                characters = scaledChars,
                props = scaledProps,
                motionClips = scaledMotions,
                faceClips = scaledFaces,
                audioClips = scaledAudio,
                cameraCuts = scaledCuts,
                keyframes = scaledKeyframes
            )
        }
    }

    private fun buildSceneTitle(
        idx: Int,
        bg: SceneBackground,
        procSpec: ProceduralSceneSpec?,
        prev: SceneBackground?
    ): String {
        val label = procSpec?.themeLabel ?: bg.label
        return "দৃশ্য ${idx + 1}: $label"
    }

    private fun isPureDurationMetaClause(lower: String): Boolean {
        return detectTargetDurationMs(lower) != null &&
            detectMotionPreset(lower) == null &&
            detectBackground(lower) == null &&
            !ProceduralSceneSynthesizer.requiresProceduralSynthesis(lower) &&
            !hasCharacterIndicator(lower) &&
            "কথা" !in lower
    }

    private fun splitIntoStoryClauses(raw: String): List<String> {
        var normalized = raw
            .replace("।", "|")
            .replace("\n", "|")
            .replace(";", "|")
            .replace("!", "|")
            .replace("?", "|")
            .replace(",", "|")

        val splitMarkers = listOf(
            "তারপর", "এরপর", "এর পর", "পরে ", "তখন", "হঠাৎ", "শেষে", "অবশেষে", "এবার ",
            "বাড়ি ফিরে", "বাড়িতে ফিরে", "বাসায় ফিরে", "ঘরে ফিরে", "বাড়ি নিয়ে", "বাড়ি আনছে"
        )
        splitMarkers.forEach { marker ->
            normalized = normalized.replace(marker, "|$marker")
        }

        val rawParts = normalized.split("|")
            .map { it.trim() }
            .filter { it.isNotBlank() && !isPureDurationMetaClause(it.lowercase()) }

        val refined = mutableListOf<String>()
        rawParts.forEach { part ->
            if (part.length > 26) {
                var sub = part
                val entryMannerFollows = listOf("আস্তে", "ধীরে", "দ্রুত", "জোরে", "হাঁট", "দৌড়").any { m ->
                    sub.contains("আসবে $m")
                }
                if (!entryMannerFollows) {
                    sub = sub.replace("আসবে ", "আসবে |")
                }
                val locationFollows = sceneLocationTriggers.any { loc -> sub.contains("যাবে $loc") }
                if (!locationFollows) {
                    sub = sub.replace("যাবে ", "যাবে |")
                }
                listOf(
                    "হাঁটবে ", "দাঁড়াবে ", "বলবে ", "দিবে ", "গেল ", "থাকবে ", "হাসবে ", "কাঁদবে ",
                    "বসে আছে ", "ধরছে ", "আনছে ", "কিনবে ", "বানাচ্ছে ", "খাচ্ছে ", "নিচ্ছে "
                ).forEach { verb ->
                    sub = sub.replace(verb, "$verb|")
                }
                sub.split("|")
                    .map { it.trim() }
                    .filter { it.isNotBlank() && !isPureDurationMetaClause(it.lowercase()) }
                    .forEach { refined += it }
            } else {
                refined += part
            }
        }
        return refined.ifEmpty { listOf(raw) }
    }

    private fun groupClausesIntoScenes(clauses: List<String>, fullLower: String): List<List<String>> {
        val groups = mutableListOf<MutableList<String>>()
        var current = mutableListOf<String>()
        var currentBg: SceneBackground? = detectBackground(clauses.firstOrNull()?.lowercase().orEmpty())

        clauses.forEach { clause ->
            val lower = clause.lowercase()
            val explicitBreak = "দৃশ্য ২" in lower || "পরের দৃশ্য" in lower || "দ্বিতীয় দৃশ্য" in lower || "অন্য দৃশ্য" in lower
            val clauseBg = if (ProceduralSceneSynthesizer.requiresProceduralSynthesis(lower)) {
                SceneBackground.DYNAMIC_PROCEDURAL
            } else {
                detectBackground(lower)
            }
            val isTransitionVerb = listOf(
                "যাবে", "গেল", "পৌঁছা", "ঢুক", "এলো", "রওনা", "ফিরে", "ফিরবে",
                "আনছে", "নিয়ে যা", "কিনবে", "বিক্র", "বানাচ্ছে", "আড্ডা", "শিক্ষা দি", "বেচাকেনা"
            ).any { it in lower }
            val isSeqMarker = "তারপর" in lower || "এরপর" in lower || "পরে" in lower || "এবার" in lower
            val bgChanged = clauseBg != null && (
                if (currentBg != null) {
                    clauseBg != currentBg && (isTransitionVerb || isSeqMarker || current.size >= 2)
                } else {
                    (isTransitionVerb || isSeqMarker) && current.size >= 2
                }
                )
            val triggersNewScene = current.isNotEmpty() && (explicitBreak || bgChanged)
            if (triggersNewScene) {
                groups += current
                current = mutableListOf(clause)
                currentBg = clauseBg ?: currentBg
            } else {
                if (currentBg == null && clauseBg != null) currentBg = clauseBg
                current += clause
            }
        }
        if (current.isNotEmpty()) groups += current
        return groups.ifEmpty { listOf(clauses) }
    }

    private class MutableSceneTimeline(
        private val sceneIndex: Int,
        private var background: SceneBackground,
        private var proceduralSpec: ProceduralSceneSpec? = null,
        private var lighting: LightingMood,
        private var weather: WeatherType,
        private val library: List<CartoonCharacter>,
        private val usedLibraryIds: MutableSet<String>,
        private val createdCharacters: MutableList<CartoonCharacter>,
        private val castRegistry: MutableMap<String, CastEntry> = linkedMapOf(),
        private val sceneSpeakerNames: List<String> = emptyList(),
        initialHeroCarriedProp: PropType? = null
    ) {
        private data class ActorTrack(
            val instance: SceneCharacterInstance,
            val model: CartoonCharacter,
            val defaultExpression: FacialExpression? = null,
            var currentX: Float,
            var facingRight: Boolean,
            var endTimeMs: Long? = null
        )

        private val actors = mutableListOf<ActorTrack>()
        private val motionClips = mutableListOf<MotionClip>()
        private val faceClips = mutableListOf<FaceClip>()
        private val audioClips = mutableListOf<AudioClip>()
        private val props = mutableListOf<SceneProp>()
        private val cameraCuts = mutableListOf<CameraCutClip>()
        private val keyframes = mutableListOf<Keyframe>()

        private var cursorMs: Long = 0L
        private var lastActiveActorIdx: Int = 0
        private var lastSpeakerIdx: Int = 0
        private var carriedPropByHero: PropType? = initialHeroCarriedProp
        private var carriedPropStartMs: Long = 0L

        fun firstHeroModel(): CartoonCharacter? = actors.firstOrNull()?.model
        fun latestHeroCarriedProp(): PropType? = carriedPropByHero

        fun attachHeroCarriedProp(actorIdx: Int, propType: PropType, startMs: Long) {
            carriedPropByHero = propType
            carriedPropStartMs = startMs
        }

        fun addExistingHero(
            model: CartoonCharacter,
            startX: Float,
            facingRight: Boolean,
            startMs: Long,
            defaultExpression: FacialExpression? = null
        ): Int {
            val inst = SceneCharacterInstance(
                id = "sc${sceneIndex}_c_${actors.size}_${UUID.randomUUID().toString().take(4)}",
                characterId = model.id,
                name = model.name.substringBefore(" ("),
                x = startX,
                y = 0.77f,
                facingRight = facingRight,
                zOrder = 2 + actors.size,
                startTimeMs = startMs
            )
            actors += ActorTrack(inst, model, defaultExpression, startX, facingRight)
            return actors.lastIndex
        }

        private fun resolveOrSpawnNamedActor(speakerName: String, contextClause: String): Int {
            val cleanName = speakerName.trim()
            val key = cleanName.lowercase()
            actors.forEachIndexed { idx, track ->
                val tLow = track.instance.name.lowercase()
                if (tLow == key) return idx
            }
            actors.forEachIndexed { idx, track ->
                val tLow = track.instance.name.lowercase()
                if (tLow.isNotBlank() && (tLow in key || key in tLow)) return idx
            }
            val posX = when (actors.size) {
                0 -> 0.18f
                1 -> 0.42f
                2 -> 0.64f
                3 -> 0.84f
                else -> (0.24f + (actors.size % 4) * 0.18f).coerceIn(0.14f, 0.88f)
            }
            val facingRight = posX < 0.55f
            val clauseLower = contextClause.lowercase()
            val spawnStartMs = if ("আসবে" in clauseLower || "ঢুক" in clauseLower) cursorMs else 0L
            val reg = castRegistry[key]
            if (reg != null) {
                return addExistingHero(reg.model, posX, facingRight, spawnStartMs, reg.defaultExpression)
            }
            val spec = parseCharacterSpec(contextClause, clauseLower, overrideName = cleanName)
            val model = resolveOrBuildCharacter(
                spec = spec,
                library = library,
                excludeIds = usedLibraryIds,
                fallbackIndex = actors.size + castRegistry.size,
                allowCreateCustom = true
            )
            usedLibraryIds += model.id
            if (!model.isTemplate && createdCharacters.none { it.id == model.id }) {
                createdCharacters += model
            }
            castRegistry[key] = CastEntry(model, spec.defaultExpression)
            return addExistingHero(model, posX, facingRight, spawnStartMs, spec.defaultExpression)
        }

        private fun resolveMultiSpeakerIndices(speakerRaw: String, contextClause: String): List<Int> {
            val clean = speakerRaw.trim()
            val low = clean.lowercase()
            if (isGroupSpeakerToken(low)) {
                if (actors.isEmpty()) {
                    if (castRegistry.isNotEmpty()) {
                        castRegistry.values.take(3).forEach { entry ->
                            resolveOrSpawnNamedActor(entry.model.name, contextClause)
                        }
                    } else {
                        ensureAtLeastActors(2, contextClause, contextClause.lowercase())
                    }
                }
                return actors.indices.toList()
            }
            val resolved = splitSpeakerNames(clean).ifEmpty { listOf(clean) }
            return resolved.map { name -> resolveOrSpawnNamedActor(name, contextClause) }.distinct()
        }

        private fun resolveCastMentionedInText(text: String, allowAllFallback: Boolean = true): List<Int> {
            val low = text.lowercase()
            val mentioned = castRegistry.entries
                .mapNotNull { (key, entry) ->
                    val idx = low.indexOf(key)
                    if (idx >= 0) idx to entry.model.name else null
                }
                .sortedBy { it.first }
                .map { resolveOrSpawnNamedActor(it.second, text) }
                .distinct()
            if (mentioned.isNotEmpty()) return mentioned

            if (("বাচ্চা" in low || "ছেলেমেয়ে" in low) && castRegistry.isNotEmpty()) {
                val kids = castRegistry.values.filter { entry ->
                    val n = entry.model.name.lowercase()
                    "দাদা" !in n && "দাদু" !in n && "বৃদ্ধ" !in n && "নানা" !in n && "দাদি" !in n
                }.take(3)
                if (kids.isNotEmpty()) {
                    return kids.map { resolveOrSpawnNamedActor(it.model.name, text) }.distinct()
                }
            }
            if (allowAllFallback && ("সবাই" in low || "সকলে" in low) && castRegistry.isNotEmpty()) {
                return castRegistry.values.take(3).map { resolveOrSpawnNamedActor(it.model.name, text) }.distinct()
            }
            return emptyList()
        }

        private fun spawnCharacter(
            clause: String,
            lower: String,
            startX: Float,
            facingRight: Boolean,
            startMs: Long,
            fallbackIdx: Int
        ): Int {
            val spec = parseCharacterSpec(clause, lower)
            val safeLib = if (spec.explicitName == null && castRegistry.isNotEmpty()) {
                library.filterNot {
                    it.name.substringBefore(" (").trim().lowercase() in castRegistry.keys
                }.ifEmpty { library }
            } else library
            val model = resolveOrBuildCharacter(
                spec = spec,
                library = safeLib,
                excludeIds = usedLibraryIds,
                fallbackIndex = fallbackIdx,
                allowCreateCustom = true
            )
            usedLibraryIds += model.id
            if (!model.isTemplate && createdCharacters.none { it.id == model.id }) {
                createdCharacters += model
            }
            return addExistingHero(model, startX, facingRight, startMs, spec.defaultExpression)
        }

        private fun ensureAtLeastActors(count: Int, clause: String, lower: String) {
            if (actors.size < count && castRegistry.isNotEmpty()) {
                val mentioned = resolveCastMentionedInText(clause, allowAllFallback = true)
                if (actors.size >= count || mentioned.isNotEmpty()) return
                val preferredNames = sceneSpeakerNames.flatMap { splitSpeakerNames(it) }.ifEmpty {
                    castRegistry.values.map { it.model.name }
                }
                for (name in preferredNames) {
                    if (actors.size >= count) break
                    resolveOrSpawnNamedActor(name, clause)
                }
                if (actors.size >= count) return
            }
            while (actors.size < count) {
                val idx = actors.size
                val startX = when (idx) {
                    0 -> 0.16f
                    1 -> 0.84f
                    else -> (0.28f + idx * 0.16f).coerceIn(0.18f, 0.86f)
                }
                val facingRight = idx % 2 == 0
                spawnCharacter(clause, lower, startX, facingRight, if (idx == 0) 0L else cursorMs, idx)
            }
        }

        fun applyStoryClause(storyClause: StoryClause) {
            val lower = storyClause.text.lowercase()
            when (storyClause.role) {
                ClauseRole.STAGE_ENV -> {
                    detectLighting(lower)?.let { lighting = it }
                    detectWeather(lower)?.let { weather = it }
                    if (proceduralSpec == null) {
                        detectBackground(lower)?.let { background = it }
                    }
                    return
                }
                ClauseRole.STAGE_CAM_SFX -> {
                    applyAmbientSfxFromStageNote(lower)
                    return
                }
                ClauseRole.STAGE_POS_POSE -> {
                    val indices = storyClause.speakerName?.let { resolveMultiSpeakerIndices(it, storyClause.text) }
                        ?: resolveCastMentionedInText(storyClause.text)
                    if (indices.isEmpty()) return
                    val posePreset = detectMotionPreset(lower) ?: when {
                        "হাঁটু গেড়ে" in lower || "বসা" in lower || "বসে" in lower -> MotionPreset.SIT
                        "দৌড়" in lower -> MotionPreset.RUN
                        "লাফ" in lower -> MotionPreset.JUMP
                        "গামলা" in lower || "কোদাল" in lower || "ঝুড়ি" in lower || "লাঠি" in lower -> MotionPreset.CARRY
                        "ইশারা" in lower || "দেখা" in lower || "আঙুল" in lower -> MotionPreset.POINT
                        "তালি" in lower -> MotionPreset.CLAP
                        "হাত নেড়ে" in lower -> MotionPreset.WAVE
                        else -> MotionPreset.STAND
                    }
                    val expr = detectExpression(lower)
                    indices.forEach { aIdx ->
                        val dir = if ("ডান" in lower) 1 else if ("বাম" in lower || "বাঁ" in lower) -1 else if (actors[aIdx].facingRight) 1 else -1
                        addMotionWithContinuity(aIdx, posePreset, startMs = 0L, durationMs = 1600L, direction = dir, speed = 0.85f, expression = expr)
                        autoAttachClauseProps(aIdx, posePreset, lower, 0L, 4000L)
                        lastActiveActorIdx = aIdx
                    }
                    return
                }
                ClauseRole.DIALOGUE_OR_ACTION -> {
                    val indices = storyClause.speakerName?.let { resolveMultiSpeakerIndices(it, storyClause.text) }
                        ?: resolveCastMentionedInText(storyClause.text, allowAllFallback = false)
                    val pinnedIdx = indices.firstOrNull()
                    if (pinnedIdx != null) lastActiveActorIdx = pinnedIdx

                    if (storyClause.spokenQuote != null && indices.isNotEmpty()) {
                        applyDialogueWithFreeVoice(
                            actorIndices = indices,
                            fullLine = storyClause.text,
                            spokenQuote = storyClause.spokenQuote
                        )
                        return
                    }
                    applyClause(
                        clause = storyClause.text,
                        pinnedActorIdx = pinnedIdx,
                        hasExplicitSpeaker = storyClause.speakerName != null,
                        groupActorIndices = indices
                    )
                }
            }
        }

        private fun applyAmbientSfxFromStageNote(lower: String) {
            val sfxAsset = when {
                "পাখি" in lower || "কিচিরমিচির" in lower -> "env_birds"
                "পানি" in lower || "জল" in lower || "স্রোত" in lower || "ছলাৎ" in lower || "কলকল" in lower -> "env_river"
                "বৃষ্টি" in lower -> "env_rain"
                "রাত" in lower || "ঝিঁঝি" in lower -> "env_night"
                "বাতাস" in lower -> "env_wind"
                "কাদা" in lower || "পায়ের" in lower -> "footstep_grass"
                "কোদাল" in lower || "পাথর" in lower -> "action_impact"
                "হাসি" in lower -> "char_laugh"
                else -> null
            } ?: return
            if (audioClips.any { it.assetId == sfxAsset }) return
            val asset = SoundLibraryCatalog.findById(sfxAsset) ?: return
            audioClips += AudioClip(
                id = UUID.randomUUID().toString(),
                title = asset.title,
                trackType = AudioTrackType.SFX,
                sourceType = AudioSourceType.BUILTIN,
                assetId = asset.id,
                startTimeMs = 0L,
                trimStartMs = 0L,
                trimEndMs = asset.durationMs.coerceAtMost(3200L),
                originalDurationMs = asset.durationMs,
                volume = 0.38f,
                loop = asset.isLoopable
            )
        }

        private fun inferVoiceCharacterType(model: CartoonCharacter, nameLow: String): VoiceCharacterType = when {
            "দাদা" in nameLow || "দাদু" in nameLow || "বৃদ্ধ" in nameLow || "নানা" in nameLow -> VoiceCharacterType.ELDER
            "দাদি" in nameLow || "নানি" in nameLow -> VoiceCharacterType.ELDER
            "টুকু" in nameLow || "পিপ" in nameLow || "খোকা" in nameLow || model.style == CharacterStyle.CHIBI ->
                if ("মেয়ে" in nameLow || "তুলি" in nameLow) VoiceCharacterType.CHILD_GIRL else VoiceCharacterType.CHILD_BOY
            "মিনা" in nameLow || "মায়া" in nameLow || "নাদিয়া" in nameLow || "তুলি" in nameLow ||
                "রিনা" in nameLow || "সারা" in nameLow || "শিক্ষিকা" in nameLow ||
                model.clothing.topStyle in setOf(TopClothingStyle.SAREE, TopClothingStyle.SALWAR_KAMEEZ, TopClothingStyle.DRESS) ->
                VoiceCharacterType.FEMALE_ADULT
            else -> VoiceCharacterType.MALE_ADULT
        }

        private fun inferVoiceEmotion(lower: String, expr: FacialExpression?): VoiceEmotion = when {
            expr == FacialExpression.CRY || expr == FacialExpression.SAD || "শুকিয়ে" in lower || "দুঃখ" in lower || "কষ্ট" in lower ->
                VoiceEmotion.SAD
            expr == FacialExpression.ANGRY || "সাবধান" in lower && "রাগ" in lower -> VoiceEmotion.ANGRY
            expr == FacialExpression.SHOCKED || "হোঁচট" in lower || "উহ্" in lower -> VoiceEmotion.SURPRISED
            "ইয়াহু" in lower || "পানি আসছে" in lower || "বাঁধ ভেঙে" in lower || "হেইয়ো" in lower -> VoiceEmotion.EXCITED
            expr == FacialExpression.LAUGH || expr == FacialExpression.SMILE || "হাস" in lower || "খুশি" in lower || "সাবাশ" in lower || "আলহামদুলিল্লাহ" in lower ->
                VoiceEmotion.HAPPY
            "দৌড়" in lower || "লাফ" in lower || "টান" in lower -> VoiceEmotion.ACTION_RUN
            else -> VoiceEmotion.NORMAL
        }

        private fun applyDialogueWithFreeVoice(
            actorIndices: List<Int>,
            fullLine: String,
            spokenQuote: String
        ) {
            val lower = fullLine.lowercase()
            val primaryIdx = actorIndices.first()
            val speaker = actors[primaryIdx]
            val vChar = inferVoiceCharacterType(speaker.model, speaker.instance.name.lowercase())
            val expr = detectExpression(lower) ?: speaker.defaultExpression ?: FacialExpression.SMILE
            val vEmo = inferVoiceEmotion(lower, expr)

            val durMs = ((spokenQuote.length * 82L) / vChar.baseSpeed).toLong().coerceIn(2100L, 4800L)
            val noteText = fullLine.substringAfter("(", "").substringBeforeLast(")", "").lowercase()
            val stagePreset = detectMotionPreset(noteText.ifBlank { lower }) ?: MotionPreset.TALK_SILENT
            val dir = if (speaker.currentX < 0.55f) 1 else -1

            val peaks = LipSyncEngine.generateWaveformPeaksForDialogue(spokenQuote, durMs)
            audioClips += AudioClip(
                id = UUID.randomUUID().toString(),
                title = "${speaker.instance.name}: ${spokenQuote.take(18)}",
                trackType = AudioTrackType.DIALOGUE,
                sourceType = AudioSourceType.TTS_OFFLINE,
                characterInstanceId = speaker.instance.id,
                startTimeMs = cursorMs,
                trimStartMs = 0L,
                trimEndMs = durMs,
                originalDurationMs = durMs,
                volume = 0.94f,
                waveformPeaks = peaks,
                dialogueText = spokenQuote,
                voiceCharacter = vChar,
                voiceEmotion = vEmo
            )

            actorIndices.forEach { aIdx ->
                val aDir = if (actors[aIdx].currentX < 0.55f) 1 else -1
                addMotionWithContinuity(aIdx, stagePreset, cursorMs, durMs, direction = aDir, speed = 1.0f, expression = expr)
            }

            // Animate reaction of another mentioned character inside parenthetical action note (e.g. "(মিনা মাথা তুলে তাকায়)")
            if (noteText.isNotBlank()) {
                val reactionPreset = detectMotionPreset(noteText)
                actors.forEachIndexed { oIdx, other ->
                    if (oIdx !in actorIndices && other.instance.name.lowercase() in noteText) {
                        addMotionWithContinuity(
                            oIdx,
                            reactionPreset ?: MotionPreset.STAND,
                            cursorMs + 250L,
                            (durMs - 250L).coerceAtLeast(1000L),
                            direction = if (speaker.currentX >= other.currentX) 1 else -1,
                            speed = 0.9f,
                            expression = detectExpression(noteText) ?: FacialExpression.SMILE
                        )
                    }
                }
            }

            val isWide = actorIndices.size > 1
            focusCamera(
                targetCharId = if (isWide) null else speaker.instance.id,
                startMs = cursorMs,
                endMs = cursorMs + durMs,
                zoom = if (isWide) 1.15f else 1.48f,
                wide = isWide
            )
            lastSpeakerIdx = primaryIdx
            lastActiveActorIdx = primaryIdx
            cursorMs += durMs + 120L
        }

        fun applyClause(
            clause: String,
            pinnedActorIdx: Int? = null,
            hasExplicitSpeaker: Boolean = false,
            groupActorIndices: List<Int> = emptyList()
        ) {
            val lower = clause.lowercase()

            // Update lighting/weather if clause mentions them mid-scene
            detectLighting(lower)?.let { lighting = it }
            detectWeather(lower)?.let { weather = it }
            if (actors.isEmpty() && proceduralSpec == null) {
                detectBackground(lower)?.let { background = it }
            }

            // 1. Packet / Parcel Handoff from family ("বউ ছেলে মেয়ে তাকে হাতের একটা প্যাকেট দেবে")
            if (("প্যাকেট" in lower || "পার্সেল" in lower) && ("দেবে" in lower || "দিবে" in lower || "দিল" in lower || "হাতে" in lower)) {
                ensureAtLeastActors(1, clause, lower)
                val giverIdx = spawnCharacter(clause, "বউ শাড়ি পরা $lower", startX = 0.54f, facingRight = false, startMs = 0L, fallbackIdx = 1)
                if ("ছেলে" in lower || "মেয়ে" in lower) {
                    val childIdx = spawnCharacter("", "ছোট শিশু", startX = 0.72f, facingRight = false, startMs = 0L, fallbackIdx = 2)
                    addMotionWithContinuity(childIdx, MotionPreset.WAVE, cursorMs, 2000L, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                }
                val hero = actors[0]
                val giver = actors[giverIdx]
                val handDur = 2100L
                val midMs = cursorMs + 1050L
                val endMs = cursorMs + handDur
                addMotionWithContinuity(giverIdx, MotionPreset.GIVE_OBJECT, cursorMs, handDur, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(0, MotionPreset.RECEIVE_OBJECT, cursorMs + 250L, handDur - 250L, direction = 1, speed = 1.0f, expression = FacialExpression.SMILE)

                val flyId = UUID.randomUUID().toString()
                props += SceneProp(
                    id = flyId,
                    type = PropType.PARCEL,
                    label = "প্যাকেট",
                    x = giver.currentX,
                    y = 0.63f,
                    scale = 0.90f,
                    zOrder = 6,
                    startTimeMs = cursorMs,
                    endTimeMs = endMs
                )
                keyframes += listOf(
                    Keyframe(UUID.randomUUID().toString(), flyId, KeyframeTargetType.PROP_POS_X, null, cursorMs, giver.currentX - 0.05f),
                    Keyframe(UUID.randomUUID().toString(), flyId, KeyframeTargetType.PROP_POS_X, null, midMs, (giver.currentX + hero.currentX) * 0.5f),
                    Keyframe(UUID.randomUUID().toString(), flyId, KeyframeTargetType.PROP_POS_X, null, endMs, hero.currentX + 0.05f),
                    Keyframe(UUID.randomUUID().toString(), flyId, KeyframeTargetType.PROP_POS_Y, null, cursorMs, 0.63f),
                    Keyframe(UUID.randomUUID().toString(), flyId, KeyframeTargetType.PROP_POS_Y, null, midMs, 0.57f),
                    Keyframe(UUID.randomUUID().toString(), flyId, KeyframeTargetType.PROP_POS_Y, null, endMs, 0.64f)
                )
                attachHeroCarriedProp(0, PropType.PARCEL, endMs)
                focusCamera(null, cursorMs, endMs, zoom = 1.24f, wide = true)
                cursorMs = endMs
                return
            }

            // 2. Classroom Teaching & Bench Students ("শিক্ষিকা স্কুলে ... শিক্ষা দিচ্ছে / ছাত্র-ছাত্রী বেঞ্চিতে বসে আছে")
            if ("শিক্ষা দি" in lower || "পড়াচ্ছে" in lower || "ব্ল্যাকবোর্ড" in lower || ("বেঞ্চ" in lower && ("ছাত্র" in lower || "ছাত্রী" in lower || "বস" in lower)) || ("ছাত্র" in lower && "বসে" in lower)) {
                background = SceneBackground.CLASSROOM
                if (actors.isEmpty()) {
                    spawnCharacter(clause, lower, startX = 0.24f, facingRight = true, startMs = 0L, fallbackIdx = 0)
                }
                val teacher = actors[0]
                if (actors.size < 2) {
                    spawnCharacter("ছাত্র রফিক", "ছাত্র রফিক", startX = 0.56f, facingRight = false, startMs = 0L, fallbackIdx = 1)
                }
                if (actors.size < 3) {
                    spawnCharacter("ছাত্রী তুলি", "ছাত্রী তুলি", startX = 0.72f, facingRight = false, startMs = 0L, fallbackIdx = 2)
                }
                if ("অনেক" in lower && actors.size < 4) {
                    spawnCharacter("শিশু ছাত্র", "শিশু ছাত্র", startX = 0.85f, facingRight = false, startMs = 0L, fallbackIdx = 3)
                }
                if (props.none { it.type == PropType.BLACKBOARD }) {
                    props += SceneProp(
                        id = UUID.randomUUID().toString(),
                        type = PropType.BLACKBOARD,
                        label = "ব্ল্যাকবোর্ড",
                        x = 0.20f,
                        y = 0.48f,
                        scale = 1.35f,
                        zOrder = 1,
                        startTimeMs = 0L,
                        endTimeMs = 60_000L
                    )
                }
                val studentIndices = (1 until actors.size).toList()
                if (props.none { it.type == PropType.SCHOOL_BENCH }) {
                    studentIndices.forEachIndexed { idx, sIdx ->
                        props += SceneProp(
                            id = UUID.randomUUID().toString(),
                            type = PropType.SCHOOL_BENCH,
                            label = "বেঞ্চ ${idx + 1}",
                            x = actors[sIdx].currentX,
                            y = 0.79f,
                            scale = 1.0f,
                            zOrder = 1,
                            startTimeMs = 0L,
                            endTimeMs = 60_000L
                        )
                    }
                }
                val teachDur = 2600L
                addMotionWithContinuity(0, MotionPreset.TEACH_BOARD, cursorMs, teachDur, direction = 1, speed = 1.0f, expression = FacialExpression.SMILE)
                studentIndices.forEach { sIdx ->
                    addMotionWithContinuity(sIdx, MotionPreset.SIT, cursorMs, teachDur, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                }
                focusCamera(teacher.instance.id, cursorMs, cursorMs + teachDur, zoom = 1.28f)
                cursorMs += teachDur

                if ("উত্তর" in lower || "হাত তুল" in lower || "পড়া" in lower) {
                    val ansDur = 2200L
                    val firstStudent = studentIndices.firstOrNull() ?: 1
                    addMotionWithContinuity(firstStudent, MotionPreset.RAISE_HAND, cursorMs, 1000L, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                    addMotionWithContinuity(firstStudent, MotionPreset.TALK_SILENT, cursorMs + 700L, ansDur - 700L, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                    focusCamera(actors[firstStudent].instance.id, cursorMs, cursorMs + ansDur, zoom = 1.48f)
                    cursorMs += ansDur
                }
                lastActiveActorIdx = 0
                return
            }

            // 3. Fishing with Net/Rod & Catching Fish ("মাছ ধরছে", "জাল ফেলে", "বেলে মাছ")
            if ("জাল ফেল" in lower || "মাছ ধর" in lower || "ছিপ ফেল" in lower || ("বেলে মাছ" in lower && "বিক্র" !in lower && "কিন" !in lower && "বাড়ি" !in lower)) {
                background = SceneBackground.BD_RIVER_BOAT
                ensureAtLeastActors(1, clause, lower)
                val fisher = actors[0]
                val castDur = 2600L
                val endMs = cursorMs + castDur
                val useRod = "ছিপ" in lower || "বড়শি" in lower
                addMotionWithContinuity(0, MotionPreset.CAST_FISHING_NET, cursorMs, castDur, direction = 1, speed = 1.0f, expression = FacialExpression.SMILE)
                props += SceneProp(
                    id = UUID.randomUUID().toString(),
                    type = if (useRod) PropType.FISHING_ROD else PropType.FISHING_NET,
                    label = if (useRod) "মাছ ধরার ছিপ" else "মাছ ধরার জাল",
                    x = fisher.currentX,
                    y = 0.77f,
                    scale = 1.05f,
                    zOrder = 5,
                    attachedCharacterId = fisher.instance.id,
                    attachJoint = com.example.domain.model.RigJoint.HAND_R,
                    startTimeMs = cursorMs,
                    endTimeMs = endMs
                )
                val basketX = (fisher.currentX - 0.12f).coerceIn(0.10f, 0.85f)
                props += SceneProp(
                    id = UUID.randomUUID().toString(),
                    type = PropType.FISH_BASKET,
                    label = "মাছের ঝুড়ি",
                    x = basketX,
                    y = 0.77f,
                    scale = 0.95f,
                    zOrder = 3,
                    startTimeMs = cursorMs,
                    endTimeMs = endMs + 4000L
                )
                val fishId = UUID.randomUUID().toString()
                props += SceneProp(
                    id = fishId,
                    type = PropType.FISH,
                    label = "বেলে মাছ",
                    x = fisher.currentX + 0.16f,
                    y = 0.75f,
                    scale = 0.85f,
                    zOrder = 6,
                    startTimeMs = cursorMs + 900L,
                    endTimeMs = endMs
                )
                keyframes += listOf(
                    Keyframe(UUID.randomUUID().toString(), fishId, KeyframeTargetType.PROP_POS_X, null, cursorMs + 900L, fisher.currentX + 0.16f),
                    Keyframe(UUID.randomUUID().toString(), fishId, KeyframeTargetType.PROP_POS_X, null, endMs, basketX),
                    Keyframe(UUID.randomUUID().toString(), fishId, KeyframeTargetType.PROP_POS_Y, null, cursorMs + 900L, 0.75f),
                    Keyframe(UUID.randomUUID().toString(), fishId, KeyframeTargetType.PROP_POS_Y, null, (cursorMs + 900L + endMs) / 2, 0.52f),
                    Keyframe(UUID.randomUUID().toString(), fishId, KeyframeTargetType.PROP_POS_Y, null, endMs, 0.74f)
                )
                attachHeroCarriedProp(0, PropType.FISH_BASKET, endMs)
                focusCamera(fisher.instance.id, cursorMs, endMs, zoom = 1.32f)
                cursorMs = endMs
                return
            }

            // 4. Market Buying, Weighing Scale, Bag Drop & Payment
            if ("বেচাকেনা" in lower || "দাঁড়িপাল্লা" in lower || "মাপে" in lower || "ব্যাগের ভিতর" in lower ||
                "টাকা দি" in lower || "টাকা নে" in lower ||
                (("সবজি" in lower || "মাছ" in lower) && ("কিন" in lower || "দোকানদার" in lower || "বিক্রি" in lower || "বিক্রয়" in lower))
            ) {
                background = SceneBackground.MARKET
                ensureAtLeastActors(1, clause, lower)
                val buyerIdx = 0
                val sellerIdx = if (actors.size >= 2) 1 else spawnCharacter("দোকানদার", "দোকানদার ফতুয়া", startX = 0.65f, facingRight = false, startMs = 0L, fallbackIdx = 1)
                if ("অনেক" in lower && actors.size < 3) {
                    val crowdIdx = spawnCharacter("", "মানুষ বাজার", startX = 0.85f, facingRight = false, startMs = 0L, fallbackIdx = 2)
                    addMotionWithContinuity(crowdIdx, MotionPreset.STAND, cursorMs, 4200L, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                }
                val buyer = actors[buyerIdx]
                val seller = actors[sellerIdx]
                buyer.currentX = 0.34f
                buyer.facingRight = true
                seller.currentX = 0.64f
                seller.facingRight = false
                setCharPosXKeyframe(buyer.instance.id, cursorMs, buyer.currentX)
                setCharPosXKeyframe(seller.instance.id, cursorMs, seller.currentX)

                val isFish = "মাছ" in lower
                val weighDur = 2100L
                val packDur = 1700L
                val payDur = 1400L
                val weighEnd = cursorMs + weighDur
                val packEnd = weighEnd + packDur
                val payEnd = packEnd + payDur

                addMotionWithContinuity(sellerIdx, MotionPreset.WEIGH_GOODS, cursorMs, weighDur, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(buyerIdx, MotionPreset.STAND, cursorMs, weighDur, direction = 1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(sellerIdx, MotionPreset.GIVE_OBJECT, weighEnd, packDur, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(buyerIdx, MotionPreset.PACK_INTO_BAG, weighEnd, packDur, direction = 1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(buyerIdx, MotionPreset.PAY_MONEY, packEnd, payDur, direction = 1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(sellerIdx, MotionPreset.RECEIVE_OBJECT, packEnd, payDur, direction = -1, speed = 1.0f, expression = FacialExpression.LAUGH)

                props += SceneProp(
                    id = UUID.randomUUID().toString(),
                    type = PropType.WEIGHING_SCALE,
                    label = "দাঁড়িপাল্লা",
                    scale = 1.0f,
                    zOrder = 5,
                    attachedCharacterId = seller.instance.id,
                    attachJoint = com.example.domain.model.RigJoint.HAND_R,
                    startTimeMs = cursorMs,
                    endTimeMs = packEnd
                )
                props += SceneProp(
                    id = UUID.randomUUID().toString(),
                    type = PropType.BAG,
                    label = "বাজারের ব্যাগ",
                    colorHex = 0xFF059669,
                    scale = 0.96f,
                    zOrder = 4,
                    attachedCharacterId = buyer.instance.id,
                    attachJoint = com.example.domain.model.RigJoint.HAND_L,
                    startTimeMs = cursorMs,
                    endTimeMs = payEnd + 3000L
                )
                val dropId = UUID.randomUUID().toString()
                props += SceneProp(
                    id = dropId,
                    type = if (isFish) PropType.FISH else PropType.VEGETABLE_BASKET,
                    label = if (isFish) "মাছ" else "তাজা সবজি",
                    x = 0.56f,
                    y = 0.57f,
                    scale = 0.78f,
                    zOrder = 6,
                    startTimeMs = weighEnd,
                    endTimeMs = packEnd
                )
                val moneyId = UUID.randomUUID().toString()
                props += SceneProp(
                    id = moneyId,
                    type = PropType.MONEY_NOTE,
                    label = "টাকার নোট",
                    x = buyer.currentX,
                    y = 0.63f,
                    scale = 0.85f,
                    zOrder = 7,
                    startTimeMs = packEnd,
                    endTimeMs = payEnd
                )
                keyframes += listOf(
                    Keyframe(UUID.randomUUID().toString(), dropId, KeyframeTargetType.PROP_POS_X, null, weighEnd, 0.56f),
                    Keyframe(UUID.randomUUID().toString(), dropId, KeyframeTargetType.PROP_POS_X, null, packEnd, 0.37f),
                    Keyframe(UUID.randomUUID().toString(), dropId, KeyframeTargetType.PROP_POS_Y, null, weighEnd, 0.57f),
                    Keyframe(UUID.randomUUID().toString(), dropId, KeyframeTargetType.PROP_POS_Y, null, packEnd - 180L, 0.68f),
                    Keyframe(UUID.randomUUID().toString(), dropId, KeyframeTargetType.PROP_SCALE, null, weighEnd, 0.78f),
                    Keyframe(UUID.randomUUID().toString(), dropId, KeyframeTargetType.PROP_SCALE, null, packEnd, 0.28f),
                    Keyframe(UUID.randomUUID().toString(), moneyId, KeyframeTargetType.PROP_POS_X, null, packEnd, buyer.currentX + 0.05f),
                    Keyframe(UUID.randomUUID().toString(), moneyId, KeyframeTargetType.PROP_POS_X, null, payEnd, seller.currentX - 0.05f),
                    Keyframe(UUID.randomUUID().toString(), moneyId, KeyframeTargetType.PROP_POS_Y, null, packEnd, 0.63f),
                    Keyframe(UUID.randomUUID().toString(), moneyId, KeyframeTargetType.PROP_POS_Y, null, payEnd, 0.62f)
                )
                attachHeroCarriedProp(buyerIdx, PropType.BAG, payEnd)
                focusCamera(null, cursorMs, packEnd, zoom = 1.24f, wide = true)
                focusCamera(seller.instance.id, packEnd, payEnd, zoom = 1.44f)
                cursorMs = payEnd
                lastActiveActorIdx = buyerIdx
                return
            }

            // 5. Tea Stall Pouring, Serving & Chatting
            if ("চা বানা" in lower || "চা খা" in lower || "চা নি" in lower || ("চায়ের দোকান" in lower && "আড্ডা" in lower)) {
                background = SceneBackground.BD_TEA_STALL
                if (actors.isEmpty()) {
                    spawnCharacter("মামুন ভাই চা-ওয়ালা", "দোকানদার চা", startX = 0.26f, facingRight = true, startMs = 0L, fallbackIdx = 0)
                }
                val vendorIdx = if (actors.size == 1 && sceneIndex == 0 && "দোকানদার" in actors[0].instance.name) 0
                else if (actors.size >= 2 && actors[1].instance.name == "মামুন ভাই") 1
                else spawnCharacter("মামুন ভাই", "দোকানদার চা", startX = 0.26f, facingRight = true, startMs = 0L, fallbackIdx = 1)
                val customerIdx = if (vendorIdx == 0) {
                    if (actors.size < 2) spawnCharacter("", "", startX = 0.58f, facingRight = false, startMs = 0L, fallbackIdx = 1) else 1
                } else 0
                if (actors.size < 3) {
                    val friendIdx = spawnCharacter("", "", startX = 0.78f, facingRight = false, startMs = 0L, fallbackIdx = 2)
                    addMotionWithContinuity(friendIdx, MotionPreset.TALK_SILENT, cursorMs, 2600L, direction = -1, speed = 1.0f, expression = FacialExpression.LAUGH)
                }
                val pourDur = 2000L
                val drinkDur = 2100L
                val pourEnd = cursorMs + pourDur
                val drinkEnd = pourEnd + drinkDur

                addMotionWithContinuity(vendorIdx, MotionPreset.POUR_TEA, cursorMs, pourDur, direction = 1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(customerIdx, MotionPreset.RECEIVE_OBJECT, pourEnd - 400L, 700L, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(customerIdx, MotionPreset.DRINK, pourEnd, drinkDur, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)

                props += SceneProp(
                    id = UUID.randomUUID().toString(),
                    type = PropType.TEA_KETTLE,
                    label = "চায়ের কেতলি",
                    scale = 0.95f,
                    zOrder = 5,
                    attachedCharacterId = actors[vendorIdx].instance.id,
                    attachJoint = com.example.domain.model.RigJoint.HAND_R,
                    startTimeMs = cursorMs,
                    endTimeMs = pourEnd
                )
                props += SceneProp(
                    id = UUID.randomUUID().toString(),
                    type = PropType.TEA_CUP,
                    label = "গরম চা",
                    scale = 0.85f,
                    zOrder = 5,
                    attachedCharacterId = actors[customerIdx].instance.id,
                    attachJoint = com.example.domain.model.RigJoint.HAND_R,
                    startTimeMs = pourEnd - 300L,
                    endTimeMs = drinkEnd
                )
                focusCamera(null, cursorMs, drinkEnd, zoom = 1.18f, wide = true)
                cursorMs = drinkEnd
                return
            }

            // 6. Road Salam / Passersby Greeting ("রাস্তায় কয়েকজনের সাথে কথা হবে সালাম দিবে")
            if ((!hasExplicitSpeaker && "সালাম" in lower) || ("রাস্তা" in lower && "কয়েকজন" in lower)) {
                ensureAtLeastActors(1, clause, lower)
                val pass1 = spawnCharacter("", "মানুষ রাস্তা", startX = 0.56f, facingRight = false, startMs = 0L, fallbackIdx = 1)
                val pass2 = spawnCharacter("", "মানুষ রাস্তা", startX = 0.78f, facingRight = false, startMs = 0L, fallbackIdx = 2)
                val greetDur = 1600L
                val talkDur = 1800L
                addMotionWithContinuity(0, MotionPreset.GREET_SALAM, cursorMs, greetDur, direction = 1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(pass1, MotionPreset.GREET_SALAM, cursorMs + 250L, greetDur - 250L, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(pass2, MotionPreset.WAVE, cursorMs, greetDur, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(0, MotionPreset.TALK_SILENT, cursorMs + greetDur, talkDur, direction = 1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(pass1, MotionPreset.TALK_SILENT, cursorMs + greetDur + 400L, talkDur, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                focusCamera(null, cursorMs, cursorMs + greetDur + talkDur, zoom = 1.22f, wide = true)
                cursorMs += greetDur + talkDur
                return
            }

            // Handle crowd / extra family members ("আরও লোকজন", "অনেক লোক", "বন্ধুরা") only when cast isn't already established
            if (!hasExplicitSpeaker && castRegistry.isEmpty() && ("আরও লোকজন" in lower || "অনেক লোক" in lower || "লোকজন" in lower || "পরিবার" in lower || "বন্ধুরা" in lower || ("সবাই" in lower && actors.size < 3))) {
                ensureAtLeastActors(1, clause, lower)
                if (sceneIndex > 0 && motionClips.none { it.characterInstanceId == actors[0].instance.id }) {
                    addMotionWithContinuity(0, MotionPreset.WALK, cursorMs, 2000L, direction = 1, speed = 0.85f, expression = FacialExpression.SMILE)
                }
                val targetTotal = if ("অনেক" in lower) 4 else 3
                val positions = listOf(0.56f, 0.71f, 0.85f)
                var posIdx = 0
                while (actors.size < targetTotal) {
                    val xPos = positions.getOrElse(posIdx) { 0.78f }
                    posIdx++
                    val newIdx = spawnCharacter("", "", xPos, facingRight = false, startMs = 0L, fallbackIdx = actors.size + sceneIndex * 2)
                    addMotionWithContinuity(
                        actorIdx = newIdx,
                        preset = if ("হাততালি" in lower) MotionPreset.CLAP else MotionPreset.WAVE,
                        startMs = cursorMs.coerceAtLeast(300L),
                        durationMs = 2400L,
                        direction = -1,
                        speed = 1.0f,
                        expression = FacialExpression.SMILE
                    )
                }
                if (actors.size >= 2) {
                    focusCamera(actors.first().instance.id, cursorMs, cursorMs + 2800L, zoom = 1.05f, wide = true)
                    cursorMs += 2400L
                }
                return
            }

            // Explicit second/another character introduction ("আরেকটা চরিত্র আসবে", "দ্বিতীয় চরিত্র", "অন্য একজন")
            val introducesAnother = ("আরেক" in lower || "অন্য" in lower || "দ্বিতীয়" in lower || "নতুন" in lower || "২য়" in lower) &&
                ("চরিত্র" in lower || "লোক" in lower || "জন" in lower || "বন্ধু" in lower || "মেয়ে" in lower || "ছেলে" in lower || "আস" in lower)
            val introducesFirst = ("একটা চরিত্র" in lower || "প্রথম চরিত্র" in lower || "একজন" in lower) && actors.isEmpty()

            if (introducesFirst) {
                val idx = spawnCharacter(clause, lower, startX = 0.16f, facingRight = true, startMs = 0L, fallbackIdx = 0)
                lastActiveActorIdx = idx
                val entryPreset = detectMotionPreset(lower) ?: MotionPreset.WALK
                val entryDur = 2400L
                addMotionWithContinuity(idx, entryPreset, cursorMs, entryDur, direction = 1, speed = detectSpeedModifier(lower))
                focusCamera(actors[idx].instance.id, cursorMs, cursorMs + entryDur, zoom = 1.38f)
                cursorMs += entryDur
                return
            }

            if (introducesAnother) {
                ensureAtLeastActors(1, clause, lower)
                val secondIdx = if (actors.size < 2) {
                    spawnCharacter(clause, lower, startX = 0.84f, facingRight = false, startMs = cursorMs, fallbackIdx = 1)
                } else 1
                lastActiveActorIdx = secondIdx
                val dir = if (actors[secondIdx].currentX > 0.5f) -1 else 1
                val preset = detectMotionPreset(lower) ?: MotionPreset.WALK
                val entryDur = 2200L
                addMotionWithContinuity(secondIdx, preset, cursorMs, entryDur, direction = dir, speed = detectSpeedModifier(lower))
                focusCamera(actors[secondIdx].instance.id, cursorMs, cursorMs + entryDur, zoom = 1.42f)
                cursorMs += entryDur
                return
            }

            // Ensure at least 1 actor exists before acting
            if (actors.isEmpty()) {
                val requestedCount = when {
                    "চার" in lower || "৪" in lower -> 4
                    "তিন" in lower || "৩" in lower -> 3
                    "দুই" in lower || "২" in lower || "দুজ" in lower || "মুখোমুখি" in lower || "উত্তর" in lower -> 2
                    else -> 1
                }
                ensureAtLeastActors(requestedCount, clause, lower)
            }

            // Mutual goodbye ("একে অপরকে বিদায় দিবে")
            if ("বিদায়" in lower || ("একে অপর" in lower && ("হাত নাড়" in lower || "শুভেচ্ছা" in lower))) {
                ensureAtLeastActors(2, clause, lower)
                val dur = 2000L
                actors.forEachIndexed { idx, actor ->
                    val otherX = actors.getOrNull(if (idx == 0) 1 else 0)?.currentX ?: 0.5f
                    val dir = if (otherX >= actor.currentX) 1 else -1
                    addMotionWithContinuity(idx, MotionPreset.WAVE, cursorMs, dur, direction = dir, speed = 1.0f, expression = FacialExpression.SMILE)
                }
                focusCamera(null, cursorMs, cursorMs + dur, zoom = 1.15f, wide = true)
                cursorMs += dur
                return
            }

            // Face-to-face meeting ("তার মুখোমুখি দাঁড়াবে", "সামনাসামনি দাঁড়ালো")
            if ("মুখোমুখি" in lower || "সামনাসামনি" in lower || "সামনে দাঁড়" in lower) {
                ensureAtLeastActors(2, clause, lower)
                val a = actors[0]
                val b = actors[1]
                setCharPosXKeyframe(a.instance.id, cursorMs, a.currentX)
                setCharPosXKeyframe(b.instance.id, cursorMs, b.currentX)
                val settleMs = cursorMs + 450L
                a.currentX = 0.37f
                a.facingRight = true
                b.currentX = 0.63f
                b.facingRight = false
                setCharPosXKeyframe(a.instance.id, settleMs, a.currentX)
                setCharPosXKeyframe(b.instance.id, settleMs, b.currentX)

                val standDur = 1600L
                addMotionWithContinuity(0, MotionPreset.STAND, cursorMs, standDur, direction = 1, speed = 1.0f, expression = FacialExpression.SMILE)
                addMotionWithContinuity(1, MotionPreset.STAND, cursorMs, standDur, direction = -1, speed = 1.0f, expression = FacialExpression.SMILE)
                lastActiveActorIdx = 0
                focusCamera(null, cursorMs, cursorMs + standDur, zoom = 1.24f, wide = true)
                cursorMs += standDur
                return
            }

            // Reply ("উত্তর দিবে", "প্রতিউত্তর", "জবাব", "হাত তুলে উত্তর দেবে")
            if ("উত্তর" in lower || "জবাব" in lower || "বললো সে" in lower) {
                ensureAtLeastActors(2, clause, lower)
                val replyIdx = when {
                    ("ছাত্র" in lower || "ছাত্রী" in lower) && actors.size >= 2 -> 1
                    lastSpeakerIdx == 0 -> 1
                    else -> 0
                }
                lastSpeakerIdx = replyIdx
                lastActiveActorIdx = replyIdx
                val otherX = actors.getOrNull(if (replyIdx == 0) 1 else 0)?.currentX ?: 0.5f
                val dir = if (otherX >= actors[replyIdx].currentX) 1 else -1
                val expr = detectExpression(lower) ?: FacialExpression.SMILE
                if ("হাত তুল" in lower || "হাত তোল" in lower) {
                    val raiseDur = 900L
                    addMotionWithContinuity(replyIdx, MotionPreset.RAISE_HAND, cursorMs, raiseDur, direction = dir, speed = 1.0f, expression = expr)
                    val talkDur = 1800L
                    addMotionWithContinuity(replyIdx, MotionPreset.TALK_SILENT, cursorMs + raiseDur, talkDur, direction = dir, speed = 1.0f, expression = expr)
                    focusCamera(actors[replyIdx].instance.id, cursorMs, cursorMs + raiseDur + talkDur, zoom = 1.56f)
                    cursorMs += raiseDur + talkDur
                } else {
                    val dur = 2600L
                    addMotionWithContinuity(replyIdx, MotionPreset.TALK_SILENT, cursorMs, dur, direction = dir, speed = 1.0f, expression = expr)
                    focusCamera(actors[replyIdx].instance.id, cursorMs, cursorMs + dur, zoom = 1.56f)
                    cursorMs += dur
                }
                return
            }

            // Departure / Exit ("চলে গেল", "চলে যাবে", "প্রস্থান")
            if (("চলে গেল" in lower || "চলে যা" in lower || "বের হয়ে গে" in lower) && "যাবে বাড়ি" !in lower) {
                val targetIdx = resolveClauseActorIdx(lower, pinnedActorIdx)
                val target = actors[targetIdx]
                val exitDir = if (targetIdx == 0 && actors.size > 1) -1 else 1
                val exitDur = 2200L
                addMotionWithContinuity(targetIdx, MotionPreset.WALK, cursorMs, exitDur, direction = exitDir, speed = 1.05f, expression = FacialExpression.NEUTRAL)
                focusCamera(target.instance.id, cursorMs, cursorMs + exitDur, zoom = 1.28f)
                target.endTimeMs = cursorMs + exitDur
                cursorMs += exitDur + 150L
                return
            }

            // General single/multi action clause
            val targetIdx = resolveClauseActorIdx(lower, pinnedActorIdx)
            val speed = detectSpeedModifier(lower)
            val explicitPreset = detectMotionPreset(lower)
            val preset = explicitPreset ?: when {
                "কথা" in lower || "বল" in lower || "জিজ্ঞাসা" in lower -> MotionPreset.TALK_SILENT
                "হাস" in lower -> MotionPreset.EMOTION_HAPPY
                "কাঁদ" in lower -> MotionPreset.EMOTION_SAD
                "রাগ" in lower -> MotionPreset.EMOTION_ANGRY
                hasExplicitSpeaker && "চুপ" !in lower -> MotionPreset.TALK_SILENT
                else -> MotionPreset.STAND
            }
            if (preset == MotionPreset.TALK_SILENT || preset == MotionPreset.TALK_ON_PHONE) {
                lastSpeakerIdx = targetIdx
            }
            lastActiveActorIdx = targetIdx

            val dur = when (preset) {
                MotionPreset.WALK, MotionPreset.WALK_TOWARD, MotionPreset.WALK_AWAY ->
                    if (speed < 0.8f) 3200L else 2400L
                MotionPreset.RIDE_BIKE, MotionPreset.DRIVE_CAR, MotionPreset.RIDE_RICKSHAW -> 3000L
                MotionPreset.TALK_SILENT, MotionPreset.TALK_ON_PHONE -> 2600L
                else -> 2200L
            }
            val dir = when {
                "বাম" in lower || "বাঁ" in lower -> -1
                "ডান" in lower -> 1
                actors[targetIdx].currentX > 0.72f -> -1
                actors[targetIdx].currentX < 0.28f -> 1
                else -> if (actors[targetIdx].facingRight) 1 else -1
            }
            val expr = detectExpression(lower) ?: actors.getOrNull(targetIdx)?.defaultExpression
            addMotionWithContinuity(targetIdx, preset, cursorMs, dur, direction = dir, speed = speed, expression = expr)

            // Attach prop automatically for phone / tea / eat / bike / rickshaw / car
            autoAttachClauseProps(targetIdx, preset, lower, cursorMs, cursorMs + dur)

            // Check if clause mentions an additional simultaneous actor action (or compound speaker group like "রাতুল ও টুকু")
            if (groupActorIndices.size > 1) {
                groupActorIndices.drop(1).forEach { other ->
                    addMotionWithContinuity(other, preset, cursorMs, dur, direction = if (actors[other].facingRight) 1 else -1, speed = speed, expression = expr)
                }
            } else if ("উভয়" in lower || "দুজন" in lower || "সবাই" in lower) {
                actors.indices.filter { it != targetIdx }.forEach { other ->
                    addMotionWithContinuity(other, preset, cursorMs, dur, direction = if (actors[other].facingRight) 1 else -1, speed = speed, expression = expr)
                }
            }

            val camZoom = if (preset == MotionPreset.TALK_SILENT || preset == MotionPreset.TALK_ON_PHONE) 1.54f else 1.32f
            focusCamera(actors[targetIdx].instance.id, cursorMs, cursorMs + dur, zoom = camZoom)
            cursorMs += dur
        }

        private fun resolveClauseActorIdx(lower: String, pinnedActorIdx: Int? = null): Int {
            if (pinnedActorIdx != null && pinnedActorIdx in actors.indices) return pinnedActorIdx
            // Check named match
            actors.forEachIndexed { idx, track ->
                val shortName = track.instance.name.lowercase()
                if (shortName.isNotBlank() && shortName in lower) return idx
            }
            if ("প্রথম" in lower) return 0
            if (("দ্বিতীয়" in lower || "আরেক" in lower || "অন্য" in lower) && actors.size >= 2) return 1
            // When talking after walking/meeting, preserve natural speaker turn
            return lastActiveActorIdx.coerceIn(0, (actors.size - 1).coerceAtLeast(0))
        }

        private fun setCharPosXKeyframe(charId: String, timeMs: Long, value: Float) {
            keyframes.removeAll {
                it.targetId == charId && it.targetType == KeyframeTargetType.CHAR_POS_X && it.timeMs == timeMs
            }
            keyframes += Keyframe(
                id = UUID.randomUUID().toString(),
                targetId = charId,
                targetType = KeyframeTargetType.CHAR_POS_X,
                timeMs = timeMs,
                value = value.coerceIn(0.06f, 0.94f),
                easing = EasingType.LINEAR
            )
        }

        private fun addMotionWithContinuity(
            actorIdx: Int,
            preset: MotionPreset,
            startMs: Long,
            durationMs: Long,
            direction: Int,
            speed: Float,
            expression: FacialExpression? = null
        ) {
            val actor = actors.getOrNull(actorIdx) ?: return
            val endMs = startMs + durationMs

            // Emit CHAR_POS_X continuity keyframes so MotionClip travelX is never double-counted
            // and subsequent clips start seamlessly from exact clampedEndX without snapping back.
            val rawTravel = computeMotionTravelDelta(preset, direction, speed)
            if (rawTravel != 0f) {
                val startX = actor.currentX
                val clampedEndX = (startX + rawTravel).coerceIn(0.07f, 0.93f)
                setCharPosXKeyframe(actor.instance.id, startMs, startX)
                setCharPosXKeyframe(actor.instance.id, endMs, startX)
                setCharPosXKeyframe(actor.instance.id, endMs + 1L, clampedEndX)
                actor.currentX = clampedEndX
                actor.facingRight = direction >= 0
            } else {
                setCharPosXKeyframe(actor.instance.id, startMs, actor.currentX)
            }

            motionClips += MotionClip(
                id = UUID.randomUUID().toString(),
                characterInstanceId = actor.instance.id,
                preset = preset,
                startTimeMs = startMs,
                endTimeMs = endMs,
                speed = speed,
                direction = direction,
                autoFootsteps = preset.hasFootsteps,
                trackRow = actorIdx
            )

            if (preset.hasFootsteps) {
                val footId = when (background) {
                    SceneBackground.PARK, SceneBackground.FOREST, SceneBackground.BD_VILLAGE_HOME -> "footstep_grass"
                    SceneBackground.BEACH -> "footstep_sand"
                    SceneBackground.BEDROOM, SceneBackground.LIVING_ROOM -> "footstep_wood"
                    else -> if (weather == WeatherType.RAIN) "footstep_rain" else "footstep_concrete"
                }
                audioClips += AudioClip(
                    id = UUID.randomUUID().toString(),
                    title = "পায়ের শব্দ",
                    trackType = AudioTrackType.SFX,
                    sourceType = AudioSourceType.BUILTIN,
                    assetId = footId,
                    startTimeMs = startMs,
                    trimStartMs = 0L,
                    trimEndMs = durationMs.coerceAtMost(3200L),
                    originalDurationMs = 2000L,
                    volume = 0.55f,
                    loop = true,
                    playbackSpeed = speed
                )
            }

            val resolvedExpr = expression ?: when (preset) {
                MotionPreset.EMOTION_HAPPY, MotionPreset.HAPPY_DANCE -> FacialExpression.LAUGH
                MotionPreset.EMOTION_SAD -> FacialExpression.CRY
                MotionPreset.EMOTION_ANGRY -> FacialExpression.ANGRY
                MotionPreset.EMOTION_SURPRISED -> FacialExpression.SURPRISED
                MotionPreset.EMOTION_SCARED -> FacialExpression.SHOCKED
                else -> FacialExpression.SMILE
            }
            faceClips += FaceClip(
                id = UUID.randomUUID().toString(),
                characterInstanceId = actor.instance.id,
                expression = resolvedExpr,
                eyeDirection = if (direction >= 0) EyeDirection.RIGHT else EyeDirection.LEFT,
                autoBlink = true,
                startTimeMs = startMs,
                endTimeMs = endMs,
                trackRow = actorIdx
            )
        }

        private fun computeMotionTravelDelta(preset: MotionPreset, dir: Int, speed: Float): Float {
            return when (preset) {
                MotionPreset.WALK, MotionPreset.JOG, MotionPreset.CREEP_GAP -> 0.22f * dir * speed
                MotionPreset.RUN, MotionPreset.SPRINT -> 0.36f * dir * speed
                MotionPreset.RIDE_BIKE -> 0.34f * dir * speed
                MotionPreset.DRIVE_CAR -> 0.34f * dir
                MotionPreset.RIDE_RICKSHAW -> 0.28f * dir
                MotionPreset.SLIDE -> 0.28f * dir * speed
                MotionPreset.SNATCH -> 0.24f * dir * speed
                MotionPreset.SOMERSAULT -> 0.20f * dir * speed
                MotionPreset.ROLL_PUSH -> 0.16f * dir * speed
                MotionPreset.CRAWL -> 0.15f * dir
                MotionPreset.CARRY -> 0.14f * dir
                else -> 0f
            }
        }

        private fun autoAttachClauseProps(
            actorIdx: Int,
            preset: MotionPreset,
            lower: String,
            startMs: Long,
            endMs: Long
        ) {
            val actor = actors.getOrNull(actorIdx) ?: return
            val propType = when (preset) {
                MotionPreset.RIDE_BIKE -> PropType.BICYCLE
                MotionPreset.RIDE_RICKSHAW -> PropType.RICKSHAW
                MotionPreset.DRIVE_CAR -> PropType.VEHICLE
                MotionPreset.TALK_ON_PHONE -> PropType.PHONE
                MotionPreset.DRINK -> PropType.TEA_CUP
                MotionPreset.EAT -> PropType.RICE_PLATE
                MotionPreset.WEIGH_GOODS -> PropType.WEIGHING_SCALE
                MotionPreset.PACK_INTO_BAG -> PropType.BAG
                MotionPreset.PAY_MONEY -> PropType.MONEY_NOTE
                MotionPreset.CAST_FISHING_NET -> PropType.FISHING_NET
                MotionPreset.POUR_TEA -> PropType.TEA_KETTLE
                MotionPreset.TEACH_BOARD -> PropType.BLACKBOARD
                else -> detectPropType(lower)
            } ?: return

            if (props.any { it.type == propType && it.attachedCharacterId == actor.instance.id && startMs in it.startTimeMs..(it.endTimeMs ?: Long.MAX_VALUE) }) {
                return
            }
            val isVehicle = propType in setOf(PropType.BICYCLE, PropType.RICKSHAW, PropType.VEHICLE, PropType.MOTORBIKE)
            val isHandHeld = propType in setOf(
                PropType.PHONE, PropType.TEA_CUP, PropType.RICE_PLATE, PropType.BAG, PropType.PARCEL,
                PropType.UMBRELLA, PropType.WEIGHING_SCALE, PropType.MONEY_NOTE, PropType.TEA_KETTLE,
                PropType.FISHING_NET, PropType.FISHING_ROD, PropType.FISH_BASKET
            )
            props += SceneProp(
                id = UUID.randomUUID().toString(),
                type = propType,
                label = propType.label,
                x = if (propType == PropType.BLACKBOARD) 0.20f else actor.currentX,
                y = if (propType == PropType.BLACKBOARD) 0.48f else actor.instance.y,
                scale = if (isVehicle) 1.55f else 0.95f,
                attachedCharacterId = if (isVehicle || isHandHeld) actor.instance.id else null,
                attachJoint = if (isVehicle) com.example.domain.model.RigJoint.HIP else com.example.domain.model.RigJoint.HAND_R,
                startTimeMs = startMs,
                endTimeMs = endMs
            )
        }

        private fun focusCamera(targetCharId: String?, startMs: Long, endMs: Long, zoom: Float, wide: Boolean = false) {
            val safeZoom = if (wide) zoom.coerceIn(1.0f, 1.35f) else zoom.coerceIn(1.0f, 1.85f)
            cameraCuts += CameraCutClip(
                id = UUID.randomUUID().toString(),
                cameraId = if (wide) "cam_wide" else "cam_story",
                startTimeMs = startMs,
                endTimeMs = endMs,
                motionType = if (wide) CameraMotionType.SMOOTH_TRANSITION else CameraMotionType.FOLLOW,
                targetCharacterId = if (wide) null else targetCharId,
                targetZoom = safeZoom
            )
        }

        fun finalizeScene(title: String, explicitDurationMs: Long? = null): StudioScene {
            if (actors.isEmpty()) {
                spawnCharacter("", "", 0.45f, true, 0L, 0)
            }
            val finalDur = maxOf(cursorMs + 600L, 5000L).coerceAtMost(600_000L)

            val heroId = actors.firstOrNull()?.instance?.id
            val carried = carriedPropByHero
            if (heroId != null && carried != null &&
                props.none { it.attachedCharacterId == heroId && it.type == carried && (it.endTimeMs ?: 0L) >= finalDur - 200L }
            ) {
                props += SceneProp(
                    id = UUID.randomUUID().toString(),
                    type = carried,
                    label = carried.label,
                    colorHex = if (carried == PropType.BAG) 0xFF059669 else 0xFFF59E0B,
                    scale = 0.92f,
                    zOrder = 5,
                    attachedCharacterId = heroId,
                    attachJoint = com.example.domain.model.RigJoint.HAND_L,
                    startTimeMs = carriedPropStartMs.coerceIn(0L, finalDur - 300L),
                    endTimeMs = finalDur
                )
            }

            val finalChars = actors.map { track ->
                track.instance.copy(endTimeMs = track.endTimeMs ?: finalDur)
            }

            // Ambient sound & mood BGM (dialogues stay intact when script includes spoken lines)
            val bgmId = when {
                lighting == LightingMood.NIGHT ||
                    background == SceneBackground.NIGHT_SCENE ||
                    proceduralSpec?.celestial in listOf(
                        com.example.domain.model.CelestialType.SPACE_PLANETS,
                        com.example.domain.model.CelestialType.NEBULA_GALAXY
                    ) -> "music_suspense"
                weather == WeatherType.RAIN -> "music_emotional"
                else -> "music_ambient"
            }
            audioClips += AudioClip(
                id = UUID.randomUUID().toString(),
                title = "গল্পের আবহ মিউজিক",
                trackType = AudioTrackType.MUSIC,
                sourceType = AudioSourceType.BUILTIN,
                assetId = bgmId,
                startTimeMs = 0L,
                trimStartMs = 0L,
                trimEndMs = 4800L,
                originalDurationMs = 4800L,
                volume = 0.22f,
                loop = true
            )
            if (weather == WeatherType.RAIN) {
                audioClips += AudioClip(
                    id = UUID.randomUUID().toString(),
                    title = "বৃষ্টির পরিবেশ শব্দ",
                    trackType = AudioTrackType.SFX,
                    sourceType = AudioSourceType.BUILTIN,
                    assetId = "env_rain",
                    startTimeMs = 0L,
                    trimStartMs = 0L,
                    trimEndMs = 3200L,
                    originalDurationMs = 3200L,
                    volume = 0.42f,
                    loop = true
                )
            }

            val camWide = CameraNode(id = "cam_wide", name = "ক্যামেরা ১: ওয়াইড")
            val camStory = CameraNode(
                id = "cam_story",
                name = "ক্যামেরা ২: অ্যাকশন ফোকাস",
                zoom = 1.32f,
                followCharacterId = finalChars.firstOrNull()?.id
            )
            val safeCuts = if (cameraCuts.isEmpty()) {
                listOf(CameraCutClip(UUID.randomUUID().toString(), camWide.id, 0L, finalDur, CameraMotionType.STATIC, targetZoom = 1.0f))
            } else cameraCuts.sortedBy { it.startTimeMs }

            val rawScene = StudioScene(
                id = UUID.randomUUID().toString(),
                name = title,
                background = background,
                proceduralSpec = proceduralSpec,
                lighting = lighting,
                weather = weather,
                durationMs = finalDur,
                characters = finalChars,
                props = props,
                motionClips = motionClips,
                faceClips = faceClips,
                audioClips = audioClips,
                cameras = listOf(camWide, camStory),
                cameraCuts = safeCuts,
                keyframes = keyframes.sortedBy { it.timeMs }
            )
            return if (explicitDurationMs != null && explicitDurationMs >= 3_000L) {
                scaleProjectToTargetDuration(listOf(rawScene), explicitDurationMs).first()
            } else {
                rawScene
            }
        }
    }

    // --- Shared NLP Detection Helpers ---

    fun detectBackground(lower: String): SceneBackground? = when {
        "চায়ের দোকান" in lower || "চা দোকান" in lower || "টং" in lower || "চা বানা" in lower -> SceneBackground.BD_TEA_STALL
        "নদী" in lower || "নৌকা" in lower || "ঘাট" in lower || "পুকুর" in lower || "জাল ফেল" in lower || "বেলে মাছ" in lower && "বাজার" !in lower && "বাড়ি" !in lower -> SceneBackground.BD_RIVER_BOAT
        "ডাইনিং" in lower || "খাবার ঘর" in lower -> SceneBackground.BD_DINING
        "শোবার ঘর" in lower || "বেডরুম" in lower || "বিছানা" in lower -> SceneBackground.BEDROOM
        "বসার ঘর" in lower || "ড্রয়িং" in lower -> SceneBackground.LIVING_ROOM
        "রান্নাঘর" in lower -> SceneBackground.KITCHEN
        "বাজার" in lower || "মার্কেট" in lower || "হাট" in lower || "দোকানদার" in lower || "বেচাকেনা" in lower -> SceneBackground.MARKET
        "বাড়ি" in lower || "বাসা" in lower || "উঠান" in lower -> SceneBackground.BD_VILLAGE_HOME
        "গ্রাম" in lower -> SceneBackground.VILLAGE
        "রেলস্টেশন" in lower || "রেল স্টেশন" in lower || "স্টেশন" in lower -> SceneBackground.TRAIN_STATION
        "বাস স্টেশন" in lower || "বাসস্ট্যান্ড" in lower -> SceneBackground.BUS_STATION
        "বিমানবন্দর" in lower || "এয়ারপোর্ট" in lower -> SceneBackground.AIRPORT
        "ক্লাস" in lower || "শ্রেণিকক্ষ" in lower || "ব্ল্যাকবোর্ড" in lower || "বেঞ্চ" in lower || "শিক্ষা দি" in lower || "পড়াচ্ছে" in lower -> SceneBackground.CLASSROOM
        "স্কুল" in lower || "ইস্কুল" in lower || "বিদ্যালয়" in lower -> SceneBackground.BD_SCHOOL
        "হাসপাতাল" in lower || "হসপিটাল" in lower -> SceneBackground.HOSPITAL
        "অফিস" in lower -> SceneBackground.OFFICE
        "রেস্টুরেন্ট" in lower || "হোটেল" in lower -> SceneBackground.RESTAURANT
        "খেলার মাঠ" in lower -> SceneBackground.PLAYGROUND
        "পার্ক" in lower || "বাগান" in lower -> SceneBackground.PARK
        "জঙ্গল" in lower || "বন" in lower -> SceneBackground.FOREST
        "পাহাড়" in lower -> SceneBackground.MOUNTAIN
        "সমুদ্র" in lower || "সৈকত" in lower -> SceneBackground.BEACH
        "ঢাকা" in lower || "শহর" in lower || "রাস্তা" in lower || "গলি" in lower -> SceneBackground.BD_CITY_STREET
        else -> null
    }

    fun detectLighting(lower: String): LightingMood? = when {
        "রাত" in lower || "নিশি" in lower || "অন্ধকার" in lower -> LightingMood.NIGHT
        "বিকেল" in lower || "সন্ধ্যা" in lower || "গোধূলি" in lower || "ভোর" in lower || "সূর্যাস্ত" in lower -> LightingMood.GOLDEN_HOUR
        "নিয়ন" in lower -> LightingMood.NEON_STUDIO
        "স্পটলাইট" in lower -> LightingMood.DRAMATIC_SPOTLIGHT
        "মেঘলা" in lower || "কুয়াশা" in lower -> LightingMood.OVERCAST
        "দিন" in lower || "সকাল" in lower || "রোদ" in lower -> LightingMood.DAYLIGHT
        else -> null
    }

    fun detectWeather(lower: String): WeatherType? = when {
        "বৃষ্টি" in lower || "বর্ষা" in lower -> WeatherType.RAIN
        "তুষার" in lower || "বরফ" in lower -> WeatherType.SNOW
        "ঝড়" in lower || "বাতাস" in lower -> WeatherType.WINDY
        "পাতা ঝর" in lower || "শরৎ" in lower -> WeatherType.LEAVES
        "আবহাওয়া পরিষ্কার" in lower || "বৃষ্টি থাম" in lower -> WeatherType.CLEAR
        else -> null
    }

    fun detectPropType(lower: String): PropType? = when {
        "দাঁড়িপাল্লা" in lower || "পাল্লা" in lower || "ওজন" in lower -> PropType.WEIGHING_SCALE
        "ব্ল্যাকবোর্ড" in lower || "বোর্ড" in lower -> PropType.BLACKBOARD
        "বেঞ্চ" in lower -> PropType.SCHOOL_BENCH
        "মাছের ঝুড়ি" in lower || ("ঝুড়ি" in lower && "মাছ" in lower) -> PropType.FISH_BASKET
        "জাল" in lower -> PropType.FISHING_NET
        "ছিপ" in lower || "বড়শি" in lower -> PropType.FISHING_ROD
        "কেতলি" in lower -> PropType.TEA_KETTLE
        "সবজি" in lower || "তরকারি" in lower -> PropType.VEGETABLE_BASKET
        "মাছ" in lower || "বেলে" in lower -> PropType.FISH
        "টাকা" in lower || "নোট" in lower || "পয়সা" in lower -> PropType.MONEY_NOTE
        "সাইকেল" in lower -> PropType.BICYCLE
        "রিকশা" in lower -> PropType.RICKSHAW
        "মোটরসাইকেল" in lower || "বাইক" in lower -> PropType.MOTORBIKE
        "গাড়ি" in lower || "সিএনজি" in lower -> PropType.VEHICLE
        "ট্রাক" in lower -> PropType.TRUCK
        "পার্সেল" in lower || "প্যাকেট" in lower || "বক্স" in lower -> PropType.PARCEL
        "ফোন" in lower || "মোবাইল" in lower -> PropType.PHONE
        "চায়ের কাপ" in lower || ("চা" in lower && ("খা" in lower || "পান" in lower || "কাপ" in lower || "দাও" in lower || "নি" in lower)) -> PropType.TEA_CUP
        "ভাত" in lower || "খাবার" in lower -> PropType.RICE_PLATE
        "ছাতা" in lower -> PropType.UMBRELLA
        "ব্যাগ" in lower || "থলে" in lower -> PropType.BAG
        "বই" in lower || "খাতা" in lower -> PropType.BOOK
        "চেয়ার" in lower -> PropType.CHAIR
        "টেবিল" in lower -> PropType.TABLE
        "ব্যাট" in lower || "ক্রিকেট" in lower -> PropType.CRICKET_BAT
        "বল" in lower || "খেলনা" in lower -> PropType.TOY
        "গাছ" in lower -> PropType.TREE
        else -> null
    }

    fun detectMotionPreset(lower: String): MotionPreset? = when {
        "দাঁড়িপাল্লা" in lower || "মাপে" in lower || "মাপা" in lower -> MotionPreset.WEIGH_GOODS
        "ব্যাগে" in lower || "ব্যাগের ভিতর" in lower || "থলেতে" in lower || ("ভিতর" in lower && "পড়ে" in lower) -> MotionPreset.PACK_INTO_BAG
        "টাকা দে" in lower || "টাকা দি" in lower || "দাম দি" in lower -> MotionPreset.PAY_MONEY
        "জাল ফেল" in lower || "ছিপ ফেল" in lower || "মাছ ধর" in lower -> MotionPreset.CAST_FISHING_NET
        "চা বানা" in lower || "চা ঢাল" in lower -> MotionPreset.POUR_TEA
        "শিক্ষা দি" in lower || "পড়াচ্ছে" in lower || "বোর্ডে" in lower -> MotionPreset.TEACH_BOARD
        "সালাম" in lower || "নমস্কার" in lower -> MotionPreset.GREET_SALAM
        "প্যাকেট দে" in lower || "হাতে দে" in lower -> MotionPreset.GIVE_OBJECT
        "প্যাকেট নে" in lower -> MotionPreset.RECEIVE_OBJECT
        "ফোনে কথা" in lower || "মোবাইলে কথা" in lower || "ফোন কর" in lower -> MotionPreset.TALK_ON_PHONE
        "কথা বল" in lower || "বলে" in lower || "জিজ্ঞাসা" in lower || "গল্প কর" in lower -> MotionPreset.TALK_SILENT
        "সাইকেল" in lower || "বাইক চালা" in lower -> MotionPreset.RIDE_BIKE
        "রিকশা" in lower -> MotionPreset.RIDE_RICKSHAW
        "গাড়ি চালা" in lower || "গাড়িতে চড়" in lower -> MotionPreset.DRIVE_CAR
        "দৌড়" in lower || "ছুট" in lower -> MotionPreset.RUN
        "সামনে আস" in lower -> MotionPreset.WALK_TOWARD
        "পিছনে যা" in lower -> MotionPreset.WALK_AWAY
        "হাঁট" in lower || "আসবে" in lower || "হেঁটে" in lower || "বের হবে" in lower -> MotionPreset.WALK
        "বসবে" in lower || "বসো" in lower || "বসে" in lower -> MotionPreset.SIT
        "মেঝেতে বস" in lower -> MotionPreset.SIT_FLOOR
        "শুয়ে" in lower || "শোও" in lower || "ঘুমা" in lower -> MotionPreset.LIE_DOWN
        "দাঁড়" in lower -> MotionPreset.STAND
        "লাফ" in lower -> MotionPreset.JUMP
        "চা খা" in lower || "চা পান" in lower || "পান কর" in lower -> MotionPreset.DRINK
        "ভাত খা" in lower || "খাবার খা" in lower -> MotionPreset.EAT
        "হাত নাড়" in lower || "ডাক" in lower || "বিদায়" in lower -> MotionPreset.WAVE
        "হাততালি" in lower || "তালি" in lower -> MotionPreset.CLAP
        "হাত তোল" in lower || "হাত তুল" in lower -> MotionPreset.RAISE_HAND
        "দেখাও" in lower || "ইশারা" in lower -> MotionPreset.POINT
        "নাচ" in lower -> MotionPreset.HAPPY_DANCE
        "খুশি" in lower || "উল্লাস" in lower || "হাস" in lower -> MotionPreset.EMOTION_HAPPY
        "কাঁদ" in lower || "দুঃখ" in lower -> MotionPreset.EMOTION_SAD
        "রাগ" in lower || "বকা" in lower -> MotionPreset.EMOTION_ANGRY
        "ভয়" in lower || "কাঁপ" in lower -> MotionPreset.EMOTION_SCARED
        "অবাক" in lower || "চমক" in lower -> MotionPreset.EMOTION_SURPRISED
        "কাজ" in lower || "পড়াশোনা" in lower || "লিখ" in lower -> MotionPreset.WORK_TYPING
        "বহন" in lower || "বয়ে নিয়ে" in lower -> MotionPreset.CARRY
        else -> null
    }

    fun detectExpression(lower: String): FacialExpression? = when {
        "উচ্চ হাসি" in lower || "খুব হাস" in lower || "অট্টহাসি" in lower -> FacialExpression.LAUGH
        "হাস" in lower || "খুশি" in lower || "মুচকি" in lower -> FacialExpression.SMILE
        "কাঁদ" in lower || "কান্না" in lower -> FacialExpression.CRY
        "দুঃখ" in lower || "মন খারাপ" in lower -> FacialExpression.SAD
        "রাগ" in lower -> FacialExpression.ANGRY
        "অবাক" in lower -> FacialExpression.SURPRISED
        "চমক" in lower || "ভয়" in lower -> FacialExpression.SHOCKED
        "লাজুক" in lower || "লজ্জা" in lower -> FacialExpression.SHY
        else -> null
    }

    fun detectSpeedModifier(lower: String): Float = when {
        "আস্তে আস্তে" in lower || "ধীরে ধীরে" in lower || "খুব ধীরে" in lower || "স্লো" in lower -> 0.62f
        "ধীরে" in lower || "আস্তে" in lower -> 0.72f
        "খুব দ্রুত" in lower || "জোরে ছুট" in lower -> 1.45f
        "দ্রুত" in lower || "জোরে" in lower -> 1.28f
        else -> 1.0f
    }

    private fun hasCharacterIndicator(lower: String): Boolean {
        val keys = listOf(
            "চরিত্র", "মানুষ", "লোক", "দাদু", "দাদি", "বাবা", "মা", "বউ", "স্ত্রী", "ছেলে", "মেয়ে",
            "শিশু", "ছাত্র", "ছাত্রী", "শিক্ষক", "শিক্ষিকা", "দোকানদার", "জেলে",
            "পুলিশ", "ডাক্তার", "কৃষক", "হিরো",
            "পাঞ্জাবি", "শাড়ি", "শাড়ী", "শার্ট", "হুডি", "চশমা", "টুপি"
        ) + knownNames.map { it.lowercase() }
        return keys.any { it in lower }
    }

    private fun extractCharacterReference(rawText: String, lower: String, activeScene: StudioScene?): String? {
        activeScene?.characters?.forEach { inst ->
            if (inst.name.lowercase() in lower) return inst.name
        }
        knownNames.firstOrNull { it.lowercase() in lower }?.let { return it }
        return when {
            "প্রথম" in lower -> "প্রথম"
            "দ্বিতীয়" in lower || "আরেক" in lower -> "দ্বিতীয়"
            else -> null
        }
    }
}
