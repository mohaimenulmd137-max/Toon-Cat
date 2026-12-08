package com.example.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.example.domain.model.AmbientDetail
import com.example.domain.model.BackdropElement
import com.example.domain.model.CelestialType
import com.example.domain.model.ProceduralSceneSpec
import com.example.domain.model.TerrainType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Modular procedural canvas renderer for dynamically synthesized worlds (ProceduralSceneSpec).
 * Renders multi-layer overscan skies, celestial bodies, animated clouds/stars/fire/bubbles,
 * procedural landmarks (pyramids, palaces, mosques, courts, rockets, bridges, waterfalls, etc.),
 * and textured terrains without any external image dependencies.
 */
object ProceduralWorldRenderer {

    fun drawProceduralWorld(
        canvas: Canvas,
        w: Float,
        h: Float,
        spec: ProceduralSceneSpec,
        timeMs: Long,
        customSkyHex: Long?,
        customGroundHex: Long?,
        fill: Paint,
        stroke: Paint
    ) {
        val horizonY = h * spec.horizonRatio.coerceIn(0.45f, 0.78f)
        val skyTop = (customSkyHex ?: spec.skyTopHex).toInt()
        val skyHorizon = spec.skyHorizonHex.toInt()
        val groundColor = (customGroundHex ?: spec.groundHex).toInt()
        val groundAccent = spec.groundAccentHex.toInt()
        val tSec = timeMs / 1000f

        // 1. Overscan Sky Gradient
        fill.shader = LinearGradient(
            0f, -h * 0.35f, 0f, horizonY,
            skyTop, skyHorizon, Shader.TileMode.CLAMP
        )
        canvas.drawRect(-w * 0.5f, -h * 0.5f, w * 1.5f, horizonY, fill)
        fill.shader = null

        // 2. Nebula / Stars behind celestial bodies
        if (spec.celestial == CelestialType.NEBULA_GALAXY) {
            fill.color = Color.argb(65, 192, 132, 252)
            canvas.drawOval(RectF(w * 0.08f, h * 0.05f, w * 0.78f, h * 0.42f), fill)
            fill.color = Color.argb(55, 56, 189, 248)
            canvas.drawOval(RectF(w * 0.25f, h * 0.12f, w * 0.92f, h * 0.48f), fill)
        }
        if (AmbientDetail.TWINKLING_STARS in spec.ambientDetails) {
            for (i in 0 until 34) {
                val sx = w * (((i * 73 + 19) % 120) / 100f - 0.1f)
                val sy = h * (((i * 41 + 7) % 52) / 100f + 0.03f)
                val pulse = 0.45f + 0.55f * ((sin(tSec * 2.4 + i) + 1.0).toFloat() * 0.5f)
                fill.color = Color.argb((120 + pulse * 130).toInt().coerceIn(0, 255), 255, 255, 240)
                canvas.drawCircle(sx, sy, (1.8f + (i % 3) * 0.9f) * (0.7f + pulse * 0.4f), fill)
            }
        }
        if (AmbientDetail.SHOOTING_STARS in spec.ambientDetails) {
            val cycle = (timeMs % 5200L) / 5200f
            if (cycle < 0.28f) {
                val p = cycle / 0.28f
                val sx = w * (0.15f + p * 0.55f)
                val sy = h * (0.08f + p * 0.22f)
                stroke.color = Color.argb(((1f - p) * 230).toInt().coerceIn(0, 255), 255, 255, 255)
                stroke.strokeWidth = 3f
                canvas.drawLine(sx, sy, sx - w * 0.08f, sy - h * 0.03f, stroke)
            }
        }

        // 3. Celestial Bodies
        drawCelestial(canvas, w, h, horizonY, spec.celestial, skyTop, fill, stroke)

        // 4. Drifting Clouds
        if (AmbientDetail.DRIFTING_CLOUDS in spec.ambientDetails) {
            val drift1 = ((tSec * 14f) % (w * 1.4f)) - w * 0.2f
            val drift2 = ((tSec * 9f + w * 0.55f) % (w * 1.4f)) - w * 0.2f
            fill.color = Color.argb(185, 255, 255, 255)
            drawCloud(canvas, drift1, h * 0.15f, w * 0.085f, fill)
            drawCloud(canvas, drift2, h * 0.22f, w * 0.07f, fill)
        }

        // 5. Back Layer Terrain & Distant Backdrop Elements
        if (BackdropElement.MOUNTAIN_PEAKS in spec.backdropElements) {
            drawMountainRange(canvas, w, h, horizonY, spec.terrain == TerrainType.SNOW_FIELD, fill)
        }
        if (BackdropElement.VOLCANO in spec.backdropElements) {
            drawVolcano(canvas, w, h, horizonY, tSec, fill)
        }
        if (BackdropElement.ROLLING_HILLS in spec.backdropElements) {
            drawRollingHills(canvas, w, h, horizonY, groundAccent, fill)
        }
        if (BackdropElement.PYRAMIDS in spec.backdropElements) {
            drawPyramids(canvas, w, h, horizonY, fill, stroke)
        }
        if (BackdropElement.CITY_SKYLINE in spec.backdropElements) {
            drawCitySkyline(canvas, w, h, horizonY, fill)
        }
        if (BackdropElement.MOSQUE_DOMES in spec.backdropElements) {
            drawMosqueArchitecture(canvas, w, h, horizonY, fill, stroke)
        }
        if (BackdropElement.PALACE_CASTLE in spec.backdropElements) {
            drawPalaceArchitecture(canvas, w, h, horizonY, spec.terrain == TerrainType.MARBLE_HALL, fill, stroke)
        }
        if (BackdropElement.COURTROOM_BENCH in spec.backdropElements) {
            drawCourtroomBackdrop(canvas, w, h, horizonY, fill, stroke)
        }
        if (BackdropElement.WATERFALL in spec.backdropElements) {
            drawWaterfall(canvas, w, h, horizonY, tSec, fill)
        }
        if (BackdropElement.VILLAGE_HUTS in spec.backdropElements) {
            drawVillageHuts(canvas, w, h, horizonY, fill, stroke)
        }
        if (BackdropElement.ROCKET_LAUNCHPAD in spec.backdropElements) {
            drawRocketLaunchpad(canvas, w, h, horizonY, tSec, fill, stroke)
        }
        if (BackdropElement.SPACESHIP in spec.backdropElements) {
            drawSpaceship(canvas, w, h, tSec, fill, stroke)
        }
        if (BackdropElement.STADIUM_LIGHTS in spec.backdropElements) {
            drawStadiumLights(canvas, w, h, horizonY, fill, stroke)
        }
        if (BackdropElement.STAGE_SPOTLIGHTS in spec.backdropElements) {
            drawStageTruss(canvas, w, h, horizonY, fill, stroke)
        }
        if (BackdropElement.BRIDGE_ARCH in spec.backdropElements) {
            drawBridgeArch(canvas, w, h, horizonY, fill, stroke)
        }
        if (BackdropElement.TENT_CAMP in spec.backdropElements) {
            drawCampTent(canvas, w, h, horizonY, fill, stroke)
        }
        if (BackdropElement.PINE_FOREST in spec.backdropElements) {
            for (px in floatArrayOf(0.08f, 0.21f, 0.79f, 0.92f)) {
                drawPineTree(canvas, w * px, horizonY, h * 0.27f, fill)
            }
        }
        if (BackdropElement.LUSH_TREES in spec.backdropElements) {
            drawLushTree(canvas, w * 0.12f, horizonY, h * 0.25f, fill, stroke)
            drawLushTree(canvas, w * 0.88f, horizonY, h * 0.23f, fill, stroke)
        }
        if (BackdropElement.PALM_TREES in spec.backdropElements) {
            drawPalmTree(canvas, w * 0.14f, horizonY, h * 0.28f, fill, stroke)
            drawPalmTree(canvas, w * 0.86f, horizonY, h * 0.25f, fill, stroke)
        }
        if (BackdropElement.CAVE_ROCKS in spec.backdropElements) {
            drawCaveFrame(canvas, w, h, horizonY, fill)
        }

        // 6. Ground / Terrain Layer (Overscan)
        drawTerrain(canvas, w, h, horizonY, spec.terrain, groundColor, groundAccent, tSec, fill, stroke)

        // 7. Ground / Mid-Stage Interactive Scenery Elements
        if (BackdropElement.CORAL_REEFS in spec.backdropElements) {
            drawCoralReefs(canvas, w, h, horizonY, tSec, fill)
        }
        if (BackdropElement.LANTERNS in spec.backdropElements) {
            drawLanterns(canvas, w, h, horizonY, tSec, fill, stroke)
        }
        if (BackdropElement.CAMPFIRE in spec.backdropElements) {
            drawCampfire(canvas, w * 0.50f, horizonY + h * 0.14f, h * 0.11f, tSec, fill)
        }

        // 8. Ambient Foreground Effects (Bubbles, Fireflies, Stage Beams)
        drawAmbientEffects(canvas, w, h, horizonY, spec.ambientDetails, tSec, fill)
    }

