package com.example.engine

import com.example.domain.model.AudioClip
import com.example.domain.model.AudioSourceType
import com.example.domain.model.AudioTrackType
import com.example.domain.model.CameraAnglePreset
import com.example.domain.model.CameraCutClip
import com.example.domain.model.CameraMotionType
import com.example.domain.model.CameraNode
import com.example.domain.model.EyeDirection
import com.example.domain.model.FaceClip
import com.example.domain.model.FacialExpression
import com.example.domain.model.InteractionPreset
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeTargetType
import com.example.domain.model.MotionClip
import com.example.domain.model.MotionPreset
import com.example.domain.model.PropType
import com.example.domain.model.RigJoint
import com.example.domain.model.SceneBackground
import com.example.domain.model.SceneProp
import com.example.domain.model.StudioScene
import java.util.UUID

object AutomationEngine {

    /**
     * Walk Automation: Adds walking motion clip + optional matching surface footsteps SFX clip.
     */
    fun applyWalkAutomation(
        scene: StudioScene,
        characterInstanceId: String,
        startTimeMs: Long,
        durationMs: Long,
        speed: Float,
        direction: Int,
        addFootsteps: Boolean,
        preset: MotionPreset = MotionPreset.WALK
    ): StudioScene {
        val clip = MotionClip(
            id = UUID.randomUUID().toString(),
            characterInstanceId = characterInstanceId,
            preset = preset,
            startTimeMs = startTimeMs,
            endTimeMs = startTimeMs + durationMs,
            speed = speed,
            direction = direction,
            autoFootsteps = addFootsteps
        )
        val newAudio = if (addFootsteps) {
            val assetId = when (scene.background) {
                SceneBackground.PARK, SceneBackground.FOREST, SceneBackground.VILLAGE -> "footstep_grass"
                SceneBackground.BEACH -> "footstep_sand"
                SceneBackground.BEDROOM, SceneBackground.LIVING_ROOM, SceneBackground.CLASSROOM -> "footstep_wood"
                SceneBackground.RAINY_SCENE -> "footstep_rain"
                else -> "footstep_concrete"
            }
            val asset = SoundLibraryCatalog.findById(assetId)
            scene.audioClips + AudioClip(
                id = UUID.randomUUID().toString(),
                title = "${asset?.title ?: "পায়ের শব্দ"} (অটো)",
                trackType = AudioTrackType.SFX,
                sourceType = AudioSourceType.BUILTIN,
                assetId = assetId,
                startTimeMs = startTimeMs,
                trimStartMs = 0L,
                trimEndMs = durationMs.coerceAtMost(4000L),
                originalDurationMs = asset?.durationMs ?: 2000L,
                volume = 0.65f,
                loop = true,
                playbackSpeed = speed
            )
        } else scene.audioClips

        return scene.copy(
            motionClips = scene.motionClips + clip,
            audioClips = newAudio
        )
    }

    /**
     * Talk Automation: Adds dialogue/lip-sync clip + subtle facial expression + eye contact + blink.
     */
    fun applyTalkAutomation(
        scene: StudioScene,
        characterInstanceId: String,
        dialogueText: String,
        startTimeMs: Long,
        durationMs: Long,
        expression: FacialExpression = FacialExpression.SMILE
    ): StudioScene {
        val peaks = LipSyncEngine.generateWaveformPeaksForDialogue(dialogueText, durationMs)
        val dialogueClip = AudioClip(
            id = UUID.randomUUID().toString(),
            title = "সংলাপ: ${dialogueText.take(18)}",
            trackType = AudioTrackType.DIALOGUE,
            sourceType = AudioSourceType.TTS_OFFLINE,
            characterInstanceId = characterInstanceId,
            startTimeMs = startTimeMs,
            trimStartMs = 0L,
            trimEndMs = durationMs,
            originalDurationMs = durationMs,
            volume = 0.9f,
            waveformPeaks = peaks,
            dialogueText = dialogueText
        )
        val faceClip = FaceClip(
            id = UUID.randomUUID().toString(),
            characterInstanceId = characterInstanceId,
            expression = expression,
            eyeDirection = EyeDirection.CENTER,
            autoBlink = true,
            startTimeMs = startTimeMs,
            endTimeMs = startTimeMs + durationMs
        )
        return scene.copy(
            audioClips = scene.audioClips + dialogueClip,
            faceClips = scene.faceClips + faceClip
        )
    }

