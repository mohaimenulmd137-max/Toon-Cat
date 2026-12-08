package com.example.domain.model

import com.example.engine.ExportResult

enum class StockSource(val label: String) {
    PEXELS("Pexels HD"),
    PIXABAY("Pixabay HD"),
    WIKIMEDIA_VIDEO("Wikimedia ফ্রি ভিডিও"),
    ARCHIVE_ORG("Archive ফ্রি ভিডিও"),
    WIKIMEDIA_IMAGE("Wikimedia ফ্রি ছবি")
}

enum class RealVideoQuality(val label: String, val shortSide: Int, val longSide: Int) {
    SD_480P("৪৮০p (দ্রুত)", 480, 854),
    HD_720P("৭২০p HD", 720, 1280),
    FHD_1080P("১০৮০p Full HD", 1080, 1920);

    fun dimensionsFor(aspectRatio: ExportAspectRatio): Pair<Int, Int> = when (aspectRatio) {
        ExportAspectRatio.LANDSCAPE_16_9 -> longSide to shortSide
        ExportAspectRatio.PORTRAIT_9_16 -> shortSide to longSide
        ExportAspectRatio.SQUARE_1_1 -> shortSide to shortSide
        ExportAspectRatio.CINEMA_4_3 -> ((shortSide * 4f / 3f).toInt() and 0xFFFE) to shortSide
    }
}

enum class RealVideoMusicMood(val label: String, val assetId: String?) {
    AMBIENT("ডকুমেন্টারি আবহ", "music_ambient"),
    EMOTIONAL("ইমোশনাল আবহ", "music_emotional"),
    SUSPENSE("রহস্য ও ড্রামা", "music_suspense"),
    HAPPY("প্রফুল্ল ট্রাভেল", "music_happy"),
    NONE("মিউজিক ছাড়া", null)
}

data class StockMediaClip(
    val id: String,
    val source: StockSource,
    val title: String,
    val downloadUrl: String,
    val thumbnailUrl: String? = null,
    val width: Int = 1280,
    val height: Int = 720,
    val durationSec: Int = 10,
    val isImage: Boolean = false
)

data class PlannedRealScene(
    val index: Int,
    val title: String,
    val description: String,
    val searchQueryEn: String,
    val fallbackQueriesEn: List<String> = emptyList(),
    val targetDurationMs: Long = 10_000L,
    val candidates: List<StockMediaClip> = emptyList(),
    val selectedIndex: Int = 0
) {
    val selectedClip: StockMediaClip?
        get() = candidates.getOrNull(selectedIndex) ?: candidates.firstOrNull()
}

sealed interface RealVideoBuildState {
    data object Idle : RealVideoBuildState
    data class Searching(val progress: Float, val status: String) : RealVideoBuildState
    data class ReadyToStitch(val scenes: List<PlannedRealScene>, val infoText: String) : RealVideoBuildState
    data class Assembling(
        val progress: Float,
        val status: String,
        val scenes: List<PlannedRealScene>
    ) : RealVideoBuildState

    data class Completed(
        val scenes: List<PlannedRealScene>,
        val result: ExportResult
    ) : RealVideoBuildState

    data class Error(
        val message: String,
        val scenes: List<PlannedRealScene> = emptyList()
    ) : RealVideoBuildState
}