    private fun drawCelestial(
        canvas: Canvas,
        w: Float,
        h: Float,
        horizonY: Float,
        celestial: CelestialType,
        skyTop: Int,
        fill: Paint,
        stroke: Paint
    ) {
        when (celestial) {
            CelestialType.NONE -> Unit
            CelestialType.SUN -> {
                fill.color = Color.argb(65, 253, 224, 71)
                canvas.drawCircle(w * 0.80f, h * 0.18f, h * 0.095f, fill)
                fill.color = 0xFFFDE047.toInt()
                canvas.drawCircle(w * 0.80f, h * 0.18f, h * 0.058f, fill)
            }
            CelestialType.GOLDEN_SUNSET -> {
                fill.color = Color.argb(85, 251, 146, 60)
                canvas.drawCircle(w * 0.50f, horizonY - h * 0.06f, h * 0.13f, fill)
                fill.color = 0xFFF97316.toInt()
                canvas.drawCircle(w * 0.50f, horizonY - h * 0.06f, h * 0.078f, fill)
            }
            CelestialType.CRESCENT_MOON -> {
                val mx = w * 0.78f
                val my = h * 0.18f
                val r = h * 0.058f
                fill.color = 0xFFFEF08A.toInt()
                canvas.drawCircle(mx, my, r, fill)
                fill.color = skyTop
                canvas.drawCircle(mx - r * 0.36f, my - r * 0.12f, r * 0.86f, fill)
            }
            CelestialType.FULL_MOON -> {
                val mx = w * 0.80f
                val my = h * 0.17f
                val r = h * 0.065f
                fill.color = Color.argb(55, 254, 249, 195)
                canvas.drawCircle(mx, my, r * 1.45f, fill)
                fill.color = 0xFFFEF9C3.toInt()
                canvas.drawCircle(mx, my, r, fill)
                fill.color = Color.argb(45, 148, 163, 184)
                canvas.drawCircle(mx - r * 0.28f, my - r * 0.15f, r * 0.20f, fill)
                canvas.drawCircle(mx + r * 0.25f, my + r * 0.22f, r * 0.15f, fill)
            }
            CelestialType.SPACE_PLANETS, CelestialType.NEBULA_GALAXY -> {
                // Big ringed planet + blue Earth/crescent planet
                val px = w * 0.78f
                val py = h * 0.20f
                val pr = h * 0.072f
                fill.color = 0xFFF59E0B.toInt()
                canvas.drawCircle(px, py, pr, fill)
                stroke.color = 0xFFFDE68A.toInt()
                stroke.strokeWidth = 5f
                canvas.save()
                canvas.rotate(-18f, px, py)
                canvas.drawOval(RectF(px - pr * 1.65f, py - pr * 0.34f, px + pr * 1.65f, py + pr * 0.34f), stroke)
                canvas.restore()

                fill.color = 0xFF38BDF8.toInt()
                canvas.drawCircle(w * 0.20f, h * 0.16f, h * 0.044f, fill)
                fill.color = 0xFF22C55E.toInt()
                canvas.drawCircle(w * 0.19f, h * 0.15f, h * 0.018f, fill)
            }
        }
    }