    /**
     * Eating Automation: Attaches Food/Rice Plate prop to character's hand, triggers Eat animation + chewing SFX.
     */
    fun applyEatAutomation(
        scene: StudioScene,
        characterInstanceId: String,
        startTimeMs: Long
    ): StudioScene {
        val foodProp = SceneProp(
            id = UUID.randomUUID().toString(),
            type = PropType.RICE_PLATE,
            label = "খাবার / ভাত",
            attachedCharacterId = characterInstanceId,
            attachJoint = RigJoint.HAND_R,
            startTimeMs = startTimeMs,
            endTimeMs = startTimeMs + 2400L
        )
        val eatMotion = MotionClip(
            id = UUID.randomUUID().toString(),
            characterInstanceId = characterInstanceId,
            preset = MotionPreset.EAT,
            startTimeMs = startTimeMs,
            endTimeMs = startTimeMs + 2400L
        )
        val eatAudio = AudioClip(
            id = UUID.randomUUID().toString(),
            title = "খাওয়ার শব্দ (অটো)",
            trackType = AudioTrackType.SFX,
            sourceType = AudioSourceType.BUILTIN,
            assetId = "everyday_eat",
            startTimeMs = startTimeMs + 350L,
            trimStartMs = 0L,
            trimEndMs = 1800L,
            originalDurationMs = 1800L,
            volume = 0.7f
        )
        return scene.copy(
            props = scene.props + foodProp,
            motionClips = scene.motionClips + eatMotion,
            audioClips = scene.audioClips + eatAudio
        )
    }

    /**
     * Mobile Phone Call Automation: Holds phone to ear + realistic talking nod & gesture.
     */
    fun applyPhoneCallAutomation(
        scene: StudioScene,
        characterInstanceId: String,
        startTimeMs: Long,
        durationMs: Long = 2600L
    ): StudioScene {
        val phoneProp = SceneProp(
            id = UUID.randomUUID().toString(),
            type = PropType.PHONE,
            label = "মোবাইল ফোন",
            scale = 0.85f,
            attachedCharacterId = characterInstanceId,
            attachJoint = RigJoint.HAND_R,
            startTimeMs = startTimeMs,
            endTimeMs = startTimeMs + durationMs
        )
        val phoneMotion = MotionClip(
            id = UUID.randomUUID().toString(),
            characterInstanceId = characterInstanceId,
            preset = MotionPreset.TALK_ON_PHONE,
            startTimeMs = startTimeMs,
            endTimeMs = startTimeMs + durationMs
        )
        return scene.copy(
            props = scene.props + phoneProp,
            motionClips = scene.motionClips + phoneMotion
        )
    }

    /**
     * Tea Drinking Automation: Attaches tea cup to hand + brings cup up to mouth smoothly.
     */
    fun applyTeaDrinkAutomation(
        scene: StudioScene,
        characterInstanceId: String,
        startTimeMs: Long,
        durationMs: Long = 2200L
    ): StudioScene {
        val cupProp = SceneProp(
            id = UUID.randomUUID().toString(),
            type = PropType.TEA_CUP,
            label = "চায়ের কাপ",
            scale = 0.85f,
            attachedCharacterId = characterInstanceId,
            attachJoint = RigJoint.HAND_R,
            startTimeMs = startTimeMs,
            endTimeMs = startTimeMs + durationMs
        )
        val drinkMotion = MotionClip(
            id = UUID.randomUUID().toString(),
            characterInstanceId = characterInstanceId,
            preset = MotionPreset.DRINK,
            startTimeMs = startTimeMs,
            endTimeMs = startTimeMs + durationMs
        )
        return scene.copy(
            props = scene.props + cupProp,
            motionClips = scene.motionClips + drinkMotion
        )
    }

    /**
     * Driving / Riding Vehicle Automation: Character sits on car/rickshaw and moves together!
     */
    fun applyDriveVehicleAutomation(
        scene: StudioScene,
        characterInstanceId: String,
        isRickshaw: Boolean,
        startTimeMs: Long,
        durationMs: Long = 3000L,
        direction: Int = 1
    ): StudioScene {
        val propType = if (isRickshaw) PropType.RICKSHAW else PropType.VEHICLE
        val preset = if (isRickshaw) MotionPreset.RIDE_RICKSHAW else MotionPreset.DRIVE_CAR
        val vehicleProp = SceneProp(
            id = UUID.randomUUID().toString(),
            type = propType,
            label = propType.label,
            scale = 1.65f,
            colorHex = if (isRickshaw) 0xFF10B981 else 0xFF0EA5E9,
            attachedCharacterId = characterInstanceId,
            attachJoint = RigJoint.HIP,
            zOrder = 1,
            startTimeMs = startTimeMs,
            endTimeMs = startTimeMs + durationMs
        )
        val driveMotion = MotionClip(
            id = UUID.randomUUID().toString(),
            characterInstanceId = characterInstanceId,
            preset = preset,
            startTimeMs = startTimeMs,
            endTimeMs = startTimeMs + durationMs,
            direction = direction
        )
        return scene.copy(
            props = scene.props + vehicleProp,
            motionClips = scene.motionClips + driveMotion
        )
    }

