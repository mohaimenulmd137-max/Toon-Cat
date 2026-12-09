package com.example

import androidx.compose.ui.geometry.Offset
import com.example.data.ai.PlaceholderAiRepository
import com.example.data.local.ProjectRepository
import com.example.domain.model.BodyConfig
import com.example.domain.model.CharacterPose
import com.example.domain.model.MotionClip
import com.example.domain.model.MotionPreset
import com.example.domain.model.RigJoint
import com.example.domain.model.SceneCharacterInstance
import com.example.domain.model.StudioScene
import com.example.domain.model.Viseme
import com.example.engine.AnimationEvaluator
import com.example.engine.AutomationEngine
import com.example.engine.LipSyncEngine
import com.example.engine.RigSolver
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `rig solver computes all 24 connected anatomical joints`() {
        val rig = RigSolver.solveRig(
            rootGroundPos = Offset(200f, 400f),
            baseHeightPx = 300f,
            body = BodyConfig(),
            headSizeScale = 1.0f,
            pose = CharacterPose(),
            facingRight = true
        )
        assertEquals(RigJoint.entries.size, rig.joints.size)
        assertTrue((rig.joints[RigJoint.HEAD]?.y ?: 999f) < (rig.joints[RigJoint.HIP]?.y ?: 0f))
    }

    @Test
    fun `two bone IK solver updates shoulder and elbow angles toward target`() {
        val rig = RigSolver.solveRig(
            rootGroundPos = Offset(200f, 400f),
            baseHeightPx = 300f,
            body = BodyConfig(),
            headSizeScale = 1.0f,
            pose = CharacterPose(),
            facingRight = true
        )
        val shoulderR = rig.joints[RigJoint.SHOULDER_R]!!
        val (upperDeg, lowerDeg) = RigSolver.solveTwoBoneIK(
            rootPos = shoulderR,
            targetPos = Offset(shoulderR.x + 80f, shoulderR.y - 40f),
            len1 = rig.upperArmLen,
            len2 = rig.lowerArmLen,
            bendSign = -1f,
            facingRight = true
        )
        assertTrue(upperDeg.isFinite())
        assertTrue(lowerDeg.isFinite())
        assertNotEquals(0f, upperDeg, 0.01f)
    }

    @Test
    fun `lip sync maps dialogue text to non-rest visemes`() {
        val visemes = ("Hello world!").map { LipSyncEngine.charToViseme(it) }
        assertTrue(visemes.any { it != Viseme.REST })
        val peaks = LipSyncEngine.generateWaveformPeaksForDialogue("Hello cartoon world!", 2000L)
        assertTrue(peaks.isNotEmpty())
    }

    @Test
    fun `walk animation and automation add motion and footsteps`() {
        val charInst = SceneCharacterInstance(id = "c1", characterId = "char_leo", name = "Leo")
        val scene = StudioScene(id = "s1", name = "Park", characters = listOf(charInst))
        val automated = AutomationEngine.applyWalkAutomation(
            scene = scene,
            characterInstanceId = "c1",
            startTimeMs = 0L,
            durationMs = 2400L,
            speed = 1.0f,
            direction = 1,
            addFootsteps = true
        )
        assertEquals(1, automated.motionClips.size)
        assertTrue(automated.audioClips.isNotEmpty())

        val eval0 = AnimationEvaluator.evaluateScene(automated, 0L)
        val evalMid = AnimationEvaluator.evaluateScene(automated, 1200L)
        assertNotEquals(eval0.characters.first().x, evalMid.characters.first().x, 0.001f)
    }

    @Test
    fun `procedural dance motion animates limb angles`() {
        val charInst = SceneCharacterInstance(id = "c1", characterId = "char_leo", name = "Leo")
        val clip = MotionClip("m1", "c1", MotionPreset.HAPPY_DANCE, 0L, 3000L)
        val scene = StudioScene(id = "s1", name = "Stage", characters = listOf(charInst), motionClips = listOf(clip))
        val eval = AnimationEvaluator.evaluateScene(scene, 750L)
        assertTrue(eval.characters.first().pose.jointAngles.isNotEmpty())
    }

    @Test
    fun `placeholder AI generator creates multi-character scene with transparent notice`() = runTest {
        val repo = PlaceholderAiRepository()
        val chars = ProjectRepository.defaultCharacterLibrary()
        val result = repo.generateAnimationFromPrompt(
            prompt = "Two characters walk in the park, talk, and laugh together",
            availableCharacters = chars
        )
        assertTrue(result.isPlaceholderOrOffline)
        assertTrue(result.noticeMessage.contains("Firebase AI Logic"))
        assertEquals(2, result.scene.characters.size)
        assertTrue(result.scene.motionClips.isNotEmpty())
        assertTrue(result.scene.audioClips.isNotEmpty())
        assertTrue(result.scene.cameraCuts.isNotEmpty())
    }

    @Test
    fun `character and prop timeline bounds control visibility in animation evaluator`() {
        val earlyChar = SceneCharacterInstance(
            id = "c_early",
            characterId = "char_leo",
            name = "Leo",
            startTimeMs = 1000L,
            endTimeMs = 2500L,
            trackRow = 0
        )
        val lateProp = com.example.domain.model.SceneProp(
            id = "p_late",
            type = com.example.domain.model.PropType.PHONE,
            label = "Smartphone",
            startTimeMs = 2000L,
            endTimeMs = 4000L,
            trackRow = 1
        )
        val scene = StudioScene(
            id = "s_bounds",
            name = "Timeline Span Test",
            durationMs = 5000L,
            characters = listOf(earlyChar),
            props = listOf(lateProp)
        )
        val evalAt500 = AnimationEvaluator.evaluateScene(scene, 500L)
        assertTrue(evalAt500.characters.isEmpty())
        assertTrue(evalAt500.props.isEmpty())

        val evalAt2200 = AnimationEvaluator.evaluateScene(scene, 2200L)
        assertEquals(1, evalAt2200.characters.size)
        assertEquals(1, evalAt2200.props.size)

        val evalAt3000 = AnimationEvaluator.evaluateScene(scene, 3000L)
        assertTrue(evalAt3000.characters.isEmpty())
        assertEquals(1, evalAt3000.props.size)
    }

    @Test
    fun `camera smoothly transitions from one character to another across cuts`() {
        val charA = SceneCharacterInstance(id = "ca", characterId = "char_leo", name = "Leo", x = 0.22f, y = 0.77f)
        val charB = SceneCharacterInstance(id = "cb", characterId = "char_maya", name = "Maya", x = 0.80f, y = 0.77f)
        val cutA = com.example.domain.model.CameraCutClip(
            id = "cut_a",
            cameraId = "cam1",
            startTimeMs = 0L,
            endTimeMs = 2000L,
            motionType = com.example.domain.model.CameraMotionType.FOLLOW,
            targetCharacterId = "ca",
            targetZoom = 1.85f
        )
        val cutB = com.example.domain.model.CameraCutClip(
            id = "cut_b",
            cameraId = "cam1",
            startTimeMs = 2000L,
            endTimeMs = 5000L,
            motionType = com.example.domain.model.CameraMotionType.SMOOTH_TRANSITION,
            targetCharacterId = "cb",
            targetZoom = 1.85f
        )
        val scene = StudioScene(
            id = "s_cam",
            name = "Multi-Char Cam",
            durationMs = 5000L,
            characters = listOf(charA, charB),
            cameras = listOf(com.example.domain.model.CameraNode("cam1", "Cam 1")),
            cameraCuts = listOf(cutA, cutB)
        )
        val evalOnA = AnimationEvaluator.evaluateScene(scene, 1000L)
        val evalMidTransition = AnimationEvaluator.evaluateScene(scene, 2375L)
        val evalOnB = AnimationEvaluator.evaluateScene(scene, 3500L)

        assertTrue(evalOnA.camera.panX < -0.2f)
        assertTrue(evalMidTransition.camera.panX > evalOnA.camera.panX)
        assertTrue(evalMidTransition.camera.panX < evalOnB.camera.panX)
        assertTrue(evalOnB.camera.panX > 0.2f)
    }

    @Test
    fun `default character library contains 12 ready made diverse characters`() {
        val library = ProjectRepository.defaultCharacterLibrary()
        assertTrue(library.size >= 12)
        assertEquals(library.size, library.map { it.id }.distinct().size)
    }

    @Test
    fun `walk toward and walk away resolve front and back view angles with perspective scale`() {
        val chFront = SceneCharacterInstance(
            id = "c_toward",
            characterId = "char_leo",
            name = "Leo",
            scale = 1.0f
        )
        val towardClip = MotionClip("m_toward", "c_toward", MotionPreset.WALK_TOWARD, 0L, 2000L)
        val sceneToward = StudioScene(
            id = "s_toward",
            name = "Walk Toward",
            characters = listOf(chFront),
            motionClips = listOf(towardClip)
        )
        val evalTowardStart = AnimationEvaluator.evaluateScene(sceneToward, 100L).characters.first()
        val evalTowardEnd = AnimationEvaluator.evaluateScene(sceneToward, 1900L).characters.first()
        assertEquals(com.example.domain.model.CharacterViewAngle.FRONT, evalTowardEnd.viewAngle)
        assertTrue(evalTowardEnd.scale > evalTowardStart.scale)

        val awayClip = MotionClip("m_away", "c_toward", MotionPreset.WALK_AWAY, 0L, 2000L)
        val sceneAway = StudioScene(
            id = "s_away",
            name = "Walk Away",
            characters = listOf(chFront),
            motionClips = listOf(awayClip)
        )
        val evalAwayStart = AnimationEvaluator.evaluateScene(sceneAway, 100L).characters.first()
        val evalAwayEnd = AnimationEvaluator.evaluateScene(sceneAway, 1900L).characters.first()
        assertEquals(com.example.domain.model.CharacterViewAngle.BACK, evalAwayEnd.viewAngle)
        assertTrue(evalAwayEnd.scale < evalAwayStart.scale)
    }

    @Test
    fun `human sitting and lying postures and elevated table placement stay valid`() {
        val ch = SceneCharacterInstance(
            id = "c_table",
            characterId = "char_maya",
            name = "Maya",
            x = 0.50f,
            y = 0.20f,
            scale = 2.4f
        )
        val sitFloorClip = MotionClip("m_floor", "c_table", MotionPreset.SIT_FLOOR, 0L, 2000L)
        val sceneFloor = StudioScene(
            id = "s_floor",
            name = "Sit On Table / Floor",
            characters = listOf(ch),
            motionClips = listOf(sitFloorClip)
        )
        val evalFloor = AnimationEvaluator.evaluateScene(sceneFloor, 1000L).characters.first()
        assertEquals(0.20f, evalFloor.y, 0.01f)
        assertEquals(2.4f, evalFloor.scale, 0.01f)
        assertTrue(evalFloor.pose.jointAngles.containsKey(RigJoint.UPPER_LEG_L.name))

        val lieClip = MotionClip("m_lie", "c_table", MotionPreset.LIE_DOWN, 0L, 2000L)
        val sceneLie = StudioScene(
            id = "s_lie",
            name = "Lie Down",
            characters = listOf(ch),
            motionClips = listOf(lieClip)
        )
        val evalLie = AnimationEvaluator.evaluateScene(sceneLie, 1000L).characters.first()
        assertTrue(kotlin.math.abs(evalLie.rotationDeg) > 60f)
    }

    @Test
    fun `voice character types differentiate male female child and elder pitch ranges`() {
        val types = com.example.domain.model.VoiceCharacterType.entries
        assertTrue(types.size >= 7)
        val male = com.example.domain.model.VoiceCharacterType.MALE_ADULT
        val female = com.example.domain.model.VoiceCharacterType.FEMALE_ADULT
        val childGirl = com.example.domain.model.VoiceCharacterType.CHILD_GIRL
        val elder = com.example.domain.model.VoiceCharacterType.ELDER

        assertTrue(elder.fundamentalHz < female.fundamentalHz)
        assertTrue(male.fundamentalHz < female.fundamentalHz)
        assertTrue(female.fundamentalHz < childGirl.fundamentalHz)
        assertEquals(false, male.isFemaleHint)
        assertEquals(true, female.isFemaleHint)
    }

    @Test
    fun `voice emotions map to matching facial expressions and animation motions`() {
        val happy = com.example.domain.model.VoiceEmotion.HAPPY
        val angry = com.example.domain.model.VoiceEmotion.ANGRY
        val sad = com.example.domain.model.VoiceEmotion.SAD
        val scared = com.example.domain.model.VoiceEmotion.SCARED
        val running = com.example.domain.model.VoiceEmotion.ACTION_RUN

        assertEquals(com.example.domain.model.FacialExpression.LAUGH, happy.defaultExpression)
        assertEquals(MotionPreset.EMOTION_HAPPY, happy.linkedMotion)

        assertEquals(com.example.domain.model.FacialExpression.ANGRY, angry.defaultExpression)
        assertEquals(MotionPreset.EMOTION_ANGRY, angry.linkedMotion)

        assertEquals(com.example.domain.model.FacialExpression.CRY, sad.defaultExpression)
        assertEquals(MotionPreset.EMOTION_SAD, sad.linkedMotion)

        assertEquals(com.example.domain.model.FacialExpression.SHOCKED, scared.defaultExpression)
        assertEquals(MotionPreset.EMOTION_SCARED, scared.linkedMotion)

        assertEquals(MotionPreset.RUN, running.linkedMotion)
        assertTrue(sad.speedMul < running.speedMul)
    }

    @Test
    fun `procedural voice synthesizes non empty PCM for Bengali dialogue across emotions`() {
        val textBn = "আমি খুব খুশি হয়েছি, চলো একসাথে খেলি!"
        assertTrue(com.example.engine.ProceduralVoice.containsBengaliScript(textBn))

        val (samplesHappy, durHappy) = com.example.engine.ProceduralVoice.synthesizeVocalWaveform(
            text = textBn,
            voiceCharacter = com.example.domain.model.VoiceCharacterType.CHILD_BOY,
            voiceEmotion = com.example.domain.model.VoiceEmotion.HAPPY
        )
        val (samplesSad, durSad) = com.example.engine.ProceduralVoice.synthesizeVocalWaveform(
            text = textBn,
            voiceCharacter = com.example.domain.model.VoiceCharacterType.ELDER,
            voiceEmotion = com.example.domain.model.VoiceEmotion.SAD
        )

        assertTrue(samplesHappy.isNotEmpty())
        assertTrue(samplesSad.isNotEmpty())
        assertTrue(samplesHappy.any { it != 0.toShort() })
        // Sad slower emotion + slower elder voice should take longer than child happy voice
        assertTrue(durSad > durHappy)
    }

    @Test
    fun `bengali dialogue maps to varied lip sync visemes and waveform peaks`() {
        val textBn = "মা আমি বাগানে যাবো"
        val visemes = textBn.map { LipSyncEngine.charToViseme(it) }
        assertTrue(visemes.contains(Viseme.MM))
        assertTrue(visemes.contains(Viseme.AH))
        assertTrue(visemes.contains(Viseme.OO))

        val peaks = LipSyncEngine.generateWaveformPeaksForDialogue(textBn, 2200L)
        assertTrue(peaks.size >= 16)
        assertTrue(peaks.max() > 0.5f)
    }

    @Test
    fun `voice effect DSP transforms recorded PCM for male female child and echo filters`() {
        val sampleRate = 22050
        val input = ShortArray(sampleRate) { i ->
            (kotlin.math.sin(2.0 * Math.PI * 180.0 * i / sampleRate) * 12000.0).toInt().toShort()
        }
        val male = com.example.engine.ProceduralVoice.applyVoiceEffectDsp(
            input, sampleRate, com.example.domain.model.VoiceEffectFilter.MALE_DEEP
        )
        val child = com.example.engine.ProceduralVoice.applyVoiceEffectDsp(
            input, sampleRate, com.example.domain.model.VoiceEffectFilter.CHILD_CUTE
        )
        val echo = com.example.engine.ProceduralVoice.applyVoiceEffectDsp(
            input, sampleRate, com.example.domain.model.VoiceEffectFilter.ECHO_HALL
        )

        assertTrue(male.isNotEmpty())
        assertTrue(child.isNotEmpty())
        assertTrue(echo.isNotEmpty())
        assertTrue(male.any { it != 0.toShort() })
        assertTrue(child.any { it != 0.toShort() })
        // Child voice speed > 1.0 produces shorter output than slower Male deep voice
        assertTrue(child.size < male.size)
        // Echo hall is slightly slower/longer and modifies waveform
        assertNotEquals(input.take(500), echo.take(500))
    }

    @Test
    fun `human realistic automations attach phone tea cup and moving rickshaw to driver`() {
        val charInst = SceneCharacterInstance(
            id = "driver_1",
            characterId = "char_rickshaw_karim",
            name = "করিম ভাই",
            x = 0.25f,
            y = 0.77f
        )
        val baseScene = StudioScene(id = "s_bd", name = "BD Village", durationMs = 6000L, characters = listOf(charInst))

        val phoneScene = AutomationEngine.applyPhoneCallAutomation(baseScene, "driver_1", 0L, 2500L)
        val evalPhone = AnimationEvaluator.evaluateScene(phoneScene, 1200L)
        assertEquals(1, evalPhone.props.size)
        assertEquals(com.example.domain.model.PropType.PHONE, evalPhone.props.first().prop.type)
        // Phone should sit elevated near ear/head rather than on the ground
        assertTrue(evalPhone.props.first().y < evalPhone.characters.first().y - 0.10f)

        val teaScene = AutomationEngine.applyTeaDrinkAutomation(baseScene, "driver_1", 0L, 2200L)
        assertEquals(com.example.domain.model.PropType.TEA_CUP, teaScene.props.first().type)

        val rickshawScene = AutomationEngine.applyDriveVehicleAutomation(
            scene = baseScene,
            characterInstanceId = "driver_1",
            isRickshaw = true,
            startTimeMs = 0L,
            durationMs = 3000L,
            direction = 1
        )
        val evalStart = AnimationEvaluator.evaluateScene(rickshawScene, 100L)
        val evalEnd = AnimationEvaluator.evaluateScene(rickshawScene, 2800L)
        assertTrue(evalEnd.characters.first().x > evalStart.characters.first().x)
        assertTrue(evalEnd.props.first().x > evalStart.props.first().x)
    }

    @Test
    fun `bangladeshi characters and scenes are available in library and background catalog`() {
        val library = ProjectRepository.defaultCharacterLibrary()
        assertTrue(library.any { it.id == "char_farmer_rahim" })
        assertTrue(library.any { it.id == "char_rickshaw_karim" })
        assertTrue(library.any { it.id == "char_tea_mamun" })
        val bdBgs = com.example.domain.model.SceneBackground.entries.filter { it.category == "বাংলাদেশ" }
        assertTrue(bdBgs.size >= 6)
    }

    @Test
    fun `external voice waveform extraction normalizes quiet speech and gates silence for lip sync`() {
        val sampleRate = 44100
        // 0.5s speech (~6000 amplitude) followed by 0.5s near-silence (~80 noise floor)
        val samples = ShortArray(sampleRate) { i ->
            if (i < sampleRate / 2) {
                (kotlin.math.sin(2.0 * Math.PI * 220.0 * i / sampleRate) * 6000.0).toInt().toShort()
            } else {
                80.toShort()
            }
        }
        val peaks = com.example.engine.ProceduralSoundSynthesizer.extractWaveformPeaks(samples, 64)
        assertEquals(64, peaks.size)
        assertTrue(peaks[10] > 0.55f)
        assertEquals(0f, peaks[50], 0.01f)

        val voiceClip = com.example.domain.model.AudioClip(
            id = "ext_voice_1",
            title = "Imported Voice",
            trackType = com.example.domain.model.AudioTrackType.VOICE,
            sourceType = com.example.domain.model.AudioSourceType.IMPORTED,
            characterInstanceId = "c_spk",
            startTimeMs = 0L,
            trimStartMs = 0L,
            trimEndMs = 1000L,
            originalDurationMs = 1000L,
            waveformPeaks = peaks
        )
        assertNotEquals(Viseme.REST, LipSyncEngine.evaluateViseme("c_spk", 180L, listOf(voiceClip)))
        assertEquals(Viseme.REST, LipSyncEngine.evaluateViseme("c_spk", 800L, listOf(voiceClip)))

        val standingChar = SceneCharacterInstance(id = "c_spk", characterId = "char_leo", name = "লিও")
        val scene = StudioScene(
            id = "s_talk",
            name = "External Voice Talk",
            durationMs = 2000L,
            characters = listOf(standingChar),
            audioClips = listOf(voiceClip)
        )
        val evalTalking = AnimationEvaluator.evaluateScene(scene, 200L).characters.first()
        val evalSilent = AnimationEvaluator.evaluateScene(scene, 800L).characters.first()
        assertNotEquals(Viseme.REST, evalTalking.viseme)
        assertEquals(Viseme.REST, evalSilent.viseme)
        assertTrue(kotlin.math.abs(evalTalking.pose.angleOf(RigJoint.HEAD)) > 0f)
    }

    @Test
    fun `ready story templates and easy script parser build valid multi-scene stories`() {
        val library = ProjectRepository.defaultCharacterLibrary()
        assertTrue(com.example.engine.StoryTemplateCatalog.templates.size >= 6)
        com.example.engine.StoryTemplateCatalog.templates.forEach { tmpl ->
            val proj = tmpl.toAnimationProject(library)
            assertTrue(proj.scenes.isNotEmpty())
            assertTrue(proj.scenes.all { it.characters.isNotEmpty() && it.audioClips.isNotEmpty() })
        }

        val c1 = SceneCharacterInstance(id = "id_r", characterId = "char_farmer_rahim", name = "রহিম চাচা")
        val c2 = SceneCharacterInstance(id = "id_m", characterId = "char_tea_mamun", name = "মামুন ভাই")
        val parsed = com.example.engine.EasyStoryScriptParser.parseScriptLines(
            scriptText = "রহিম চাচা: এক কাপ গরম চা দাও!\nমামুন ভাই: এই যে চাচা, এক্ষুনি দিচ্ছি!",
            characters = listOf(c1, c2),
            characterLibrary = library.associateBy { it.id }
        )
        assertEquals(2, parsed.size)
        assertEquals("id_r", parsed[0].characterInstanceId)
        assertEquals("id_m", parsed[1].characterInstanceId)
        assertTrue(parsed[1].startMs > parsed[0].endMs)
    }

    @Test
    fun `multi scene video export builds contiguous movie ranges across all scenes`() {
        val s1 = StudioScene(id = "sc1", name = "Scene 1", durationMs = 4500L)
        val s2 = StudioScene(id = "sc2", name = "Scene 2", durationMs = 6200L)
        val ranges = com.example.engine.VideoExportEngine.buildSceneTimelineRanges(listOf(s1, s2))
        assertEquals(2, ranges.size)
        assertEquals(0L, ranges[0].startMs)
        assertEquals(4500L, ranges[0].endMs)
        assertEquals(4500L, ranges[1].startMs)
        assertEquals(10700L, ranges[1].endMs)
    }

    @Test
    fun `hero banner squad characters use signature styles and new visual traits`() {
        val library = ProjectRepository.defaultCharacterLibrary().associateBy { it.id }
        val leo = library["char_leo"]!!
        val nova = library["char_nova"]!!
        val tony = library["char_tony"]!!
        val montu = library["char_montu"]!!

        assertEquals(com.example.domain.model.HairStyle.SPIKY, leo.hair.style)
        assertEquals(com.example.domain.model.GlassesStyle.SQUARE, leo.clothing.glassesStyle)
        assertEquals(com.example.domain.model.TopClothingStyle.HOODIE, leo.clothing.topStyle)

        assertEquals(com.example.domain.model.GlassesStyle.HERO_MASK, nova.clothing.glassesStyle)
        assertEquals(com.example.domain.model.BodyAccessory.CAPE, nova.clothing.accessory)

        assertEquals(com.example.domain.model.HairStyle.TUFT, tony.hair.style)
        assertEquals(com.example.domain.model.NoseStyle.LONG_COMIC, tony.face.noseStyle)

        assertEquals(com.example.domain.model.HairStyle.POMPADOUR, montu.hair.style)
        assertEquals(com.example.domain.model.BodyShape.ROUND, montu.body.bodyShape)
    }

    @Test
    fun `camera viewport clamping keeps stage strictly inside screen bounds at any pan zoom or preset`() {
        val extremeCam = com.example.domain.model.CameraNode(
            id = "cam_ext",
            name = "Extreme",
            panX = 0.85f,
            panY = -0.90f,
            zoom = 0.65f,
            rotationDeg = 20f
        )
        val scene = StudioScene(
            id = "s_bounds",
            name = "Bounds Check",
            durationMs = 4000L,
            cameras = listOf(extremeCam)
        )
        val evalCam = AnimationEvaluator.evaluateScene(scene, 1000L).camera
        assertTrue(evalCam.zoom >= 1.0f)
        val maxSafePan = (0.5f - 0.5f / evalCam.zoom) + 0.001f
        assertTrue(kotlin.math.abs(evalCam.panX) <= maxSafePan)
        assertTrue(kotlin.math.abs(evalCam.panY) <= maxSafePan)

        // All CameraAnglePreset presets must remain bounded >= 1.0 zoom
        com.example.domain.model.CameraAnglePreset.entries.forEach { preset ->
            val (px, py, z) = AnimationEvaluator.clampCameraToBounds(preset.panX, preset.panY, preset.zoom, preset.rotationDeg)
            assertTrue(z >= 1.0f)
            assertEquals(preset.zoom.coerceAtLeast(1.0f), z, 0.25f)
            assertTrue(kotlin.math.abs(px) <= 0.5f - 0.5f / z + 0.001f)
            assertTrue(kotlin.math.abs(py) <= 0.5f - 0.5f / z + 0.001f)
        }
    }

    @Test
    fun `five minute parcel mission template builds 5 contiguous minutes with zero voice clips`() {
        val library = ProjectRepository.defaultCharacterLibrary()
        val parcelTmpl = com.example.engine.StoryTemplateCatalog.templates.firstOrNull {
            it.id == "tpl_parcel_mission_5min"
        }
        assertTrue(parcelTmpl != null)
        val proj = parcelTmpl!!.toAnimationProject(library)
        assertEquals(5, proj.scenes.size)
        assertEquals(300_000L, proj.scenes.sumOf { it.durationMs })

        // Verify neither templates nor starter projects contain DIALOGUE or VOICE clips
        com.example.engine.StoryTemplateCatalog.templates.forEach { tmpl ->
            val p = tmpl.toAnimationProject(library)
            p.scenes.forEach { sc ->
                assertTrue(
                    sc.audioClips.none {
                        it.trackType == com.example.domain.model.AudioTrackType.DIALOGUE ||
                            it.trackType == com.example.domain.model.AudioTrackType.VOICE
                    }
                )
            }
        }
        ProjectRepository.defaultStarterProjects().forEach { starter ->
            starter.scenes.forEach { sc ->
                assertTrue(
                    sc.audioClips.none {
                        it.trackType == com.example.domain.model.AudioTrackType.DIALOGUE ||
                            it.trackType == com.example.domain.model.AudioTrackType.VOICE
                    }
                )
            }
        }
    }

    @Test
    fun `smart voice director builds multi-scene conversational story with continuity and zero tts`() {
        val library = ProjectRepository.defaultCharacterLibrary()
        val prompt =
            "একটা চরিত্র আসবে আস্তে আস্তে হাঁটবে পরে আরেকটা চরিত্র আসবে তার মুখোমুখি দাঁড়াবে কথা বলবে উত্তর দিবে একে অপরকে বিদায় দিবে চলে গেল তারপর প্রথম চরিত্রটা যাবে বাড়িতে আরও লোকজন"
        val built = com.example.engine.SmartVoiceDirectorEngine.buildStoryProjectFromVoice(
            spokenStory = prompt,
            availableCharacters = library
        )
        assertTrue(built.project.scenes.size >= 2)

        val scene1 = built.project.scenes[0]
        assertTrue(scene1.characters.size >= 2)

        val hero = scene1.characters[0]
        val second = scene1.characters[1]
        val heroClips = scene1.motionClips.filter { it.characterInstanceId == hero.id }
        val secondClips = scene1.motionClips.filter { it.characterInstanceId == second.id }

        // Hero walks slowly
        val slowWalk = heroClips.firstOrNull { it.preset == MotionPreset.WALK }
        assertTrue(slowWalk != null)
        assertTrue(slowWalk!!.speed < 0.8f)

        // Both participate in silent turn-taking dialogue & goodbye wave
        assertTrue(heroClips.any { it.preset == MotionPreset.TALK_SILENT } || secondClips.any { it.preset == MotionPreset.TALK_SILENT })
        assertTrue(heroClips.any { it.preset == MotionPreset.WAVE } || secondClips.any { it.preset == MotionPreset.WAVE })

        // Departing character exits before scene end
        assertTrue((second.endTimeMs ?: Long.MAX_VALUE) < scene1.durationMs)

        // Check continuity across walk -> next clip transition (no snap backward)
        val walkEnd = slowWalk.endTimeMs
        val posBeforeEnd = AnimationEvaluator.evaluateScene(scene1, walkEnd - 20L).characters.first { it.instance.id == hero.id }.x
        val posAfterEnd = AnimationEvaluator.evaluateScene(scene1, walkEnd + 40L).characters.first { it.instance.id == hero.id }.x
        assertEquals(posBeforeEnd, posAfterEnd, 0.04f)

        // Camera zoom stays strictly >= 1.0f across timeline
        for (t in 0L..scene1.durationMs step 1000L) {
            val cam = AnimationEvaluator.evaluateScene(scene1, t).camera
            assertTrue(cam.zoom >= 1.0f)
        }

        // Scene 2 moves home with crowd ("আরও লোকজন")
        val scene2 = built.project.scenes[1]
        assertTrue(
            scene2.background == com.example.domain.model.SceneBackground.BD_VILLAGE_HOME ||
                scene2.background == com.example.domain.model.SceneBackground.LIVING_ROOM
        )
        assertTrue(scene2.characters.size >= 3)

        // Zero VOICE/DIALOGUE audio clips anywhere
        built.project.scenes.forEach { sc ->
            assertTrue(
                sc.audioClips.none {
                    it.trackType == com.example.domain.model.AudioTrackType.DIALOGUE ||
                        it.trackType == com.example.domain.model.AudioTrackType.VOICE
                }
            )
        }
    }

    @Test
    fun `smart voice director parses custom character look and environment settings`() {
        val library = ProjectRepository.defaultCharacterLibrary()
        val prompt = "নীল পাঞ্জাবি, সাদা টুপি ও চশমা পরা একজন বৃদ্ধ দাদু গ্রামের চায়ের দোকানে বৃষ্টির রাতে হাঁটছে"
        val spec = com.example.engine.SmartVoiceDirectorEngine.parseCharacterSpec(prompt)
        val customChar = com.example.engine.SmartVoiceDirectorEngine.resolveOrBuildCharacter(spec, library)

        assertEquals(com.example.domain.model.TopClothingStyle.PUNJABI, customChar.clothing.topStyle)
        assertEquals(0xFF2563EBL, customChar.clothing.topColorHex)
        assertEquals(com.example.domain.model.HatStyle.TUPI, customChar.clothing.hatStyle)
        assertTrue(customChar.clothing.glassesStyle != com.example.domain.model.GlassesStyle.NONE)

        val built = com.example.engine.SmartVoiceDirectorEngine.buildStoryProjectFromVoice(prompt, library)
        val scene = built.project.scenes.first()
        assertEquals(com.example.domain.model.SceneBackground.BD_TEA_STALL, scene.background)
        assertEquals(com.example.domain.model.LightingMood.NIGHT, scene.lighting)
        assertEquals(com.example.domain.model.WeatherType.RAIN, scene.weather)
    }

    @Test
    fun `smart voice director routes universal app system voice commands`() {
        val library = ProjectRepository.defaultCharacterLibrary()
        val scene = ProjectRepository.defaultStarterProjects().first().scenes.first()
        val mode = com.example.engine.VoiceDirectorMode.AUTO_SMART

        val playCmd = com.example.engine.SmartVoiceDirectorEngine.interpretVoiceInput("প্লে করো", mode, library, scene)
        assertEquals(
            com.example.engine.VoiceControlAction.PlaybackCommand(com.example.engine.VoiceControlAction.PlaybackOp.PLAY),
            playCmd
        )

        val pauseCmd = com.example.engine.SmartVoiceDirectorEngine.interpretVoiceInput("থামাও", mode, library, scene)
        assertEquals(
            com.example.engine.VoiceControlAction.PlaybackCommand(com.example.engine.VoiceControlAction.PlaybackOp.PAUSE),
            pauseCmd
        )

        val zoomCmd = com.example.engine.SmartVoiceDirectorEngine.interpretVoiceInput("জুম ইন করো", mode, library, scene)
        assertTrue(zoomCmd is com.example.engine.VoiceControlAction.CameraCommand && zoomCmd.op == com.example.engine.VoiceControlAction.CameraOp.ZOOM_IN)

        val rainCmd = com.example.engine.SmartVoiceDirectorEngine.interpretVoiceInput("বৃষ্টি দাও", mode, library, scene)
        assertTrue(rainCmd is com.example.engine.VoiceControlAction.EnvironmentCommand && rainCmd.weather == com.example.domain.model.WeatherType.RAIN)

        val propCmd = com.example.engine.SmartVoiceDirectorEngine.interpretVoiceInput("সাইকেল দাও", mode, library, scene)
        assertTrue(propCmd is com.example.engine.VoiceControlAction.AddPropCommand && propCmd.propType == com.example.domain.model.PropType.BICYCLE)

        val exportCmd = com.example.engine.SmartVoiceDirectorEngine.interpretVoiceInput("এক্সপোর্ট যাও", mode, library, scene)
        assertTrue(exportCmd is com.example.engine.VoiceControlAction.ExportCommand)

        val undoCmd = com.example.engine.SmartVoiceDirectorEngine.interpretVoiceInput("আনডু করো", mode, library, scene)
        assertEquals(
            com.example.engine.VoiceControlAction.TimelineEditCommand(com.example.engine.VoiceControlAction.EditOp.UNDO),
            undoCmd
        )
    }

    @Test
    fun `karim bazar 30s script builds parcel handoff road salam weighing bag drop payment and exact 30s pacing`() {
        val library = ProjectRepository.defaultCharacterLibrary()
        val script =
            "করিম মিয়া বাড়ি থেকে বের হবে, বউ ছেলে মেয়ে তাকে হাতের একটা প্যাকেট দেবে, সে প্যাকেট নেবে হাঁটতে হাঁটতে যাবে বাজারগঞ্জ, রাস্তায় কয়েকজনের সাথে কথা হবে সালাম দিবে, বাজারে অনেক বেচাকেনা হচ্ছে এবার দোকানদারের কাছ থেকে সবজি কিনবে দাঁড়িপাল্লা মাপে ব্যাগের ভিতর পড়ে টাকা দিয়ে বাড়ি ফিরে আসবে, পুরো ভিডিও ৩০ সেকেন্ড"
        val built = com.example.engine.SmartVoiceDirectorEngine.buildStoryProjectFromVoice(script, library)
        val scenes = built.project.scenes

        assertTrue(scenes.size >= 3)
        assertEquals(30_000L, scenes.sumOf { it.durationMs })

        val allProps = scenes.flatMap { it.props }.map { it.type }.toSet()
        val allMotions = scenes.flatMap { it.motionClips }.map { it.preset }.toSet()

        assertTrue(com.example.domain.model.PropType.PARCEL in allProps)
        assertTrue(com.example.domain.model.PropType.WEIGHING_SCALE in allProps)
        assertTrue(com.example.domain.model.PropType.BAG in allProps)
        assertTrue(com.example.domain.model.PropType.MONEY_NOTE in allProps)
        assertTrue(com.example.domain.model.PropType.VEGETABLE_BASKET in allProps)

        assertTrue(MotionPreset.WEIGH_GOODS in allMotions)
        assertTrue(MotionPreset.PACK_INTO_BAG in allMotions)
        assertTrue(MotionPreset.PAY_MONEY in allMotions)
        assertTrue(MotionPreset.GREET_SALAM in allMotions)

        // Hero returns home at end carrying the filled bag
        val lastScene = scenes.last()
        assertEquals(com.example.domain.model.SceneBackground.BD_VILLAGE_HOME, lastScene.background)
        assertTrue(lastScene.props.any { it.type == com.example.domain.model.PropType.BAG })

        // Zero VOICE/DIALOGUE audio clips
        scenes.forEach { sc ->
            assertTrue(
                sc.audioClips.none {
                    it.trackType == com.example.domain.model.AudioTrackType.DIALOGUE ||
                        it.trackType == com.example.domain.model.AudioTrackType.VOICE
                }
            )
        }
    }

    @Test
    fun `school saree teacher classroom benches and tea stall pouring voice script builds both settings`() {
        val library = ProjectRepository.defaultCharacterLibrary()
        val script =
            "একটা শাড়ি পরা শিক্ষিকা স্কুলে অনেক ছাত্র-ছাত্রীদের সামনে শিক্ষা দিচ্ছে, ছাত্র-ছাত্রী বেঞ্চিতে বসে আছে, ছাত্র হাত তুলে উত্তর দেবে, তারপর চায়ের দোকানে মানুষজন আড্ডা দিচ্ছে মানুষ চা বানাচ্ছে চা খাচ্ছে চা নিচ্ছে"
        val built = com.example.engine.SmartVoiceDirectorEngine.buildStoryProjectFromVoice(script, library)
        val scenes = built.project.scenes

        assertTrue(scenes.size >= 2)
        val schoolScene = scenes.first()
        assertEquals(com.example.domain.model.SceneBackground.CLASSROOM, schoolScene.background)
        assertTrue(schoolScene.props.any { it.type == com.example.domain.model.PropType.BLACKBOARD })
        assertTrue(schoolScene.props.any { it.type == com.example.domain.model.PropType.SCHOOL_BENCH })
        assertTrue(schoolScene.motionClips.any { it.preset == MotionPreset.TEACH_BOARD })
        assertTrue(schoolScene.motionClips.any { it.preset == MotionPreset.SIT })
        assertTrue(schoolScene.motionClips.any { it.preset == MotionPreset.RAISE_HAND })

        // Verify teacher character wears SAREE
        val teacherModel = built.createdCharacters.firstOrNull { it.name.contains("শিক্ষিকা") }
            ?: library.firstOrNull { it.id == schoolScene.characters.first().characterId }
        assertEquals(com.example.domain.model.TopClothingStyle.SAREE, teacherModel?.clothing?.topStyle)

        val teaScene = scenes.last()
        assertEquals(com.example.domain.model.SceneBackground.BD_TEA_STALL, teaScene.background)
        assertTrue(teaScene.props.any { it.type == com.example.domain.model.PropType.TEA_KETTLE })
        assertTrue(teaScene.props.any { it.type == com.example.domain.model.PropType.TEA_CUP })
        assertTrue(teaScene.motionClips.any { it.preset == MotionPreset.POUR_TEA })
        assertTrue(teaScene.motionClips.any { it.preset == MotionPreset.DRINK })
    }

    @Test
    fun `bele fish catching river net and manual daily life automations build props and keyframes`() {
        val library = ProjectRepository.defaultCharacterLibrary()
        val script =
            "নদীতে জাল ফেলে বেলে মাছ ধরছে, সেই মাছ ঝুড়িতে তুলে বাড়ি নিয়ে যাচ্ছে, তারপর বাজারে দাঁড়িপাল্লায় মেপে বিক্রয় করছে টাকা দিচ্ছে"
        val built = com.example.engine.SmartVoiceDirectorEngine.buildStoryProjectFromVoice(script, library)
        val allProps = built.project.scenes.flatMap { it.props }.map { it.type }.toSet()
        val allMotions = built.project.scenes.flatMap { it.motionClips }.map { it.preset }.toSet()

        assertTrue(com.example.domain.model.PropType.FISHING_NET in allProps)
        assertTrue(com.example.domain.model.PropType.FISH in allProps)
        assertTrue(com.example.domain.model.PropType.FISH_BASKET in allProps)
        assertTrue(MotionPreset.CAST_FISHING_NET in allMotions)
        assertTrue(MotionPreset.WEIGH_GOODS in allMotions)

        // Manual AutomationEngine daily-life presets check
        val seller = SceneCharacterInstance(id = "seller_1", characterId = "char_tea_mamun", name = "দোকানদার", x = 0.65f, y = 0.77f)
        val buyer = SceneCharacterInstance(id = "buyer_1", characterId = "char_rickshaw_karim", name = "করিম", x = 0.32f, y = 0.77f)
        val baseScene = StudioScene(id = "s_manual", name = "Market", durationMs = 6000L, characters = listOf(seller, buyer))

        val marketScene = AutomationEngine.applyWeighingAndBuyingAutomation(baseScene, "seller_1", "buyer_1", 0L, isFish = true)
        assertTrue(marketScene.props.any { it.type == com.example.domain.model.PropType.WEIGHING_SCALE })
        assertTrue(marketScene.props.any { it.type == com.example.domain.model.PropType.FISH })
        assertTrue(marketScene.props.any { it.type == com.example.domain.model.PropType.BAG })
        assertTrue(marketScene.props.any { it.type == com.example.domain.model.PropType.MONEY_NOTE })
        assertTrue(marketScene.keyframes.any { it.targetType == com.example.domain.model.KeyframeTargetType.PROP_SCALE })

        val handoffScene = AutomationEngine.applyPacketHandoffAutomation(baseScene, "seller_1", "buyer_1", 0L)
        assertTrue(handoffScene.props.any { it.type == com.example.domain.model.PropType.PARCEL && it.attachedCharacterId == "buyer_1" })

        val classScene = AutomationEngine.applyClassroomTeachAutomation(baseScene, "seller_1", listOf("buyer_1"), 0L)
        assertTrue(classScene.props.any { it.type == com.example.domain.model.PropType.BLACKBOARD })
        assertTrue(classScene.props.any { it.type == com.example.domain.model.PropType.SCHOOL_BENCH })
    }

    @Test
    fun `ten minute scene by scene movie screenplay builds consistent cast across scenes and scales to 600s`() {
        val library = ProjectRepository.defaultCharacterLibrary()
        val screenplay = """
            চরিত্র:
            আরিফ - নীল জ্যাকেট, হেলমেট, সাহসী
            মায়া - লাল শাড়ি, হাসিখুশি
            দৃশ্য ১: মহাকাশ ও চাঁদের মাটিতে রকেট লঞ্চপ্যাড
            আরিফ: সাবধানে হাঁটবে এবং হাত ইশারা করবে।
            মায়া: খুশিতে হাততালি দেবে ও কথা বলবে।
            দৃশ্য ২: রাতে মরুভূমিতে পিরামিড ও তাঁবুতে আগুন জ্বলছে
            আরিফ: আগুনের পাশে দাঁড়িয়ে গল্প করবে।
            মায়া: অবাক হয়ে তাকাবে।
            দৃশ্য ৩: আদালত কক্ষ
            আরিফ: কথা বলবে।
            মায়া: উত্তর দিবে।
            দৃশ্য ৪: মসজিদ ও ঈদগাহ প্রাঙ্গণ
            আরিফ: সালাম দিবে ও হাত নাড়বে।
            মায়া: মুচকি হাসবে।
            দৃশ্য ৫: চায়ের দোকানে বন্ধুদের আড্ডা
            আরিফ: চা খাবে এবং গল্প করবে। পুরো ভিডিও ১০ মিনিট
        """.trimIndent()

        val built = com.example.engine.SmartVoiceDirectorEngine.buildStoryProjectFromVoice(screenplay, library)
        val scenes = built.project.scenes

        assertEquals(5, scenes.size)
        assertEquals(600_000L, scenes.sumOf { it.durationMs })

        // Verify আরিফ & মায়া keep identical characterId across every scene
        val arifIds = scenes.flatMap { sc ->
            sc.characters.filter { it.name == "আরিফ" }.map { it.characterId }
        }.toSet()
        val mayaIds = scenes.flatMap { sc ->
            sc.characters.filter { it.name == "মায়া" }.map { it.characterId }
        }.toSet()
        assertEquals(1, arifIds.size)
        assertEquals(1, mayaIds.size)

        // Verify character look attributes persisted
        val mayaModel = built.createdCharacters.first { it.name == "মায়া" }
        assertEquals(com.example.domain.model.TopClothingStyle.SAREE, mayaModel.clothing.topStyle)
        val arifModel = built.createdCharacters.first { it.name == "আরিফ" }
        assertEquals(com.example.domain.model.TopClothingStyle.JACKET, arifModel.clothing.topStyle)

        // Verify camera stays bounded & zero TTS/VOICE tracks
        scenes.forEach { sc ->
            val evalCam = AnimationEvaluator.evaluateScene(sc, sc.durationMs / 2L).camera
            assertTrue(evalCam.zoom >= 1.0f)
            assertTrue(
                sc.audioClips.none {
                    it.trackType == com.example.domain.model.AudioTrackType.DIALOGUE ||
                        it.trackType == com.example.domain.model.AudioTrackType.VOICE
                }
            )
        }
    }

    @Test
    fun `offline procedural scene synthesizer creates custom unseen worlds for space desert court mosque and underwater`() {
        val library = ProjectRepository.defaultCharacterLibrary()

        val space = com.example.engine.ProceduralSceneSynthesizer.synthesizeFromDescription("মহাকাশ ও চাঁদের মাটিতে রকেট লঞ্চপ্যাড")
        assertEquals(com.example.domain.model.CelestialType.SPACE_PLANETS, space.celestial)
        assertEquals(com.example.domain.model.TerrainType.MOON_CRATERS, space.terrain)
        assertTrue(com.example.domain.model.BackdropElement.ROCKET_LAUNCHPAD in space.backdropElements)
        assertTrue(com.example.domain.model.AmbientDetail.TWINKLING_STARS in space.ambientDetails)

        val desert = com.example.engine.ProceduralSceneSynthesizer.synthesizeFromDescription("রাতে মরুভূমিতে পিরামিড ও তাঁবুতে আগুন জ্বলছে")
        assertEquals(com.example.domain.model.TerrainType.DESERT_DUNES, desert.terrain)
        assertTrue(com.example.domain.model.BackdropElement.PYRAMIDS in desert.backdropElements)
        assertTrue(com.example.domain.model.AmbientDetail.FLICKERING_FIRE in desert.ambientDetails)

        val court = com.example.engine.ProceduralSceneSynthesizer.synthesizeFromDescription("আদালত কক্ষ ও বিচারকের কাঠগড়া")
        assertEquals(com.example.domain.model.TerrainType.WOODEN_FLOOR, court.terrain)
        assertTrue(com.example.domain.model.BackdropElement.COURTROOM_BENCH in court.backdropElements)

        val mosque = com.example.engine.ProceduralSceneSynthesizer.synthesizeFromDescription("মসজিদ ও ঈদগাহ প্রাঙ্গণ")
        assertTrue(com.example.domain.model.BackdropElement.MOSQUE_DOMES in mosque.backdropElements)

        val underwater = com.example.engine.ProceduralSceneSynthesizer.synthesizeFromDescription("পানির নিচে গভীর সমুদ্র ও প্রবাল মাছ")
        assertEquals(com.example.domain.model.TerrainType.UNDERWATER_SEABED, underwater.terrain)
        assertTrue(com.example.domain.model.BackdropElement.CORAL_REEFS in underwater.backdropElements)
        assertTrue(com.example.domain.model.AmbientDetail.RISING_BUBBLES in underwater.ambientDetails)

        // Check voice environment command also synthesizes unseen worlds
        val envCmd = com.example.engine.SmartVoiceDirectorEngine.interpretVoiceInput(
            spokenText = "দৃশ্য আদালত কক্ষ করো",
            mode = com.example.engine.VoiceDirectorMode.AUTO_SMART,
            availableCharacters = library,
            activeScene = null
        )
        assertTrue(envCmd is com.example.engine.VoiceControlAction.EnvironmentCommand)
        val castCmd = envCmd as com.example.engine.VoiceControlAction.EnvironmentCommand
        assertEquals(com.example.domain.model.SceneBackground.DYNAMIC_PROCEDURAL, castCmd.background)
        assertTrue(castCmd.proceduralSpec != null)
        assertTrue(com.example.domain.model.BackdropElement.COURTROOM_BENCH in castCmd.proceduralSpec!!.backdropElements)
    }

    @Test
    fun `real video script planner splits multi-scene script translates visual keywords and scales up to 600s`() {
        val script = """
            দৃশ্য ১: মহাকাশ ও চাঁদের মাটিতে রকেট লঞ্চপ্যাড
            দৃশ্য ২: নদীতে জাল ফেলে বেলে মাছ ধরছে জেলে
            দৃশ্য ৩: চায়ের দোকানে গরম চা ঢালা ও আড্ডা
            দৃশ্য ৪: স্কুলে শিক্ষিকা ক্লাসে ছাত্রদের পড়াচ্ছেন
            দৃশ্য ৫: মরুভূমিতে সূর্যাস্ত ও পিরামিড। পুরো ভিডিও ১০ মিনিট
        """.trimIndent()

        val scenes = com.example.engine.RealVideoScriptPlanner.planScenesFromScript(script)
        assertEquals(5, scenes.size)
        assertEquals(600_000L, scenes.sumOf { it.targetDurationMs })

        assertTrue(scenes[0].searchQueryEn.contains("space", ignoreCase = true) || scenes[0].searchQueryEn.contains("rocket", ignoreCase = true))
        assertTrue(scenes[1].searchQueryEn.contains("river", ignoreCase = true) || scenes[1].searchQueryEn.contains("fish", ignoreCase = true))
        assertTrue(scenes[2].searchQueryEn.contains("tea", ignoreCase = true))
        assertTrue(scenes[3].searchQueryEn.contains("classroom", ignoreCase = true) || scenes[3].searchQueryEn.contains("teacher", ignoreCase = true))
        assertTrue(scenes[4].searchQueryEn.contains("desert", ignoreCase = true) || scenes[4].searchQueryEn.contains("sunset", ignoreCase = true))

        scenes.forEach { sc ->
            assertTrue(sc.searchQueryEn.isNotBlank())
            assertTrue(sc.fallbackQueriesEn.isNotEmpty())
            assertTrue(sc.targetDurationMs >= 3_000L)
        }

        // Also check explicit override duration (e.g. 60s)
        val scenes60 = com.example.engine.RealVideoScriptPlanner.planScenesFromScript(
            rawScript = "গ্রামে সকালের রোদ, তারপর বাজারে কেনাকাটা",
            requestedTotalDurationMs = 60_000L
        )
        assertEquals(2, scenes60.size)
        assertEquals(60_000L, scenes60.sumOf { it.targetDurationMs })
    }

    @Test
    fun `real video assembler writes valid PCM16 RIFF WAV header and audio data`() {
        val tempWav = java.io.File.createTempFile("bgm_test_", ".wav")
        try {
            val samples = ShortArray(1000) { i -> ((i * 37) % 10000).toShort() }
            com.example.engine.RealVideoAssemblerEngine.writePcm16WavFile(
                outFile = tempWav,
                samples = samples,
                sampleRate = 22050
            )
            val bytes = tempWav.readBytes()
            assertEquals(44 + samples.size * 2, bytes.size)
            assertEquals("RIFF", String(bytes.copyOfRange(0, 4), Charsets.US_ASCII))
            assertEquals("WAVE", String(bytes.copyOfRange(8, 12), Charsets.US_ASCII))
            assertEquals("fmt ", String(bytes.copyOfRange(12, 16), Charsets.US_ASCII))
            assertEquals("data", String(bytes.copyOfRange(36, 40), Charsets.US_ASCII))
        } finally {
            tempWav.delete()
        }
    }

    @Test
    fun `real video quality dimensions stay even across aspect ratios and all music moods resolve in catalog`() {
        com.example.domain.model.RealVideoQuality.entries.forEach { quality ->
            com.example.domain.model.ExportAspectRatio.entries.forEach { aspect ->
                val (w, h) = quality.dimensionsFor(aspect)
                assertTrue(w >= 480 && h >= 480)
                assertEquals(0, w % 2)
                assertEquals(0, h % 2)
            }
        }

        com.example.domain.model.RealVideoMusicMood.entries.forEach { mood ->
            val assetId = mood.assetId
            if (assetId != null) {
                val asset = com.example.engine.SoundLibraryCatalog.findById(assetId)
                assertTrue("Missing built-in BGM asset for $mood: $assetId", asset != null)
                val samples = com.example.engine.ProceduralSoundSynthesizer.synthesizeSamples(asset!!)
                assertTrue(samples.isNotEmpty())
                assertTrue(samples.any { it != 0.toShort() })
            }
        }
    }

    @Test
    fun `ten scene canal screenplay parses all 10 scenes deduplicates 4 characters and generates free per-character voices`() {
        val library = ProjectRepository.defaultCharacterLibrary()
        val screenplay = """
            দৃশ্য ১ (০:০০ – ০:১৫): ভোরের আলো ও শুকনো খাল
            পরিবেশ ও আলো: গ্রামের পাশের একটি বিশাল কিন্তু শুকনো খাল। মাটি ফাটা। ভোরের হালকা গোলাপি ও সোনালী আলো ছড়িয়ে আছে। দূরে একটা সবুজ ধানক্ষেত।
            ক্যামেরা ও সাউন্ড: আকাশ থেকে ক্যামেরা ধীরে ধীরে নিচে নেমে আসবে। পেছনে হালকা পাখির কিচিরমিচির।
            কে কোথায় ও হাত-ভঙ্গি: রাতুল ও মিনা খালের শুকনো পাড়ে দাঁড়িয়ে আছে। রাতুলের চোখে চশমা, পরনে নীল টি-শার্ট।
            রাতুল: (কপালে হাত দিয়ে আকাশের দিকে তাকিয়ে) “দেখ মিনা, খালে এক ফোঁটাও পানি নেই!”

            দৃশ্য ২ (০:১৫ – ০:৩০): পানির অভাবে ফসলের ক্ষতি
            পরিবেশ ও আলো: কড়া রোদ উঠতে শুরু করেছে। খালের পাড়ের সবুজ ধানের চারাগুলো কিছুটা নুয়ে পড়েছে।
            ক্যামেরা ও সাউন্ড: ক্যামেরা মিনার মুখের ওপর ক্লোজ-আপ হবে। পাখির ডাক থেমে বাতাসের হালকা শব্দ।
            কে কোথায় ও হাত-ভঙ্গি: মিনা (লাল জামা) হাঁটু গেড়ে বসে শুকনো চারাগুলোতে হাত বোলাচ্ছে।
            মিনা: (দুঃখিত মুখে, কাঁপানো গলায়) “টুকু আমাদের বোরো ধান যে এভাবে মরে যাবে রাতুল! কী হবে এখন?”

            দৃশ্য ৩ (০:৩০ – ০:৪৫): টুকুর বুদ্ধি ও খোঁজাখুঁজি
            পরিবেশ ও আলো: খালের একটু উঁচু ঢাল, যেখানে ছোট ছোট কিছু ঝোপঝাড় আর পাথরের স্তূপ দেখা যাচ্ছে।
            ক্যামেরা ও সাউন্ড: দ্রুত প্যানিং শট। জুতোর খসখস শব্দ।
            কে কোথায় ও হাত-ভঙ্গি: ছোট টুকু (হলুদ হাফ-প্যান্ট ও লাল ক্যাপ) দৌড়ে এসে খালের বাঁকের দিকে আঙুল তুলে দেখাচ্ছে।
            টুকু: (উত্তেজিত হয়ে হাত নেড়ে) “ওই দেখ! পাহাড়ের ঢালে অনেক বড় পাথর আর গাছের ডাল পড়ে আছে। মনে হয় ওখানেই পানি আটকে গেছে!”

            দৃশ্য ৪ (০:৪৫ – ১:০০): বাধার সন্ধান ও ভয়
            পরিবেশ ও আলো: পাহাড়ের পাদদেশ। খালের মুখে বিশাল আকৃতির ধূসর পাথর আর বড় গাছের গুঁড়ি জমে খাল বন্ধ হয়ে আছে।
            ক্যামেরা ও সাউন্ড: ক্যামেরা নিচ থেকে উপরের দিকে পাথরগুলোর বিশালতা দেখাবে।
            কে কোথায় ও হাত-ভঙ্গি: রাতুল, মিনা ও টুকু পাথরগুলোর সামনে দাঁড়িয়ে অবাক হয়ে তাকিয়ে আছে।
            রাতুল ও টুকু: (চমকে গিয়ে) “উফ! এত বড় পাথর আমরা সরাবো কী করে?”

            দৃশ্য ৫ (১:০০ – ১:১৫): দাদাভাইয়ের পরামর্শ ও উৎসাহ
            পরিবেশ ও আলো: বিকেলের সোনালী আলো। গ্রামের বটতলার নিচে ছায়া পড়েছে।
            ক্যামেরা ও সাউন্ড: ওয়াইড শট থেকে মিডিয়াম শট। পেছনে হালকা বাঁশির সুর।
            কে কোথায় ও হাত-ভঙ্গি: সাদা পাঞ্জাবি পরা প্রবীণ দাদাভাই বাঁশের লাঠি হাতে বসে আছেন। বাচ্চারা তার পাশে গোল হয়ে বসেছে।
            দাদাভাই: (হাসিমুখে রাতুলের মাথায় হাত রেখে) “একা পারবি না, কিন্তু সবাই মিলে চেষ্টা করলে পাহাড়ও সরানো যায় রে বোকা!”

            দৃশ্য ৬ (১:১৫ – ১:৩০): গ্রামের সবার সম্মিলিত প্রচেষ্টা
            পরিবেশ ও আলো: সূর্য মাথার ওপর। খালের পাড়ে গ্রামের আরও ৩-৪ জন ছেলেমেয়ে জড়ো হয়েছে, সবার হাতে ছোট কোদাল বা বাঁশের লাঠি।
            ক্যামেরা ও সাউন্ড: দ্রুত কাটিং (Quick cuts) — সবার কাজের দৃশ্য। ঝাপটা আর কোদালের শব্দ।
            কে কোথায় ও হাত-ভঙ্গি: রাতুল বাঁশের লাঠি দিয়ে বড় পাথরের নিচে ঠেকা দিচ্ছে, মিনা আর টুকু ছোট ডালপালা টেনে সরাচ্ছে।
            সবাই একসাথে: (জোর গলায়) “হেইও... হেইও... আরেকটু!”

            দৃশ্য ৭ (১:৩০ – ১:৪৫): বড় পাথরের নড়াচড়া ও প্রথম পানির ধারা
            পরিবেশ ও আলো: কাদার ওপর সূর্যের আলো ঝিকমিক করছে।
            ক্যামেরা ও সাউন্ড: ক্লোজ-আপ শট — পাথরটা একটু নড়ে উঠলো। তারপরই হঠাৎ কুলকুল করে পানির কলতান।
            সংলাপ ও কাজ: বড় পাথরটা গড়িয়ে পাশে পড়ে গেল এবং তার নিচ থেকে পরিষ্কার পানির স্রোত ধীরে ধীরে বের হতে শুরু করলো।
            মিনা: (আনন্দে লাফ দিয়ে) “পানি! পানি আসছে!”

            দৃশ্য ৮ (১:৪৫ – ২:০০): খালের প্রাণ ফিরে পাওয়া
            পরিবেশ ও আলো: পুরো খাল এখন পরিষ্কার নীলচে পানিতে ভরে যাচ্ছে। সূর্যের আলো পানিতে প্রতিফলিত হচ্ছে।
            ক্যামেরা ও সাউন্ড: ট্র্যাকিং শট — ক্যামেরা পানির স্রোতের সাথে সাথে সামনে এগোবে। খালের পানিতে ঝপাৎ ঝপাৎ শব্দ।
            সংলাপ ও কাজ: ছোট ছোট মাছ সাঁতার কাটছে, সাদা বক উড়ে এসে খালের পাড়ে বসছে।
            টুকু: (খালের পানিতে হাত ডুবিয়ে) “বাহ! পানি কত ঠাণ্ডা!”

            দৃশ্য ৯ (২:০০ – ২:১৫): সবুজ ধানের জমিতে প্রাণের ছোঁয়া
            পরিবেশ ও আলো: বিকেলের মিষ্টি আলো। শুকনো ধানের চারাগুলো আবার সতেজ ও গাঢ় সবুজ হয়ে মাথা তুলে দাঁড়িয়েছে।
            ক্যামেরা ও সাউন্ড: লং শট — দূর থেকে সবুজ মাঠ আর তার পাশে বয়ে চলা খাল। আনন্দময় আবহ সংগীত।
            কে কোথায় ও হাত-ভঙ্গি: দাদাভাই মুখে প্রশান্তির হাসি নিয়ে মাঠে দাঁড়িয়ে আছেন, তার পাশে রাতুল, মিনা ও টুকু হাত ধরাধরি করে দাঁড়িয়ে আছে।
            রাতুল: (মিনার দিকে তাকিয়ে হেসে) “আমাদের গ্রামটা আবার বেঁচে উঠলো!”

            দৃশ্য ১০ (২:১৫ – ২:৩০): সমাপ্তি ও বার্তা
            পরিবেশ ও আলো: সূর্যাস্তের রক্তিম আকাশ। আকাশে লাল-কমলা আভা, পাখিরা বাসায় ফিরছে।
            ক্যামেরা ও সাউন্ড: ক্যামেরা ধীরে ধীরে ওপরে উঠে পুরো গ্রামটা দেখাবে।
            সংলাপ ও কাজ: বাচ্চারা খালের পাড় ধরে হাসতে হাসতে বাড়ির দিকে হাঁটছে।
            ভয়েস-ওভার (দাদাভাই): “একতা আর ভালোবাসায় জয় হয় প্রতিটি বাধার। এভাবেই সুন্দর থাক আমাদের পৃথিবী।”
        """.trimIndent()

        val built = com.example.engine.SmartVoiceDirectorEngine.buildStoryProjectFromVoice(screenplay, library)
        val scenes = built.project.scenes

        // 1. All 10 scenes created with exact 15s durations (150s total)
        assertEquals(10, scenes.size)
        assertEquals(150_000L, scenes.sumOf { it.durationMs })
        scenes.forEach { assertEquals(15_000L, it.durationMs) }

        // 2. Clean character deduplication — NEVER spawn stage headers or compound speaker names
        val allCharacterNames = scenes.flatMap { sc -> sc.characters.map { it.name } }.toSet()
        val forbiddenFakeNames = listOf(
            "পরিবেশ ও আলো",
            "ক্যামেরা ও সাউন্ড",
            "কে কোথায় ও হাত-ভঙ্গি",
            "সংলাপ ও কাজ",
            "রাতুল ও টুকু",
            "রাতুল, মিনা ও টুকু",
            "সবাই একসাথে",
            "ভয়েস-ওভার"
        )
        forbiddenFakeNames.forEach { bad ->
            assertTrue("Forbidden ghost character spawned: $bad in $allCharacterNames", allCharacterNames.none { it.contains(bad) })
        }

        // Principal cast stays clean (রাতুল, মিনা, টুকু, দাদাভাই)
        assertTrue(allCharacterNames.contains("রাতুল"))
        assertTrue(allCharacterNames.contains("মিনা"))
        assertTrue(allCharacterNames.contains("টুকু"))
        assertTrue(allCharacterNames.contains("দাদাভাই"))
        assertTrue("Expected <= 4 principal characters, got $allCharacterNames", allCharacterNames.size <= 4)

        // Each scene should never have duplicate character names or duplicate characterIds
        scenes.forEach { sc ->
            assertEquals(sc.characters.size, sc.characters.map { it.name }.distinct().size)
            assertEquals(sc.characters.size, sc.characters.map { it.characterId }.distinct().size)
        }

        // 3. Free per-character voiceovers (DIALOGUE clips) created for quoted lines with proper VoiceCharacterType
        val allDialogueClips = scenes.flatMap { sc ->
            sc.audioClips.filter { it.trackType == com.example.domain.model.AudioTrackType.DIALOGUE }
        }
        assertTrue("Expected dialogue clips across 10 scenes, got ${allDialogueClips.size}", allDialogueClips.size >= 8)
        assertTrue(allDialogueClips.any { it.dialogueText.contains("দেখ মিনা") && it.voiceCharacter == com.example.domain.model.VoiceCharacterType.MALE_ADULT })
        assertTrue(allDialogueClips.any { it.dialogueText.contains("বোরো ধান") && it.voiceCharacter == com.example.domain.model.VoiceCharacterType.FEMALE_ADULT })
        assertTrue(allDialogueClips.any { it.dialogueText.contains("পাহাড়ের ঢালে") && it.voiceCharacter == com.example.domain.model.VoiceCharacterType.CHILD_BOY })
        assertTrue(allDialogueClips.any { it.dialogueText.contains("পাহাড়ও সরানো যায়") && it.voiceCharacter == com.example.domain.model.VoiceCharacterType.ELDER })
        allDialogueClips.forEach { clip ->
            assertTrue("Dialogue clip missing waveform peaks for lip sync", clip.waveformPeaks.isNotEmpty())
        }

        // 4. Stage SFX parsed cleanly (e.g. birds / river / flute)
        val allSfxIds = scenes.flatMap { sc -> sc.audioClips.mapNotNull { it.assetId } }.toSet()
        assertTrue("Expected ambient SFX from stage notes, got $allSfxIds", allSfxIds.contains("env_birds") || allSfxIds.contains("env_river"))

        // 5. RealVideoScriptPlanner also parses exact 10 scenes, 150s total, and canal/water/rural visual queries
        val realScenes = com.example.engine.RealVideoScriptPlanner.planScenesFromScript(screenplay)
        assertEquals(10, realScenes.size)
        assertEquals(150_000L, realScenes.sumOf { it.targetDurationMs })
        realScenes.forEach { assertEquals(15_000L, it.targetDurationMs) }
        assertTrue(realScenes[0].searchQueryEn.contains("canal", ignoreCase = true) || realScenes[0].searchQueryEn.contains("river", ignoreCase = true) || realScenes[0].searchQueryEn.contains("earth", ignoreCase = true))
        assertTrue(realScenes[7].searchQueryEn.contains("water", ignoreCase = true) || realScenes[7].searchQueryEn.contains("river", ignoreCase = true))
        assertTrue(realScenes[8].searchQueryEn.contains("rice", ignoreCase = true) || realScenes[8].searchQueryEn.contains("green", ignoreCase = true))
    }
}