    private fun drawTerrain(
        canvas: Canvas,
        w: Float,
        h: Float,
        horizonY: Float,
        terrain: TerrainType,
        groundColor: Int,
        groundAccent: Int,
        tSec: Float,
        fill: Paint,
        stroke: Paint
    ) {
        fill.color = groundColor
        canvas.drawRect(-w * 0.5f, horizonY, w * 1.5f, h * 1.5f, fill)

        when (terrain) {
            TerrainType.FLAT_GRASS -> {
                fill.color = groundAccent
                canvas.drawRect(-w * 0.5f, horizonY, w * 1.5f, horizonY + h * 0.03f, fill)
            }
            TerrainType.DIRT_PATH -> {
                fill.color = 0xFFD2B48C.toInt()
                canvas.drawRect(-w * 0.3f, horizonY + h * 0.07f, w * 1.3f, horizonY + h * 0.24f, fill)
            }
            TerrainType.ROAD_ASPHALT -> {
                fill.color = 0xFF334155.toInt()
                canvas.drawRect(-w * 0.5f, horizonY + h * 0.02f, w * 1.5f, h * 1.4f, fill)
                fill.color = 0xFFFACC15.toInt()
                for (i in -1..6) {
                    canvas.drawRect(i * w * 0.18f, horizonY + h * 0.14f, i * w * 0.18f + w * 0.09f, horizonY + h * 0.165f, fill)
                }
            }
            TerrainType.DESERT_DUNES -> {
                fill.color = groundAccent
                val dune = Path().apply {
                    moveTo(-w * 0.4f, horizonY + h * 0.06f)
                    quadTo(w * 0.18f, horizonY - h * 0.02f, w * 0.52f, horizonY + h * 0.06f)
                    quadTo(w * 0.85f, horizonY + h * 0.12f, w * 1.4f, horizonY + h * 0.04f)
                    lineTo(w * 1.4f, horizonY + h * 0.18f)
                    lineTo(-w * 0.4f, horizonY + h * 0.18f)
                    close()
                }
                canvas.drawPath(dune, fill)
            }
            TerrainType.SNOW_FIELD -> {
                fill.color = 0xFFFFFFFF.toInt()
                val drift = Path().apply {
                    moveTo(-w * 0.3f, horizonY + h * 0.04f)
                    quadTo(w * 0.25f, horizonY - h * 0.02f, w * 0.65f, horizonY + h * 0.05f)
                    quadTo(w * 0.90f, horizonY + h * 0.08f, w * 1.3f, horizonY + h * 0.02f)
                    lineTo(w * 1.3f, horizonY + h * 0.14f)
                    lineTo(-w * 0.3f, horizonY + h * 0.14f)
                    close()
                }
                canvas.drawPath(drift, fill)
            }
            TerrainType.OCEAN_WATER, TerrainType.UNDERWATER_SEABED -> {
                if (terrain == TerrainType.OCEAN_WATER) {
                    stroke.color = Color.argb(110, 224, 242, 254)
                    stroke.strokeWidth = 3f
                    for (row in 0..3) {
                        val wy = horizonY + h * (0.04f + row * 0.065f)
                        val shift = sin(tSec * 2f + row).toFloat() * 14f
                        for (col in 0..4) {
                            val wx = w * (0.08f + col * 0.20f) + shift
                            canvas.drawLine(wx, wy, wx + w * 0.09f, wy, stroke)
                        }
                    }
                } else {
                    // Underwater sandy floor wavy crest
                    fill.color = groundAccent
                    canvas.drawRect(-w * 0.5f, horizonY, w * 1.5f, horizonY + h * 0.04f, fill)
                }
            }
            TerrainType.MOON_CRATERS -> {
                val craters = listOf(0.18f to 0.12f, 0.52f to 0.16f, 0.82f to 0.10f)
                for ((cx, cy) in craters) {
                    fill.color = groundAccent
                    canvas.drawOval(RectF(w * (cx - 0.08f), horizonY + h * (cy - 0.03f), w * (cx + 0.08f), horizonY + h * (cy + 0.03f)), fill)
                    fill.color = Color.argb(70, 0, 0, 0)
                    canvas.drawOval(RectF(w * (cx - 0.06f), horizonY + h * (cy - 0.02f), w * (cx + 0.06f), horizonY + h * (cy + 0.018f)), fill)
                }
            }
            TerrainType.WOODEN_FLOOR -> {
                stroke.color = Color.argb(95, 45, 22, 8)
                stroke.strokeWidth = 2.5f
                for (i in 1..6) {
                    val ly = horizonY + h * i * 0.06f
                    canvas.drawLine(-w * 0.3f, ly, w * 1.3f, ly, stroke)
                }
            }
            TerrainType.MARBLE_HALL -> {
                // Royal carpet strip down stage center
                fill.color = 0xFFB91C1C.toInt()
                canvas.drawRect(w * 0.26f, horizonY + h * 0.02f, w * 0.74f, h * 1.4f, fill)
                fill.color = 0xFFFACC15.toInt()
                canvas.drawRect(w * 0.26f, horizonY + h * 0.02f, w * 0.28f, h * 1.4f, fill)
                canvas.drawRect(w * 0.72f, horizonY + h * 0.02f, w * 0.74f, h * 1.4f, fill)
            }
            TerrainType.RIVER_BANK -> {
                fill.color = 0xFF0284C7.toInt()
                canvas.drawRect(-w * 0.5f, horizonY - h * 0.05f, w * 1.5f, horizonY + h * 0.08f, fill)
                stroke.color = Color.argb(120, 224, 242, 254)
                stroke.strokeWidth = 2.5f
                val waveOff = sin(tSec * 2.2).toFloat() * 12f
                canvas.drawLine(w * 0.12f + waveOff, horizonY + h * 0.02f, w * 0.38f + waveOff, horizonY + h * 0.02f, stroke)
                canvas.drawLine(w * 0.58f - waveOff, horizonY + h * 0.04f, w * 0.86f - waveOff, horizonY + h * 0.04f, stroke)
            }
        }
    }