    /**
     * Multi-character Interaction Automation covering all 13 requested interaction presets.
     */
    fun applyInteractionPreset(
        scene: StudioScene,
        actorAId: String,
        actorBId: String,
        preset: InteractionPreset,
        startTimeMs: Long
    ): StudioScene {
        val a = scene.characters.find { it.id == actorAId } ?: return scene
        val b = scene.characters.find { it.id == actorBId } ?: return scene
        val dur = 2400L

        val updatedChars = scene.characters.map { ch ->
            when (ch.id) {
                a.id -> ch.copy(facingRight = b.x >= a.x, isSpeaking = preset == InteractionPreset.TALKING || preset == InteractionPreset.ARGUING)
                b.id -> ch.copy(facingRight = a.x >= b.x, isSpeaking = false)
                else -> ch
            }
        }

        when (preset) {
            InteractionPreset.PACKET_HANDOFF ->
                return applyPacketHandoffAutomation(scene, actorAId, actorBId, startTimeMs, PropType.PARCEL)
            InteractionPreset.MARKET_BUY_WEIGH ->
                return applyWeighingAndBuyingAutomation(scene, actorAId, actorBId, startTimeMs, isFish = false)
            InteractionPreset.FISH_SELL ->
                return applyWeighingAndBuyingAutomation(scene, actorAId, actorBId, startTimeMs, isFish = true)
            InteractionPreset.TEA_SERVE ->
                return applyTeaStallServeAutomation(scene, actorAId, actorBId, startTimeMs)
            InteractionPreset.CLASSROOM_TEACH_QA ->
                return applyClassroomTeachAutomation(scene, actorAId, listOf(actorBId), startTimeMs)
            else -> Unit
        }

        val (motionA, motionB, faceA, faceB) = when (preset) {
            InteractionPreset.TALKING, InteractionPreset.LISTENING ->
                Quad(MotionPreset.STAND, MotionPreset.STAND, FacialExpression.SMILE, FacialExpression.SMILE)
            InteractionPreset.GREETING ->
                Quad(MotionPreset.GREET_SALAM, MotionPreset.WAVE, FacialExpression.SMILE, FacialExpression.LAUGH)
            InteractionPreset.HANDSHAKE ->
                Quad(MotionPreset.GIVE_OBJECT, MotionPreset.RECEIVE_OBJECT, FacialExpression.SMILE, FacialExpression.SMILE)
            InteractionPreset.GIVING_OBJECT, InteractionPreset.RECEIVING_OBJECT ->
                Quad(MotionPreset.GIVE_OBJECT, MotionPreset.RECEIVE_OBJECT, FacialExpression.SMILE, FacialExpression.SURPRISED)
            InteractionPreset.WALKING_TOGETHER ->
                Quad(MotionPreset.WALK, MotionPreset.WALK, FacialExpression.SMILE, FacialExpression.SMILE)
            InteractionPreset.SITTING_TOGETHER ->
                Quad(MotionPreset.SIT, MotionPreset.SIT, FacialExpression.SMILE, FacialExpression.SMILE)
            InteractionPreset.LAUGHING_TOGETHER ->
                Quad(MotionPreset.EMOTION_HAPPY, MotionPreset.HAPPY_DANCE, FacialExpression.LAUGH, FacialExpression.LAUGH)
            InteractionPreset.ARGUING ->
                Quad(MotionPreset.EMOTION_ANGRY, MotionPreset.POINT, FacialExpression.ANGRY, FacialExpression.ANGRY)
            InteractionPreset.POINTING_AT ->
                Quad(MotionPreset.POINT, MotionPreset.EMOTION_SURPRISED, FacialExpression.SMILE, FacialExpression.SURPRISED)
            InteractionPreset.LOOKING_AT ->
                Quad(MotionPreset.STAND, MotionPreset.STAND, FacialExpression.CONFUSED, FacialExpression.SMILE)
            InteractionPreset.REACTING_TO_DIALOGUE ->
                Quad(MotionPreset.SHRUG, MotionPreset.EMOTION_EXCITED, FacialExpression.CONFUSED, FacialExpression.SURPRISED)
            else -> Quad(MotionPreset.STAND, MotionPreset.STAND, FacialExpression.SMILE, FacialExpression.SMILE)
        }

        val clips = listOf(
            MotionClip(UUID.randomUUID().toString(), a.id, motionA, startTimeMs, startTimeMs + dur),
            MotionClip(UUID.randomUUID().toString(), b.id, motionB, startTimeMs, startTimeMs + dur)
        )
        val faces = listOf(
            FaceClip(UUID.randomUUID().toString(), a.id, faceA, EyeDirection.CENTER, true, 2600L, startTimeMs, startTimeMs + dur),
            FaceClip(UUID.randomUUID().toString(), b.id, faceB, EyeDirection.CENTER, true, 2600L, startTimeMs, startTimeMs + dur)
        )

        var newProps = scene.props
        var newKeyframes = scene.keyframes
        if (preset == InteractionPreset.GIVING_OBJECT || preset == InteractionPreset.RECEIVING_OBJECT) {
            val giftId = UUID.randomUUID().toString()
            val midTime = startTimeMs + dur / 2
            newProps = newProps + SceneProp(
                id = giftId,
                type = PropType.BOOK,
                label = "উপহার",
                x = a.x,
                y = a.y - 0.14f,
                startTimeMs = startTimeMs,
                endTimeMs = startTimeMs + dur
            )
            newKeyframes = newKeyframes + listOf(
                Keyframe(UUID.randomUUID().toString(), giftId, KeyframeTargetType.PROP_POS_X, null, startTimeMs, a.x + (if (b.x >= a.x) 0.05f else -0.05f)),
                Keyframe(UUID.randomUUID().toString(), giftId, KeyframeTargetType.PROP_POS_X, null, midTime, (a.x + b.x) * 0.5f),
                Keyframe(UUID.randomUUID().toString(), giftId, KeyframeTargetType.PROP_POS_X, null, startTimeMs + dur, b.x + (if (a.x >= b.x) 0.05f else -0.05f))
            )
        }

        return scene.copy(
            characters = updatedChars,
            motionClips = scene.motionClips + clips,
            faceClips = scene.faceClips + faces,
            props = newProps,
            keyframes = newKeyframes
        )
    }

