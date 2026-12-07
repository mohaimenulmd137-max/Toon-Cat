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
import com.example.domain.model.PropType
import com.example.domain.model.SceneBackground
import com.example.domain.model.SceneCharacterInstance
import com.example.domain.model.SceneProp
import com.example.domain.model.ShoesStyle
import com.example.domain.model.StudioScene
import com.example.domain.model.TopClothingStyle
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
        val weather: WeatherType? = null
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
    val style: CharacterStyle = CharacterStyle.MODERN_2D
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
        "আরিফ", "মাসুদ", "রহিম", "করিম", "মামুন", "রফিক", "তুলি", "লিও", "মায়া", "নাদিয়া",
        "সারা", "টনি", "মন্টু", "কবির", "তারিক", "পিপ", "নোভা", "রিনা", "হাসান", "সাকিব",
        "মিম", "তানিয়া", "জামাল", "সুমন", "নাহিদ", "আকাশ", "মেঘ", "রিয়া"
    )

    private val sceneLocationTriggers: List<String> = listOf(
        "বাড়ি", "বাড়িতে", "বাসা", "বাসায়", "ঘরে", "বসার ঘর", "শোবার ঘর", "রান্নাঘর", "ডাইনিং",
        "চায়ের দোকান", "টং", "বাজার", "বাজারে", "স্কুল", "বিদ্যালয়", "ক্লাস", "রেলস্টেশন", "স্টেশন",
        "নদীর ঘাট", "নদী", "নৌকা", "হাসপাতাল", "অফিস", "পার্ক", "খেলার মাঠ", "জঙ্গল", "বন",
        "সমুদ্র", "পাহাড়", "ঢাকা", "শহর", "গ্রাম", "গ্রামে", "দৃশ্য ২", "পরের দৃশ্য", "দ্বিতীয় দৃশ্য"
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
        val clauseSeparators = listOf("।", "তারপর", "এরপর", "পরে ", "তখন", "শেষে", "একটা চরিত্র", "আরেকটা চরিত্র", "একজন ", "মুখোমুখি", "উত্তর", "বিদায়", "লোকজন", "গল্প", "দৃশ্য ২", "সিনেমা")
        val sepHits = clauseSeparators.count { it in lower }
        val actionVerbs = listOf("আসবে", "আসে", "হাঁট", "দাঁড়া", "কথা বল", "উত্তর", "বিদায়", "চলে গে", "যাবে", "চালা", "হাস", "কাঁদ", "খাব", "পান", "দৌড়", "নাচ", "বস")
        val verbHits = actionVerbs.count { it in lower }
        return sepHits >= 2 || verbHits >= 2 || lower.length > 68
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

        // 8. Pure Environment Change (weather / lighting / background without character actions)
        val envBg = detectBackground(lower)
        val envLight = detectLighting(lower)
        val envWeather = detectWeather(lower)
        val detectedMotion = detectMotionPreset(lower)
        val detectedExpr = detectExpression(lower)
        val detectedProp = detectPropType(lower)

        if ((envBg != null || envLight != null || envWeather != null) && detectedMotion == null && detectedExpr == null && detectedProp == null) {
            return VoiceControlAction.EnvironmentCommand(envBg, envLight, envWeather)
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
    fun parseCharacterSpec(rawClause: String, lower: String = rawClause.lowercase()): CharacterLookSpec {
        val explicitName = knownNames.firstOrNull { it.lowercase() in lower }
        val isFemale = listOf("মা", "নাদিয়া", "মায়া", "সারা", "রিনা", "তুলি", "দাদি", "মেয়ে", "মহিলা", "ছাত্রী", "বোন", "আপা", "শাড়ি", "সালোয়ার").any { it in lower }
        val isChild = listOf("শিশু", "বাচ্চা", "ছোট ছেলে", "ছোট মেয়ে", "খোকা", "খুকু", "পিপ").any { it in lower }
        val isElder = listOf("বৃদ্ধ", "দাদু", "দাদা", "দাদি", "নানা", "নানি", "বয়স্ক", "সাদা চুল").any { it in lower }
        val isPolice = listOf("পুলিশ", "অফিসার", "দারোগা", "কবির").any { it in lower }
        val isDoctor = listOf("ডাক্তার", "চিকিৎসক", "নার্স", "তারিক").any { it in lower }
        val isFarmer = listOf("কৃষক", "চাষি", "মাথাল", "রহিম").any { it in lower }
        val isStudent = listOf("ছাত্র", "ছাত্রী", "স্কুল", "ইউনিফর্ম", "রফিক", "তুলি").any { it in lower }
        val isHero = listOf("সুপারহিরো", "হিরো", "ক্যাপ্টেন", "কেপ", "মাস্ক", "নোভা").any { it in lower }

        val topStyle = when {
            "পাঞ্জাবি" in lower || "পাঞ্জাবী" in lower -> TopClothingStyle.PUNJABI
            "শাড়ি" in lower || "শাড়ী" in lower -> TopClothingStyle.SAREE
            "সালোয়ার" in lower || "কামিজ" in lower -> TopClothingStyle.SALWAR_KAMEEZ
            "ফতুয়া" in lower -> TopClothingStyle.FOTUA
            "হুডি" in lower -> TopClothingStyle.HOODIE
            "জ্যাকেট" in lower || "কোট" in lower -> TopClothingStyle.JACKET
            "ইউনিফর্ম" in lower || isPolice || isStudent -> TopClothingStyle.UNIFORM
            "শার্ট" in lower && "টি-শার্ট" !in lower -> TopClothingStyle.SHIRT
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
            style = style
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

    /**
     * Full AI-like Multi-Scene Narrative Story & Video Builder.
     * Understands free-form spoken Bengali including multi-scene journeys,
     * dynamic character appearances/counts, slow/fast motions, face-to-face stops,
     * turn-taking talking & replies, mutual goodbyes, exits, crowds, and bounded cameras.
     */
    fun buildStoryProjectFromVoice(
        spokenStory: String,
        availableCharacters: List<CartoonCharacter>,
        fps: Int = 24
    ): VoiceStoryBuildResult {
        val raw = spokenStory.trim().ifBlank {
            "একটা চরিত্র আসবে আস্তে আস্তে হাঁটবে পরে আরেকটা চরিত্র আসবে তার মুখোমুখি দাঁড়াবে কথা বলবে উত্তর দিবে একে অপরকে বিদায় দিবে চলে গেল"
        }
        val rawClauses = splitIntoStoryClauses(raw)
        val sceneChunks = groupClausesIntoScenes(rawClauses, raw.lowercase())

        val createdCharacters = mutableListOf<CartoonCharacter>()
        val usedLibraryIds = mutableSetOf<String>()
        val builtScenes = mutableListOf<StudioScene>()
        val breakdownSteps = mutableListOf<String>()

        var primaryHeroModel: CartoonCharacter? = null
        var previousBackground: SceneBackground? = null

        sceneChunks.forEachIndexed { sceneIdx, chunk ->
            val chunkText = chunk.joinToString(" । ")
            val chunkLower = chunkText.lowercase()
            val bg = detectBackground(chunkLower) ?: if (sceneIdx == 0) SceneBackground.BD_VILLAGE_HOME else SceneBackground.LIVING_ROOM
            val lighting = detectLighting(chunkLower) ?: LightingMood.DAYLIGHT
            val weather = detectWeather(chunkLower) ?: WeatherType.CLEAR

            val sceneBuilder = MutableSceneTimeline(
                sceneIndex = sceneIdx,
                background = bg,
                lighting = lighting,
                weather = weather,
                library = availableCharacters,
                usedLibraryIds = usedLibraryIds,
                createdCharacters = createdCharacters
            )

            // Carry primary hero into subsequent scenes if referenced ("প্রথম চরিত্র", "সে", or default continuation)
            val carriedHero = primaryHeroModel
            if (sceneIdx > 0 && carriedHero != null) {
                sceneBuilder.addExistingHero(carriedHero, startX = 0.24f, facingRight = true, startMs = 0L)
            }

            chunk.forEach { clause ->
                sceneBuilder.applyClause(clause)
            }

            // If a new hero was created in scene 0, save for subsequent scenes
            if (sceneIdx == 0) {
                primaryHeroModel = sceneBuilder.firstHeroModel()
            }

            val finishedScene = sceneBuilder.finalizeScene(
                title = buildSceneTitle(sceneIdx, bg, previousBackground)
            )
            previousBackground = bg
            builtScenes += finishedScene
            breakdownSteps += "দৃশ্য ${sceneIdx + 1} (${bg.label}): ${finishedScene.characters.size} জন চরিত্র, ${finishedScene.motionClips.size}টি অ্যাকশন, ${"%.1f".format(finishedScene.durationMs / 1000f)} সে."
        }

        val projName = "ভয়েস AI গল্প: ${raw.take(22).trim()}"
        val project = AnimationProject(
            id = UUID.randomUUID().toString(),
            name = projName,
            description = raw,
            fps = fps,
            aspectRatio = ExportAspectRatio.LANDSCAPE_16_9,
            activeSceneIndex = 0,
            scenes = builtScenes
        )

        val totalSec = builtScenes.sumOf { it.durationMs } / 1000f
        val summary = "${builtScenes.size}টি দৃশ্য (${"%.1f".format(totalSec)} সে.), ${builtScenes.sumOf { it.characters.size }}টি চরিত্র ও ${builtScenes.sumOf { it.motionClips.size }}টি অ্যাকশন তৈরি হয়েছে।"
        return VoiceStoryBuildResult(
            project = project,
            createdCharacters = createdCharacters,
            breakdownSteps = breakdownSteps,
            summary = summary
        )
    }

    private fun buildSceneTitle(idx: Int, bg: SceneBackground, prev: SceneBackground?): String {
        return "দৃশ্য ${idx + 1}: ${bg.label}"
    }

    private fun splitIntoStoryClauses(raw: String): List<String> {
        // First normalize punctuation to delimiter |
        var normalized = raw
            .replace("।", "|")
            .replace("\n", "|")
            .replace(";", "|")
            .replace("!", "|")
            .replace("?", "|")
            .replace(",", "|")

        // Also split before sequence/scene markers cleanly
        val splitMarkers = listOf(
            "তারপর", "এরপর", "এর পর", "পরে ", "তখন", "হঠাৎ", "শেষে", "অবশেষে"
        )
        splitMarkers.forEach { marker ->
            normalized = normalized.replace(marker, "|$marker")
        }

        // Also break within very long clauses on clear independent action verbs
        val rawParts = normalized.split("|")
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val refined = mutableListOf<String>()
        rawParts.forEach { part ->
            if (part.length > 26) {
                var sub = part
                // Split after "আসবে " only if not immediately followed by speed/walk manner for the same entry
                val entryMannerFollows = listOf("আস্তে", "ধীরে", "দ্রুত", "জোরে", "হাঁট", "দৌড়").any { m ->
                    sub.contains("আসবে $m")
                }
                if (!entryMannerFollows) {
                    sub = sub.replace("আসবে ", "আসবে |")
                }
                // Split after "যাবে " only if not immediately followed by destination location
                val locationFollows = sceneLocationTriggers.any { loc -> sub.contains("যাবে $loc") }
                if (!locationFollows) {
                    sub = sub.replace("যাবে ", "যাবে |")
                }
                listOf("হাঁটবে ", "দাঁড়াবে ", "বলবে ", "দিবে ", "গেল ", "থাকবে ", "হাসবে ", "কাঁদবে ").forEach { verb ->
                    sub = sub.replace(verb, "$verb|")
                }
                sub.split("|").map { it.trim() }.filter { it.isNotBlank() }.forEach { refined += it }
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
            val clauseBg = detectBackground(lower)
            val isTransitionVerb = "যাবে" in lower || "গেল" in lower || "পৌঁছা" in lower || "ঢুক" in lower || "এলো" in lower || "রওনা" in lower
            val isSeqMarker = "তারপর" in lower || "এরপর" in lower || "পরে" in lower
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
        private var lighting: LightingMood,
        private var weather: WeatherType,
        private val library: List<CartoonCharacter>,
        private val usedLibraryIds: MutableSet<String>,
        private val createdCharacters: MutableList<CartoonCharacter>
    ) {
        private data class ActorTrack(
            val instance: SceneCharacterInstance,
            val model: CartoonCharacter,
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

        fun firstHeroModel(): CartoonCharacter? = actors.firstOrNull()?.model

        fun addExistingHero(model: CartoonCharacter, startX: Float, facingRight: Boolean, startMs: Long): Int {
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
            actors += ActorTrack(inst, model, startX, facingRight)
            return actors.lastIndex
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
            val model = resolveOrBuildCharacter(
                spec = spec,
                library = library,
                excludeIds = usedLibraryIds,
                fallbackIndex = fallbackIdx,
                allowCreateCustom = true
            )
            usedLibraryIds += model.id
            if (!model.isTemplate && createdCharacters.none { it.id == model.id }) {
                createdCharacters += model
            }
            return addExistingHero(model, startX, facingRight, startMs)
        }

        private fun ensureAtLeastActors(count: Int, clause: String, lower: String) {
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

        fun applyClause(clause: String) {
            val lower = clause.lowercase()

            // Update lighting/weather if clause mentions them mid-scene
            detectLighting(lower)?.let { lighting = it }
            detectWeather(lower)?.let { weather = it }
            detectBackground(lower)?.let { if (actors.isEmpty()) background = it }

            // Handle crowd / extra family members ("আরও লোকজন", "সবাই", "অনেক মানুষ", "বন্ধুরা")
            if ("আরও লোকজন" in lower || "অনেক লোক" in lower || "লোকজন" in lower || "পরিবার" in lower || "সবাই" in lower || "বন্ধুরা" in lower) {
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

            // Reply ("উত্তর দিবে", "প্রতিউত্তর", "জবাব")
            if ("উত্তর" in lower || "জবাব" in lower || "বললো সে" in lower) {
                ensureAtLeastActors(2, clause, lower)
                val replyIdx = if (lastSpeakerIdx == 0) 1 else 0
                lastSpeakerIdx = replyIdx
                lastActiveActorIdx = replyIdx
                val otherX = actors.getOrNull(if (replyIdx == 0) 1 else 0)?.currentX ?: 0.5f
                val dir = if (otherX >= actors[replyIdx].currentX) 1 else -1
                val dur = 2600L
                val expr = detectExpression(lower) ?: FacialExpression.SMILE
                addMotionWithContinuity(replyIdx, MotionPreset.TALK_SILENT, cursorMs, dur, direction = dir, speed = 1.0f, expression = expr)
                focusCamera(actors[replyIdx].instance.id, cursorMs, cursorMs + dur, zoom = 1.56f)
                cursorMs += dur
                return
            }

            // Departure / Exit ("চলে গেল", "চলে যাবে", "প্রস্থান")
            if (("চলে গেল" in lower || "চলে যা" in lower || "বের হয়ে গে" in lower) && "যাবে বাড়ি" !in lower) {
                val targetIdx = resolveClauseActorIdx(lower)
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
            val targetIdx = resolveClauseActorIdx(lower)
            val speed = detectSpeedModifier(lower)
            val preset = detectMotionPreset(lower) ?: when {
                "কথা" in lower || "বল" in lower || "জিজ্ঞাসা" in lower -> MotionPreset.TALK_SILENT
                "হাস" in lower -> MotionPreset.EMOTION_HAPPY
                "কাঁদ" in lower -> MotionPreset.EMOTION_SAD
                "রাগ" in lower -> MotionPreset.EMOTION_ANGRY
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
            val expr = detectExpression(lower)
            addMotionWithContinuity(targetIdx, preset, cursorMs, dur, direction = dir, speed = speed, expression = expr)

            // Attach prop automatically for phone / tea / eat / bike / rickshaw / car
            autoAttachClauseProps(targetIdx, preset, lower, cursorMs, cursorMs + dur)

            // Check if clause mentions an additional simultaneous actor action (e.g. "হাসে" for both)
            if ("উভয়" in lower || "দুজন" in lower || "সবাই" in lower) {
                actors.indices.filter { it != targetIdx }.forEach { other ->
                    addMotionWithContinuity(other, preset, cursorMs, dur, direction = if (actors[other].facingRight) 1 else -1, speed = speed, expression = expr)
                }
            }

            val camZoom = if (preset == MotionPreset.TALK_SILENT || preset == MotionPreset.TALK_ON_PHONE) 1.54f else 1.32f
            focusCamera(actors[targetIdx].instance.id, cursorMs, cursorMs + dur, zoom = camZoom)
            cursorMs += dur
        }

        private fun resolveClauseActorIdx(lower: String): Int {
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
                else -> detectPropType(lower)
            } ?: return

            if (props.any { it.type == propType && it.attachedCharacterId == actor.instance.id && startMs in it.startTimeMs..(it.endTimeMs ?: Long.MAX_VALUE) }) {
                return
            }
            val isVehicle = propType in setOf(PropType.BICYCLE, PropType.RICKSHAW, PropType.VEHICLE, PropType.MOTORBIKE)
            props += SceneProp(
                id = UUID.randomUUID().toString(),
                type = propType,
                label = propType.label,
                x = actor.currentX,
                y = actor.instance.y,
                scale = if (isVehicle) 1.55f else 0.95f,
                attachedCharacterId = if (isVehicle || propType in setOf(PropType.PHONE, PropType.TEA_CUP, PropType.RICE_PLATE, PropType.BAG, PropType.PARCEL, PropType.UMBRELLA)) actor.instance.id else null,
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

        fun finalizeScene(title: String): StudioScene {
            if (actors.isEmpty()) {
                spawnCharacter("", "", 0.45f, true, 0L, 0)
            }
            val finalDur = maxOf(cursorMs + 600L, 5000L).coerceAtMost(360_000L)

            val finalChars = actors.map { track ->
                track.instance.copy(endTimeMs = track.endTimeMs ?: finalDur)
            }

            // Ambient sound & mood BGM (NO voice/TTS tracks!)
            val bgmId = when {
                lighting == LightingMood.NIGHT || background == SceneBackground.NIGHT_SCENE -> "music_suspense"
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
                volume = 0.24f,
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

            return StudioScene(
                id = UUID.randomUUID().toString(),
                name = title,
                background = background,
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
        }
    }

    // --- Shared NLP Detection Helpers ---

    fun detectBackground(lower: String): SceneBackground? = when {
        "চায়ের দোকান" in lower || "চা দোকান" in lower || "টং" in lower -> SceneBackground.BD_TEA_STALL
        "নদী" in lower || "নৌকা" in lower || "ঘাট" in lower -> SceneBackground.BD_RIVER_BOAT
        "ডাইনিং" in lower || "খাবার ঘর" in lower -> SceneBackground.BD_DINING
        "শোবার ঘর" in lower || "বেডরুম" in lower || "বিছানা" in lower -> SceneBackground.BEDROOM
        "বসার ঘর" in lower || "ড্রয়িং" in lower -> SceneBackground.LIVING_ROOM
        "রান্নাঘর" in lower -> SceneBackground.KITCHEN
        "বাড়ি" in lower || "বাসা" in lower || "উঠান" in lower -> SceneBackground.BD_VILLAGE_HOME
        "গ্রাম" in lower -> SceneBackground.VILLAGE
        "রেলস্টেশন" in lower || "রেল স্টেশন" in lower || "স্টেশন" in lower -> SceneBackground.TRAIN_STATION
        "বাস স্টেশন" in lower || "বাসস্ট্যান্ড" in lower -> SceneBackground.BUS_STATION
        "বিমানবন্দর" in lower || "এয়ারপোর্ট" in lower -> SceneBackground.AIRPORT
        "স্কুল" in lower || "বিদ্যালয়" in lower -> SceneBackground.BD_SCHOOL
        "ক্লাস" in lower || "শ্রেণিকক্ষ" in lower -> SceneBackground.CLASSROOM
        "বাজার" in lower || "মার্কেট" in lower -> SceneBackground.MARKET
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
        "বিকেল" in lower || "সন্ধ্যা" in lower || "গোধূলি" in lower || "ভোর" in lower -> LightingMood.GOLDEN_HOUR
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
        "সাইকেল" in lower -> PropType.BICYCLE
        "রিকশা" in lower -> PropType.RICKSHAW
        "মোটরসাইকেল" in lower || "বাইক" in lower -> PropType.MOTORBIKE
        "গাড়ি" in lower || "সিএনজি" in lower -> PropType.VEHICLE
        "ট্রাক" in lower -> PropType.TRUCK
        "পার্সেল" in lower || "বক্স" in lower -> PropType.PARCEL
        "ফোন" in lower || "মোবাইল" in lower -> PropType.PHONE
        "চায়ের কাপ" in lower || ("চা" in lower && ("খা" in lower || "পান" in lower || "কাপ" in lower || "দাও" in lower)) -> PropType.TEA_CUP
        "ভাত" in lower || "খাবার" in lower -> PropType.RICE_PLATE
        "ছাতা" in lower -> PropType.UMBRELLA
        "ব্যাগ" in lower -> PropType.BAG
        "বই" in lower || "খাতা" in lower -> PropType.BOOK
        "চেয়ার" in lower || "বেঞ্চ" in lower -> PropType.CHAIR
        "টেবিল" in lower -> PropType.TABLE
        "ব্যাট" in lower || "ক্রিকেট" in lower -> PropType.CRICKET_BAT
        "বল" in lower || "খেলনা" in lower -> PropType.TOY
        "গাছ" in lower -> PropType.TREE
        else -> null
    }

    fun detectMotionPreset(lower: String): MotionPreset? = when {
        "ফোনে কথা" in lower || "মোবাইলে কথা" in lower || "ফোন কর" in lower -> MotionPreset.TALK_ON_PHONE
        "কথা বল" in lower || "বলে" in lower || "জিজ্ঞাসা" in lower || "গল্প কর" in lower -> MotionPreset.TALK_SILENT
        "সাইকেল" in lower || "বাইক চালা" in lower -> MotionPreset.RIDE_BIKE
        "রিকশা" in lower -> MotionPreset.RIDE_RICKSHAW
        "গাড়ি চালা" in lower -> MotionPreset.DRIVE_CAR
        "দৌড়" in lower || "ছুট" in lower -> MotionPreset.RUN
        "সামনে আস" in lower -> MotionPreset.WALK_TOWARD
        "পিছনে যা" in lower -> MotionPreset.WALK_AWAY
        "হাঁট" in lower || "আসবে" in lower || "হেঁটে" in lower -> MotionPreset.WALK
        "বসবে" in lower || "বসো" in lower || "বসে" in lower -> MotionPreset.SIT
        "মেঝেতে বস" in lower -> MotionPreset.SIT_FLOOR
        "শুয়ে" in lower || "শোও" in lower || "ঘুমা" in lower -> MotionPreset.LIE_DOWN
        "দাঁড়" in lower -> MotionPreset.STAND
        "লাফ" in lower -> MotionPreset.JUMP
        "চা খা" in lower || "পান কর" in lower -> MotionPreset.DRINK
        "ভাত খা" in lower || "খাবার খা" in lower -> MotionPreset.EAT
        "হাত নাড়" in lower || "ডাক" in lower || "বিদায়" in lower -> MotionPreset.WAVE
        "হাততালি" in lower || "তালি" in lower -> MotionPreset.CLAP
        "হাত তোল" in lower -> MotionPreset.RAISE_HAND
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
            "চরিত্র", "মানুষ", "লোক", "দাদু", "দাদি", "বাবা", "মা", "ছেলে", "মেয়ে",
            "শিশু", "ছাত্র", "ছাত্রী", "পুলিশ", "ডাক্তার", "কৃষক", "হিরো",
            "পাঞ্জাবি", "শাড়ি", "শার্ট", "হুডি", "চশমা", "টুপি"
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