    private fun drawMountainRange(canvas: Canvas, w: Float, h: Float, horizonY: Float, snowCaps: Boolean, fill: Paint) {
        val peaks = listOf(0.14f to 0.40f, 0.46f to 0.48f, 0.82f to 0.38f)
        for ((px, ph) in peaks) {
            fill.color = 0xFF475569.toInt()
            val p = Path().apply {
                moveTo(w * (px - 0.28f), horizonY)
                lineTo(w * px, horizonY - h * ph)
                lineTo(w * (px + 0.28f), horizonY)
                close()
            }
            canvas.drawPath(p, fill)
            if (snowCaps) {
                fill.color = 0xFFF8FAFC.toInt()
                val cap = Path().apply {
                    moveTo(w * px, horizonY - h * ph)
                    lineTo(w * (px - 0.09f), horizonY - h * ph * 0.68f)
                    lineTo(w * (px + 0.09f), horizonY - h * ph * 0.68f)
                    close()
                }
                canvas.drawPath(cap, fill)
            }
        }
    }

    private fun drawRollingHills(canvas: Canvas, w: Float, h: Float, horizonY: Float, hillColor: Int, fill: Paint) {
        fill.color = Color.argb(170, Color.red(hillColor), Color.green(hillColor), Color.blue(hillColor))
        val path = Path().apply {
            moveTo(-w * 0.3f, horizonY)
            quadTo(w * 0.24f, horizonY - h * 0.16f, w * 0.62f, horizonY)
            quadTo(w * 0.90f, horizonY - h * 0.12f, w * 1.3f, horizonY)
            close()
        }
        canvas.drawPath(path, fill)
    }

    private fun drawPyramids(canvas: Canvas, w: Float, h: Float, horizonY: Float, fill: Paint, stroke: Paint) {
        val pyramids = listOf(0.28f to 0.34f, 0.62f to 0.42f, 0.86f to 0.24f)
        stroke.color = 0xFF78350F.toInt()
        stroke.strokeWidth = 2f
        for ((px, ph) in pyramids) {
            val baseHalf = ph * 0.44f
            fill.color = 0xFFEAB308.toInt()
            val lit = Path().apply {
                moveTo(w * px, horizonY - h * ph)
                lineTo(w * (px - baseHalf), horizonY)
                lineTo(w * (px + baseHalf * 0.18f), horizonY)
                close()
            }
            canvas.drawPath(lit, fill)
            fill.color = 0xFFA16207.toInt()
            val shadow = Path().apply {
                moveTo(w * px, horizonY - h * ph)
                lineTo(w * (px + baseHalf * 0.18f), horizonY)
                lineTo(w * (px + baseHalf), horizonY)
                close()
            }
            canvas.drawPath(shadow, fill)
        }
    }

    private fun drawCitySkyline(canvas: Canvas, w: Float, h: Float, horizonY: Float, fill: Paint) {
        val heights = floatArrayOf(0.28f, 0.40f, 0.24f, 0.44f, 0.32f, 0.36f)
        for (i in heights.indices) {
            val x = w * (0.04f + i * 0.155f)
            val bw = w * 0.135f
            val bh = h * heights[i]
            fill.color = if (i % 2 == 0) 0xFF334155.toInt() else 0xFF475569.toInt()
            canvas.drawRect(x, horizonY - bh, x + bw, horizonY, fill)
            fill.color = 0xFFFDE047.toInt()
            var wy = horizonY - bh + h * 0.03f
            while (wy < horizonY - h * 0.04f) {
                canvas.drawRect(x + bw * 0.2f, wy, x + bw * 0.42f, wy + h * 0.025f, fill)
                canvas.drawRect(x + bw * 0.58f, wy, x + bw * 0.80f, wy + h * 0.025f, fill)
                wy += h * 0.06f
            }
        }
    }