    /**
     * Hand-to-hand Packet/Parcel Transfer: Actor A gives Prop -> smooth flight keyframes -> Actor B carries it!
     */
    fun applyPacketHandoffAutomation(
        scene: StudioScene,
        giverId: String,
        receiverId: String,
        startTimeMs: Long,
        propType: PropType = PropType.PARCEL
    ): StudioScene {
        val giver = scene.characters.find { it.id == giverId } ?: return scene
        val receiver = scene.characters.find { it.id == receiverId } ?: return scene
        val dur = 2000L
        val midTime = startTimeMs + 1000L
        val endTime = startTimeMs + dur

        val updatedChars = scene.characters.map { ch ->
            when (ch.id) {
                giver.id -> ch.copy(facingRight = receiver.x >= giver.x)
                receiver.id -> ch.copy(facingRight = giver.x >= receiver.x)
                else -> ch
            }
        }
        val clips = listOf(
            MotionClip(UUID.randomUUID().toString(), giver.id, MotionPreset.GIVE_OBJECT, startTimeMs, endTime),
            MotionClip(UUID.randomUUID().toString(), receiver.id, MotionPreset.RECEIVE_OBJECT, startTimeMs + 250L, endTime)
        )
        val handPropId = UUID.randomUUID().toString()
        val flyingProp = SceneProp(
            id = handPropId,
            type = propType,
            label = propType.label,
            x = giver.x,
            y = giver.y - 0.14f,
            scale = 0.90f,
            zOrder = 6,
            startTimeMs = startTimeMs,
            endTimeMs = endTime
        )
        val carriedProp = SceneProp(
            id = UUID.randomUUID().toString(),
            type = propType,
            label = "${propType.label} (হাতে)",
            scale = 0.88f,
            zOrder = 6,
            attachedCharacterId = receiver.id,
            attachJoint = RigJoint.HAND_R,
            startTimeMs = endTime,
            endTimeMs = maxOf(scene.durationMs, endTime + 2500L)
        )
        val kfs = listOf(
            Keyframe(UUID.randomUUID().toString(), handPropId, KeyframeTargetType.PROP_POS_X, null, startTimeMs, giver.x + (if (receiver.x >= giver.x) 0.06f else -0.06f)),
            Keyframe(UUID.randomUUID().toString(), handPropId, KeyframeTargetType.PROP_POS_X, null, midTime, (giver.x + receiver.x) * 0.5f),
            Keyframe(UUID.randomUUID().toString(), handPropId, KeyframeTargetType.PROP_POS_X, null, endTime, receiver.x + (if (giver.x >= receiver.x) 0.05f else -0.05f)),
            Keyframe(UUID.randomUUID().toString(), handPropId, KeyframeTargetType.PROP_POS_Y, null, startTimeMs, giver.y - 0.14f),
            Keyframe(UUID.randomUUID().toString(), handPropId, KeyframeTargetType.PROP_POS_Y, null, midTime, giver.y - 0.19f),
            Keyframe(UUID.randomUUID().toString(), handPropId, KeyframeTargetType.PROP_POS_Y, null, endTime, receiver.y - 0.13f)
        )
        return scene.copy(
            characters = updatedChars,
            motionClips = scene.motionClips + clips,
            props = scene.props + flyingProp + carriedProp,
            keyframes = scene.keyframes + kfs,
            durationMs = maxOf(scene.durationMs, endTime + 1200L).coerceAtMost(360_000L)
        )
    }

    /**
     * Market Buying Flow:
     * Step 1: Seller weighs veggies/fish on Weighing Scale (WEIGH_GOODS).
     * Step 2: Goods drop straight from scale into Buyer's Shopping Bag (PACK_INTO_BAG).
     * Step 3: Buyer hands Money Note to Seller (PAY_MONEY).
     */
    fun applyWeighingAndBuyingAutomation(
        scene: StudioScene,
        sellerId: String,
        buyerId: String,
        startTimeMs: Long,
        isFish: Boolean = false
    ): StudioScene {
        val seller = scene.characters.find { it.id == sellerId } ?: return scene
        val buyer = scene.characters.find { it.id == buyerId } ?: return scene
        val weighEnd = startTimeMs + 2200L
        val packStart = weighEnd
        val packEnd = packStart + 1800L
        val payStart = packEnd
        val payEnd = payStart + 1500L

        val updatedChars = scene.characters.map { ch ->
            when (ch.id) {
                seller.id -> ch.copy(facingRight = buyer.x >= seller.x)
                buyer.id -> ch.copy(facingRight = seller.x >= buyer.x)
                else -> ch
            }
        }
        val itemType = if (isFish) PropType.FISH else PropType.VEGETABLE_BASKET
        val scaleProp = SceneProp(
            id = UUID.randomUUID().toString(),
            type = PropType.WEIGHING_SCALE,
            label = "দাঁড়িপাল্লা",
            scale = 1.0f,
            zOrder = 5,
            attachedCharacterId = seller.id,
            attachJoint = RigJoint.HAND_R,
            startTimeMs = startTimeMs,
            endTimeMs = packEnd
        )
        val buyerBag = SceneProp(
            id = UUID.randomUUID().toString(),
            type = PropType.BAG,
            label = "বাজারের ব্যাগ",
            colorHex = 0xFF059669,
            scale = 0.95f,
            zOrder = 4,
            attachedCharacterId = buyer.id,
            attachJoint = RigJoint.HAND_L,
            startTimeMs = startTimeMs,
            endTimeMs = maxOf(scene.durationMs, payEnd + 2000L)
        )
        val dropGoodsId = UUID.randomUUID().toString()
        val dropGoods = SceneProp(
            id = dropGoodsId,
            type = itemType,
            label = itemType.label,
            x = (seller.x + buyer.x) * 0.5f,
            y = seller.y - 0.21f,
            scale = 0.72f,
            zOrder = 6,
            startTimeMs = packStart,
            endTimeMs = packEnd
        )
        val moneyId = UUID.randomUUID().toString()
        val moneyProp = SceneProp(
            id = moneyId,
            type = PropType.MONEY_NOTE,
            label = "টাকার নোট",
            x = buyer.x,
            y = buyer.y - 0.14f,
            scale = 0.85f,
            zOrder = 7,
            startTimeMs = payStart,
            endTimeMs = payEnd
        )
        val kfs = listOf(
            // Goods drop from scale pan into buyer's bag
            Keyframe(UUID.randomUUID().toString(), dropGoodsId, KeyframeTargetType.PROP_POS_X, null, packStart, seller.x + (if (buyer.x >= seller.x) 0.07f else -0.07f)),
            Keyframe(UUID.randomUUID().toString(), dropGoodsId, KeyframeTargetType.PROP_POS_X, null, packEnd, buyer.x + (if (seller.x >= buyer.x) 0.045f else -0.045f)),
            Keyframe(UUID.randomUUID().toString(), dropGoodsId, KeyframeTargetType.PROP_POS_Y, null, packStart, seller.y - 0.20f),
            Keyframe(UUID.randomUUID().toString(), dropGoodsId, KeyframeTargetType.PROP_POS_Y, null, packEnd - 200L, buyer.y - 0.09f),
            Keyframe(UUID.randomUUID().toString(), dropGoodsId, KeyframeTargetType.PROP_SCALE, null, packStart, 0.78f),
            Keyframe(UUID.randomUUID().toString(), dropGoodsId, KeyframeTargetType.PROP_SCALE, null, packEnd, 0.28f),
            // Money transfers from buyer to seller
            Keyframe(UUID.randomUUID().toString(), moneyId, KeyframeTargetType.PROP_POS_X, null, payStart, buyer.x),
            Keyframe(UUID.randomUUID().toString(), moneyId, KeyframeTargetType.PROP_POS_X, null, payEnd, seller.x),
            Keyframe(UUID.randomUUID().toString(), moneyId, KeyframeTargetType.PROP_POS_Y, null, payStart, buyer.y - 0.14f),
            Keyframe(UUID.randomUUID().toString(), moneyId, KeyframeTargetType.PROP_POS_Y, null, payEnd, seller.y - 0.14f)
        )
        val clips = listOf(
            MotionClip(UUID.randomUUID().toString(), seller.id, MotionPreset.WEIGH_GOODS, startTimeMs, weighEnd),
            MotionClip(UUID.randomUUID().toString(), buyer.id, MotionPreset.STAND, startTimeMs, weighEnd),
            MotionClip(UUID.randomUUID().toString(), seller.id, MotionPreset.GIVE_OBJECT, packStart, packEnd),
            MotionClip(UUID.randomUUID().toString(), buyer.id, MotionPreset.PACK_INTO_BAG, packStart, packEnd),
            MotionClip(UUID.randomUUID().toString(), buyer.id, MotionPreset.PAY_MONEY, payStart, payEnd),
            MotionClip(UUID.randomUUID().toString(), seller.id, MotionPreset.RECEIVE_OBJECT, payStart, payEnd)
        )
        return scene.copy(
            characters = updatedChars,
            props = scene.props + scaleProp + buyerBag + dropGoods + moneyProp,
            motionClips = scene.motionClips + clips,
            keyframes = scene.keyframes + kfs,
            durationMs = maxOf(scene.durationMs, payEnd + 800L).coerceAtMost(360_000L)
        )
    }