    private fun drawMosqueArchitecture(canvas: Canvas, w: Float, h: Float, horizonY: Float, fill: Paint, stroke: Paint) {
        // White & Emerald Mosque with central dome + twin minarets
        fill.color = 0xFFF8FAFC.toInt()
        canvas.drawRect(w * 0.24f, horizonY - h * 0.26f, w * 0.76f, horizonY, fill)
        stroke.color = 0xFF0F766E.toInt()
        stroke.strokeWidth = 2.5f
        canvas.drawRect(w * 0.24f, horizonY - h * 0.26f, w * 0.76f, horizonY, stroke)

        // Central Dome & side domes
        fill.color = 0xFF059669.toInt()
        canvas.drawArc(RectF(w * 0.39f, horizonY - h * 0.42f, w * 0.61f, horizonY - h * 0.16f), 180f, 180f, true, fill)
        canvas.drawArc(RectF(w * 0.26f, horizonY - h * 0.34f, w * 0.37f, horizonY - h * 0.20f), 180f, 180f, true, fill)
        canvas.drawArc(RectF(w * 0.63f, horizonY - h * 0.34f, w * 0.74f, horizonY - h * 0.20f), 180f, 180f, true, fill)

        // Twin Minarets
        for (mx in floatArrayOf(0.20f, 0.76f)) {
            fill.color = 0xFFE2E8F0.toInt()
            canvas.drawRect(w * mx, horizonY - h * 0.44f, w * (mx + 0.045f), horizonY, fill)
            fill.color = 0xFF059669.toInt()
            canvas.drawArc(RectF(w * mx - 2f, horizonY - h * 0.48f, w * (mx + 0.045f) + 2f, horizonY - h * 0.41f), 180f, 180f, true, fill)
        }
        // Main arch gate
        fill.color = 0xFF0F766E.toInt()
        canvas.drawArc(RectF(w * 0.44f, horizonY - h * 0.18f, w * 0.56f, horizonY + h * 0.05f), 180f, 180f, true, fill)
    }

    private fun drawPalaceArchitecture(canvas: Canvas, w: Float, h: Float, horizonY: Float, indoor: Boolean, fill: Paint, stroke: Paint) {
        if (indoor) {
            // Marble pillars & Golden Throne on center dais
            fill.color = 0xFFE2E8F0.toInt()
            canvas.drawRect(w * 0.12f, -h * 0.1f, w * 0.18f, horizonY, fill)
            canvas.drawRect(w * 0.82f, -h * 0.1f, w * 0.88f, horizonY, fill)
            fill.color = 0xFFF59E0B.toInt()
            canvas.drawRoundRect(RectF(w * 0.41f, horizonY - h * 0.28f, w * 0.59f, horizonY), 14f, 14f, fill)
            fill.color = 0xFFB91C1C.toInt()
            canvas.drawRoundRect(RectF(w * 0.43f, horizonY - h * 0.15f, w * 0.57f, horizonY - h * 0.04f), 8f, 8f, fill)
            return
        }
        // Royal Castle Silhouette with towers & red banners
        fill.color = 0xFFCBD5E1.toInt()
        canvas.drawRect(w * 0.22f, horizonY - h * 0.28f, w * 0.78f, horizonY, fill)
        fill.color = 0xFF94A3B8.toInt()
        canvas.drawRect(w * 0.16f, horizonY - h * 0.40f, w * 0.25f, horizonY, fill)
        canvas.drawRect(w * 0.75f, horizonY - h * 0.40f, w * 0.84f, horizonY, fill)
        canvas.drawRect(w * 0.44f, horizonY - h * 0.44f, w * 0.56f, horizonY - h * 0.22f, fill)
        // Conical tower roofs
        fill.color = 0xFFB91C1C.toInt()
        for (rx in listOf(Triple(0.15f, 0.205f, 0.26f), Triple(0.42f, 0.50f, 0.58f), Triple(0.74f, 0.795f, 0.85f))) {
            val baseH = if (rx.second == 0.50f) 0.44f else 0.40f
            val roof = Path().apply {
                moveTo(w * rx.first, horizonY - h * baseH)
                lineTo(w * rx.second, horizonY - h * (baseH + 0.12f))
                lineTo(w * rx.third, horizonY - h * baseH)
                close()
            }
            canvas.drawPath(roof, fill)
        }
        fill.color = 0xFF451A03.toInt()
        canvas.drawArc(RectF(w * 0.44f, horizonY - h * 0.18f, w * 0.56f, horizonY + h * 0.04f), 180f, 180f, true, fill)
    }

    private fun drawCourtroomBackdrop(canvas: Canvas, w: Float, h: Float, horizonY: Float, fill: Paint, stroke: Paint) {
        // Wood paneling wall & Judge high bench
        fill.color = 0xFF451A03.toInt()
        canvas.drawRect(-w * 0.2f, horizonY - h * 0.24f, w * 1.2f, horizonY, fill)
        fill.color = 0xFF78350F.toInt()
        canvas.drawRect(w * 0.30f, horizonY - h * 0.30f, w * 0.70f, horizonY, fill)
        stroke.color = 0xFFD97706.toInt()
        stroke.strokeWidth = 3f
        canvas.drawRect(w * 0.30f, horizonY - h * 0.30f, w * 0.70f, horizonY, stroke)
        // Golden Emblem Scales of Justice on back wall
        canvas.drawCircle(w * 0.50f, h * 0.22f, h * 0.055f, stroke)
        canvas.drawLine(w * 0.45f, h * 0.22f, w * 0.55f, h * 0.22f, stroke)
    }