    /**
     * Tea Stall Serve Automation: Tea vendor pours with kettle -> cup handed to customer -> drinks tea.
     */
    fun applyTeaStallServeAutomation(
        scene: StudioScene,
        vendorId: String,
        customerId: String,
        startTimeMs: Long
    ): StudioScene {
        val vendor = scene.characters.find { it.id == vendorId } ?: return scene
        val customer = scene.characters.find { it.id == customerId } ?: return scene
        val pourEnd = startTimeMs + 2000L
        val drinkStart = pourEnd
        val drinkEnd = drinkStart + 2200L

        val kettle = SceneProp(
            id = UUID.randomUUID().toString(),
            type = PropType.TEA_KETTLE,
            label = "চায়ের কেতলি",
            scale = 0.95f,
            zOrder = 5,
            attachedCharacterId = vendor.id,
            attachJoint = RigJoint.HAND_R,
            startTimeMs = startTimeMs,
            endTimeMs = pourEnd
        )
        val cup = SceneProp(
            id = UUID.randomUUID().toString(),
            type = PropType.TEA_CUP,
            label = "গরম চা",
            scale = 0.85f,
            zOrder = 5,
            attachedCharacterId = customer.id,
            attachJoint = RigJoint.HAND_R,
            startTimeMs = pourEnd - 300L,
            endTimeMs = drinkEnd
        )
        val clips = listOf(
            MotionClip(UUID.randomUUID().toString(), vendor.id, MotionPreset.POUR_TEA, startTimeMs, pourEnd),
            MotionClip(UUID.randomUUID().toString(), customer.id, MotionPreset.RECEIVE_OBJECT, pourEnd - 500L, pourEnd + 300L),
            MotionClip(UUID.randomUUID().toString(), customer.id, MotionPreset.DRINK, drinkStart, drinkEnd)
        )
        return scene.copy(
            props = scene.props + kettle + cup,
            motionClips = scene.motionClips + clips,
            durationMs = maxOf(scene.durationMs, drinkEnd + 600L).coerceAtMost(360_000L)
        )
    }

    /**
     * Fishing Cast Automation: Casts fishing net & fish jumps into wicker fish basket.
     */
    fun applyFishingNetAutomation(
        scene: StudioScene,
        fishermanId: String,
        startTimeMs: Long,
        durationMs: Long = 2600L
    ): StudioScene {
        val fisher = scene.characters.find { it.id == fishermanId } ?: return scene
        val endMs = startTimeMs + durationMs
        val netProp = SceneProp(
            id = UUID.randomUUID().toString(),
            type = PropType.FISHING_NET,
            label = "মাছ ধরার জাল",
            scale = 1.05f,
            zOrder = 5,
            attachedCharacterId = fisher.id,
            attachJoint = RigJoint.HAND_R,
            startTimeMs = startTimeMs,
            endTimeMs = endMs
        )
        val basketX = (fisher.x + if (fisher.facingRight) -0.14f else 0.14f).coerceIn(0.12f, 0.88f)
        val basketProp = SceneProp(
            id = UUID.randomUUID().toString(),
            type = PropType.FISH_BASKET,
            label = "মাছের ঝুড়ি",
            x = basketX,
            y = fisher.y,
            scale = 0.95f,
            zOrder = 3,
            startTimeMs = startTimeMs,
            endTimeMs = maxOf(scene.durationMs, endMs + 2000L)
        )
        val fishId = UUID.randomUUID().toString()
        val caughtFish = SceneProp(
            id = fishId,
            type = PropType.FISH,
            label = "বেলে মাছ",
            x = fisher.x + if (fisher.facingRight) 0.16f else -0.16f,
            y = fisher.y - 0.04f,
            scale = 0.82f,
            zOrder = 6,
            startTimeMs = startTimeMs + 900L,
            endTimeMs = endMs
        )
        val kfs = listOf(
            Keyframe(UUID.randomUUID().toString(), fishId, KeyframeTargetType.PROP_POS_X, null, startTimeMs + 900L, fisher.x + if (fisher.facingRight) 0.18f else -0.18f),
            Keyframe(UUID.randomUUID().toString(), fishId, KeyframeTargetType.PROP_POS_X, null, endMs, basketX),
            Keyframe(UUID.randomUUID().toString(), fishId, KeyframeTargetType.PROP_POS_Y, null, startTimeMs + 900L, fisher.y - 0.02f),
            Keyframe(UUID.randomUUID().toString(), fishId, KeyframeTargetType.PROP_POS_Y, null, (startTimeMs + 900L + endMs) / 2, fisher.y - 0.24f),
            Keyframe(UUID.randomUUID().toString(), fishId, KeyframeTargetType.PROP_POS_Y, null, endMs, fisher.y - 0.03f)
        )
        val clip = MotionClip(
            id = UUID.randomUUID().toString(),
            characterInstanceId = fisher.id,
            preset = MotionPreset.CAST_FISHING_NET,
            startTimeMs = startTimeMs,
            endTimeMs = endMs
        )
        return scene.copy(
            props = scene.props + netProp + basketProp + caughtFish,
            motionClips = scene.motionClips + clip,
            keyframes = scene.keyframes + kfs,
            durationMs = maxOf(scene.durationMs, endMs + 800L).coerceAtMost(360_000L)
        )
    }

    /**
     * Classroom Teaching Automation: Places Blackboard + Benches, Teacher teaches at board,
     * seated students raise hand & answer cleanly.
     */
    fun applyClassroomTeachAutomation(
        scene: StudioScene,
        teacherId: String,
        studentIds: List<String>,
        startTimeMs: Long
    ): StudioScene {
        val teacher = scene.characters.find { it.id == teacherId } ?: return scene
        val teachEnd = startTimeMs + 2600L
        val answerStart = teachEnd
        val answerEnd = answerStart + 2200L

        val boardProp = SceneProp(
            id = UUID.randomUUID().toString(),
            type = PropType.BLACKBOARD,
            label = "ব্ল্যাকবোর্ড",
            x = teacher.x.coerceIn(0.18f, 0.42f),
            y = 0.48f,
            scale = 1.35f,
            zOrder = 1,
            startTimeMs = startTimeMs,
            endTimeMs = maxOf(scene.durationMs, answerEnd + 800L)
        )
        val benchProps = studentIds.mapIndexed { idx, sId ->
            val st = scene.characters.find { it.id == sId }
            SceneProp(
                id = UUID.randomUUID().toString(),
                type = PropType.SCHOOL_BENCH,
                label = "ছাত্র বেঞ্চ ${idx + 1}",
                x = st?.x ?: (0.58f + idx * 0.16f).coerceIn(0.45f, 0.88f),
                y = (st?.y ?: 0.77f) + 0.02f,
                scale = 1.0f,
                zOrder = 1,
                startTimeMs = startTimeMs,
                endTimeMs = maxOf(scene.durationMs, answerEnd + 800L)
            )
        }
        val clips = mutableListOf(
            MotionClip(UUID.randomUUID().toString(), teacher.id, MotionPreset.TEACH_BOARD, startTimeMs, teachEnd),
            MotionClip(UUID.randomUUID().toString(), teacher.id, MotionPreset.TALK_SILENT, startTimeMs, teachEnd)
        )
        studentIds.forEachIndexed { idx, sId ->
            clips += MotionClip(UUID.randomUUID().toString(), sId, MotionPreset.SIT, startTimeMs, teachEnd)
            if (idx == 0) {
                clips += MotionClip(UUID.randomUUID().toString(), sId, MotionPreset.RAISE_HAND, answerStart, answerStart + 1000L)
                clips += MotionClip(UUID.randomUUID().toString(), sId, MotionPreset.TALK_SILENT, answerStart + 600L, answerEnd)
            } else {
                clips += MotionClip(UUID.randomUUID().toString(), sId, MotionPreset.SIT, answerStart, answerEnd)
            }
        }
        return scene.copy(
            props = scene.props + boardProp + benchProps,
            motionClips = scene.motionClips + clips,
            durationMs = maxOf(scene.durationMs, answerEnd + 800L).coerceAtMost(360_000L)
        )
    }