    private fun drawWaterfall(canvas: Canvas, w: Float, h: Float, horizonY: Float, tSec: Float, fill: Paint) {
        // Cliff block + cascading blue-white stream
        fill.color = 0xFF475569.toInt()
        canvas.drawRect(w * 0.32f, horizonY - h * 0.42f, w * 0.68f, horizonY, fill)
        fill.color = 0xFF38BDF8.toInt()
        canvas.drawRect(w * 0.42f, horizonY - h * 0.40f, w * 0.58f, horizonY, fill)
        fill.color = Color.argb(175, 255, 255, 255)
        for (i in 0..5) {
            val yShift = ((tSec * 90f + i * 28f) % (h * 0.36f))
            canvas.drawRect(w * (0.43f + (i % 3) * 0.045f), horizonY - h * 0.38f + yShift, w * (0.455f + (i % 3) * 0.045f), horizonY - h * 0.32f + yShift, fill)
        }
        canvas.drawOval(RectF(w * 0.38f, horizonY - h * 0.03f, w * 0.62f, horizonY + h * 0.04f), fill)
    }

    private fun drawVillageHuts(canvas: Canvas, w: Float, h: Float, horizonY: Float, fill: Paint, stroke: Paint) {
        fill.color = 0xFFE6D5B8.toInt()
        canvas.drawRect(w * 0.16f, horizonY - h * 0.16f, w * 0.38f, horizonY, fill)
        fill.color = 0xFFB91C1C.toInt()
        val roof = Path().apply {
            moveTo(w * 0.13f, horizonY - h * 0.16f)
            lineTo(w * 0.27f, horizonY - h * 0.27f)
            lineTo(w * 0.41f, horizonY - h * 0.16f)
            close()
        }
        canvas.drawPath(roof, fill)
        fill.color = 0xFF78350F.toInt()
        canvas.drawRect(w * 0.24f, horizonY - h * 0.10f, w * 0.30f, horizonY, fill)
    }

    private fun drawRocketLaunchpad(canvas: Canvas, w: Float, h: Float, horizonY: Float, tSec: Float, fill: Paint, stroke: Paint) {
        // Gantry Tower + Sleek Space Rocket
        stroke.color = 0xFF94A3B8.toInt()
        stroke.strokeWidth = 3f
        canvas.drawRect(w * 0.68f, horizonY - h * 0.40f, w * 0.74f, horizonY, stroke)
        // Rocket body
        val rx = w * 0.56f
        fill.color = 0xFFF8FAFC.toInt()
        canvas.drawRoundRect(RectF(rx - w * 0.035f, horizonY - h * 0.34f, rx + w * 0.035f, horizonY - h * 0.05f), 14f, 14f, fill)
        fill.color = 0xFFEF4444.toInt()
        val nose = Path().apply {
            moveTo(rx - w * 0.035f, horizonY - h * 0.32f)
            lineTo(rx, horizonY - h * 0.44f)
            lineTo(rx + w * 0.035f, horizonY - h * 0.32f)
            close()
        }
        canvas.drawPath(nose, fill)
        // Animated thruster glow
        val flicker = 0.8f + 0.2f * sin(tSec * 14f).toFloat()
        fill.color = 0xFFF97316.toInt()
        canvas.drawOval(RectF(rx - w * 0.025f * flicker, horizonY - h * 0.06f, rx + w * 0.025f * flicker, horizonY + h * 0.02f * flicker), fill)
    }

    private fun drawSpaceship(canvas: Canvas, w: Float, h: Float, tSec: Float, fill: Paint, stroke: Paint) {
        val sx = w * (0.28f + 0.08f * sin(tSec * 0.9f).toFloat())
        val sy = h * (0.26f + 0.02f * cos(tSec * 1.4f).toFloat())
        fill.color = 0xFF38BDF8.toInt()
        canvas.drawArc(RectF(sx - w * 0.04f, sy - h * 0.05f, sx + w * 0.04f, sy + h * 0.01f), 180f, 180f, true, fill)
        fill.color = 0xFFCBD5E1.toInt()
        canvas.drawOval(RectF(sx - w * 0.085f, sy - h * 0.018f, sx + w * 0.085f, sy + h * 0.022f), fill)
    }

    private fun drawVolcano(canvas: Canvas, w: Float, h: Float, horizonY: Float, tSec: Float, fill: Paint) {
        fill.color = 0xFF3F3F46.toInt()
        val cone = Path().apply {
            moveTo(w * 0.22f, horizonY)
            lineTo(w * 0.44f, horizonY - h * 0.42f)
            lineTo(w * 0.56f, horizonY - h * 0.42f)
            lineTo(w * 0.78f, horizonY)
            close()
        }
        canvas.drawPath(cone, fill)
        val glow = 0.85f + 0.15f * sin(tSec * 8f).toFloat()
        fill.color = 0xFFEA580C.toInt()
        canvas.drawOval(RectF(w * 0.43f, horizonY - h * 0.44f, w * 0.57f, horizonY - h * 0.39f), fill)
        fill.color = 0xFFFACC15.toInt()
        canvas.drawCircle(w * 0.50f, horizonY - h * 0.45f, h * 0.03f * glow, fill)
    }

    private fun drawBridgeArch(canvas: Canvas, w: Float, h: Float, horizonY: Float, fill: Paint, stroke: Paint) {
        // Arched bridge spanning stage horizon
        fill.color = 0xFF78716C.toInt()
        canvas.drawRect(w * 0.08f, horizonY - h * 0.12f, w * 0.92f, horizonY - h * 0.05f, fill)
        stroke.color = 0xFF57534E.toInt()
        stroke.strokeWidth = 6f
        canvas.drawArc(RectF(w * 0.18f, horizonY - h * 0.12f, w * 0.50f, horizonY + h * 0.12f), 180f, 180f, false, stroke)
        canvas.drawArc(RectF(w * 0.50f, horizonY - h * 0.12f, w * 0.82f, horizonY + h * 0.12f), 180f, 180f, false, stroke)
    }

    private fun drawCampTent(canvas: Canvas, w: Float, h: Float, horizonY: Float, fill: Paint, stroke: Paint) {
        fill.color = 0xFFD97706.toInt()
        val tent = Path().apply {
            moveTo(w * 0.16f, horizonY)
            lineTo(w * 0.28f, horizonY - h * 0.20f)
            lineTo(w * 0.40f, horizonY)
            close()
        }
        canvas.drawPath(tent, fill)
        fill.color = 0xFF451A03.toInt()
        val door = Path().apply {
            moveTo(w * 0.25f, horizonY)
            lineTo(w * 0.28f, horizonY - h * 0.12f)
            lineTo(w * 0.31f, horizonY)
            close()
        }
        canvas.drawPath(door, fill)
    }

    private fun drawStadiumLights(canvas: Canvas, w: Float, h: Float, horizonY: Float, fill: Paint, stroke: Paint) {
        stroke.color = 0xFF64748B.toInt()
        stroke.strokeWidth = 4f
        for (px in floatArrayOf(0.14f, 0.86f)) {
            canvas.drawLine(w * px, horizonY, w * px, horizonY - h * 0.42f, stroke)
            fill.color = 0xFFE2E8F0.toInt()
            canvas.drawRect(w * (px - 0.05f), horizonY - h * 0.46f, w * (px + 0.05f), horizonY - h * 0.39f, fill)
        }
    }

    private fun drawStageTruss(canvas: Canvas, w: Float, h: Float, horizonY: Float, fill: Paint, stroke: Paint) {
        fill.color = 0xFF334155.toInt()
        canvas.drawRect(-w * 0.1f, h * 0.05f, w * 1.1f, h * 0.10f, fill)
        fill.color = 0xFFFACC15.toInt()
        for (lx in floatArrayOf(0.22f, 0.50f, 0.78f)) {
            canvas.drawCircle(w * lx, h * 0.11f, h * 0.022f, fill)
        }
    }

    private fun drawCaveFrame(canvas: Canvas, w: Float, h: Float, horizonY: Float, fill: Paint) {
        fill.color = 0xFF1F2937.toInt()
        val roof = Path().apply {
            moveTo(-w * 0.4f, -h * 0.4f)
            lineTo(w * 1.4f, -h * 0.4f)
            lineTo(w * 1.4f, h * 0.16f)
            lineTo(w * 0.86f, h * 0.12f)
            lineTo(w * 0.72f, h * 0.24f)
            lineTo(w * 0.55f, h * 0.14f)
            lineTo(w * 0.35f, h * 0.22f)
            lineTo(w * 0.16f, h * 0.12f)
            lineTo(-w * 0.4f, h * 0.20f)
            close()
        }
        canvas.drawPath(roof, fill)
    }

    private fun drawCoralReefs(canvas: Canvas, w: Float, h: Float, horizonY: Float, tSec: Float, fill: Paint) {
        val sway = sin(tSec * 2.1f).toFloat() * w * 0.015f
        val cols = listOf(0xFFF43F5E.toInt(), 0xFFA855F7.toInt(), 0xFF10B981.toInt(), 0xFFF97316.toInt())
        val xs = floatArrayOf(0.10f, 0.26f, 0.74f, 0.90f)
        for (i in xs.indices) {
            fill.color = cols[i % cols.size]
            val cx = w * xs[i]
            val p = Path().apply {
                moveTo(cx - w * 0.02f, horizonY + h * 0.04f)
                quadTo(cx + sway, horizonY - h * 0.10f, cx + w * 0.015f + sway, horizonY - h * 0.18f)
                lineTo(cx + w * 0.03f, horizonY + h * 0.04f)
                close()
            }
            canvas.drawPath(p, fill)
        }
    }

    private fun drawLanterns(canvas: Canvas, w: Float, h: Float, horizonY: Float, tSec: Float, fill: Paint, stroke: Paint) {
        val glow = 0.85f + 0.15f * sin(tSec * 5f).toFloat()
        for (lx in floatArrayOf(0.18f, 0.82f)) {
            stroke.color = 0xFF334155.toInt()
            stroke.strokeWidth = 2.5f
            canvas.drawLine(w * lx, h * 0.04f, w * lx, h * 0.20f, stroke)
            fill.color = Color.argb(65, 251, 191, 36)
            canvas.drawCircle(w * lx, h * 0.22f, h * 0.06f * glow, fill)
            fill.color = 0xFFF59E0B.toInt()
            canvas.drawOval(RectF(w * lx - w * 0.018f, h * 0.19f, w * lx + w * 0.018f, h * 0.25f), fill)
        }
    }

    private fun drawCampfire(canvas: Canvas, cx: Float, cy: Float, size: Float, tSec: Float, fill: Paint) {
        fill.color = 0xFF5C3A21.toInt()
        canvas.drawRect(cx - size * 0.45f, cy, cx + size * 0.45f, cy + size * 0.16f, fill)
        val fScale = 0.85f + 0.22f * sin(tSec * 12f).toFloat()
        fill.color = 0xFFEA580C.toInt()
        val outer = Path().apply {
            moveTo(cx - size * 0.30f, cy + size * 0.04f)
            quadTo(cx - size * 0.18f, cy - size * 0.65f * fScale, cx, cy - size * 0.90f * fScale)
            quadTo(cx + size * 0.18f, cy - size * 0.65f * fScale, cx + size * 0.30f, cy + size * 0.04f)
            close()
        }
        canvas.drawPath(outer, fill)
        fill.color = 0xFFFACC15.toInt()
        val inner = Path().apply {
            moveTo(cx - size * 0.15f, cy + size * 0.02f)
            quadTo(cx, cy - size * 0.55f * fScale, cx + size * 0.15f, cy + size * 0.02f)
            close()
        }
        canvas.drawPath(inner, fill)
    }