    /**
     * AI Auto Camera Automation: Creates cinematic multi-camera cuts following dialogue & motion.
     */
    fun generateAutoCameraCuts(scene: StudioScene): StudioScene {
        val camWide = CameraNode(
            id = "cam_wide",
            name = "ক্যামেরা ১: ওয়াইড দৃশ্য",
            panX = 0f,
            panY = 0f,
            zoom = CameraAnglePreset.WIDE_SHOT.zoom,
            anglePreset = CameraAnglePreset.WIDE_SHOT
        )
        val firstChar = scene.characters.firstOrNull()
        val secondChar = scene.characters.getOrNull(1)

        val (panAx, panAy, zoomA) = AnimationEvaluator.clampCameraToBounds(
            panX = ((firstChar?.x ?: 0.35f) - 0.5f) * 0.9f,
            panY = -0.10f,
            zoom = 1.68f
        )
        val camA = CameraNode(
            id = "cam_char_a",
            name = "ক্যামেরা ২: ${firstChar?.name ?: "প্রধান"} ক্লোজ-আপ",
            panX = panAx,
            panY = panAy,
            zoom = zoomA,
            anglePreset = CameraAnglePreset.CLOSE_UP,
            followCharacterId = firstChar?.id
        )
        val (panBx, panBy, zoomB) = AnimationEvaluator.clampCameraToBounds(
            panX = ((secondChar?.x ?: 0.65f) - 0.5f) * 0.9f,
            panY = -0.10f,
            zoom = 1.68f
        )
        val camB = CameraNode(
            id = "cam_char_b",
            name = "ক্যামেরা ৩: ${secondChar?.name ?: "সহ-অভিনেতা"} ক্লোজ-আপ",
            panX = panBx,
            panY = panBy,
            zoom = zoomB,
            anglePreset = CameraAnglePreset.CLOSE_UP,
            followCharacterId = secondChar?.id
        )

        val cameras = listOfNotNull(camWide, camA, if (secondChar != null) camB else null)
        val total = scene.durationMs.coerceAtLeast(4000L)
        val cuts = mutableListOf<CameraCutClip>()
        cuts += CameraCutClip(UUID.randomUUID().toString(), camWide.id, 0L, (total * 0.25f).toLong(), CameraMotionType.ZOOM_IN)

        val motionCuts = scene.motionClips.sortedBy { it.startTimeMs }.filter { it.endTimeMs > it.startTimeMs }
        if (motionCuts.isNotEmpty()) {
            motionCuts.take(6).forEachIndexed { idx, clip ->
                val targetCam = if (clip.characterInstanceId == secondChar?.id && secondChar != null) camB.id else camA.id
                cuts += CameraCutClip(
                    id = UUID.randomUUID().toString(),
                    cameraId = targetCam,
                    startTimeMs = clip.startTimeMs,
                    endTimeMs = clip.endTimeMs.coerceAtMost(total),
                    motionType = if (idx % 2 == 0) CameraMotionType.SMOOTH_TRANSITION else CameraMotionType.FOLLOW,
                    targetCharacterId = clip.characterInstanceId
                )
            }
        } else {
            cuts += CameraCutClip(UUID.randomUUID().toString(), camA.id, (total * 0.25f).toLong(), (total * 0.65f).toLong(), CameraMotionType.FOLLOW)
            if (secondChar != null) {
                cuts += CameraCutClip(UUID.randomUUID().toString(), camB.id, (total * 0.65f).toLong(), (total * 0.88f).toLong(), CameraMotionType.SMOOTH_TRANSITION)
            }
            cuts += CameraCutClip(UUID.randomUUID().toString(), camWide.id, (total * 0.88f).toLong(), total, CameraMotionType.ZOOM_OUT)
        }

        return scene.copy(cameras = cameras, cameraCuts = cuts.sortedBy { it.startTimeMs })
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