    private fun drawAmbientEffects(
        canvas: Canvas,
        w: Float,
        h: Float,
        horizonY: Float,
        ambient: List<AmbientDetail>,
        tSec: Float,
        fill: Paint
    ) {
        if (AmbientDetail.RISING_BUBBLES in ambient) {
            fill.color = Color.argb(150, 224, 242, 254)
            for (i in 0 until 14) {
                val bx = w * (((i * 67 + 13) % 90 + 5) / 100f) + sin(tSec * 2f + i).toFloat() * 8f
                val by = h - ((tSec * 55f + i * 71f) % h)
                canvas.drawCircle(bx, by, 4f + (i % 4) * 2.5f, fill)
            }
        }
        if (AmbientDetail.GLOWING_FIREFLIES in ambient) {
            for (i in 0 until 12) {
                val fx = w * (((i * 83 + 11) % 92 + 4) / 100f) + cos(tSec * 1.4 + i).toFloat() * 14f
                val fy = horizonY - h * 0.14f + sin(tSec * 2.1 + i * 1.7).toFloat() * (h * 0.12f)
                val alpha = (110 + 130 * ((sin(tSec * 3.5 + i) + 1.0) * 0.5)).toInt().coerceIn(0, 255)
                fill.color = Color.argb(alpha, 190, 242, 100)
                canvas.drawCircle(fx, fy, 4.2f, fill)
            }
        }
        if (AmbientDetail.STAGE_BEAMS in ambient) {
            val sweep = sin(tSec * 1.8f).toFloat() * w * 0.12f
            fill.color = Color.argb(42, 56, 189, 248)
            val beam1 = Path().apply {
                moveTo(w * 0.22f, h * 0.11f)
                lineTo(w * 0.10f + sweep, horizonY + h * 0.25f)
                lineTo(w * 0.36f + sweep, horizonY + h * 0.25f)
                close()
            }
            canvas.drawPath(beam1, fill)
            fill.color = Color.argb(42, 250, 204, 21)
            val beam2 = Path().apply {
                moveTo(w * 0.78f, h * 0.11f)
                lineTo(w * 0.64f - sweep, horizonY + h * 0.25f)
                lineTo(w * 0.90f - sweep, horizonY + h * 0.25f)
                close()
            }
            canvas.drawPath(beam2, fill)
        }
    }

    private fun drawCloud(canvas: Canvas, cx: Float, cy: Float, r: Float, fill: Paint) {
        canvas.drawCircle(cx, cy, r * 0.55f, fill)
        canvas.drawCircle(cx - r * 0.45f, cy + r * 0.12f, r * 0.4f, fill)
        canvas.drawCircle(cx + r * 0.45f, cy + r * 0.12f, r * 0.42f, fill)
    }

    private fun drawPineTree(canvas: Canvas, x: Float, groundY: Float, h: Float, fill: Paint) {
        fill.color = 0xFF5C3A21.toInt()
        canvas.drawRect(x - h * 0.06f, groundY - h * 0.25f, x + h * 0.06f, groundY, fill)
        fill.color = 0xFF1B5E3A.toInt()
        val p = Path().apply {
            moveTo(x, groundY - h)
            lineTo(x - h * 0.28f, groundY - h * 0.22f)
            lineTo(x + h * 0.28f, groundY - h * 0.22f)
            close()
        }
        canvas.drawPath(p, fill)
    }

    private fun drawLushTree(canvas: Canvas, x: Float, groundY: Float, h: Float, fill: Paint, stroke: Paint) {
        stroke.color = 0xFF0E1726.toInt()
        stroke.strokeWidth = 2.2f
        fill.color = 0xFF6B4226.toInt()
        canvas.drawRect(x - h * 0.07f, groundY - h * 0.45f, x + h * 0.07f, groundY, fill)
        fill.color = 0xFF1F6E43.toInt()
        canvas.drawCircle(x, groundY - h * 0.58f, h * 0.27f, fill)
        fill.color = 0xFF34A867.toInt()
        canvas.drawCircle(x - h * 0.05f, groundY - h * 0.62f, h * 0.19f, fill)
    }

    private fun drawPalmTree(canvas: Canvas, x: Float, groundY: Float, h: Float, fill: Paint, stroke: Paint) {
        stroke.color = 0xFF78350F.toInt()
        stroke.strokeWidth = 8f
        canvas.drawLine(x, groundY, x + h * 0.06f, groundY - h * 0.72f, stroke)
        val topX = x + h * 0.06f
        val topY = groundY - h * 0.72f
        fill.color = 0xFF15803D.toInt()
        for (deg in listOf(-35f, 15f, 165f, 215f)) {
            val rad = deg * PI / 180.0
            val tx = topX + cos(rad).toFloat() * h * 0.34f
            val ty = topY + sin(rad).toFloat() * h * 0.24f
            canvas.drawOval(RectF(minOf(topX, tx), minOf(topY, ty) - 8f, maxOf(topX, tx), maxOf(topY, ty) + 8f), fill)
        }
    }
}
