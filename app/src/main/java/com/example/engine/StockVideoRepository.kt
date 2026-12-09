package com.example.engine

import android.util.Log
import com.example.BuildConfig
import com.example.domain.model.ExportAspectRatio
import com.example.domain.model.RealVideoQuality
import com.example.domain.model.StockMediaClip
import com.example.domain.model.StockSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Queries real free stock video sources online:
 *  1. Pexels Videos API (when PEXELS_API_KEY is provided via AI Studio Secrets)
 *  2. Pixabay Videos API (when PIXABAY_API_KEY is provided via AI Studio Secrets)
 *  3. Wikimedia Commons open Video & CC0 Image API (zero API key required)
 *  4. Internet Archive public-domain MP4 video catalog (zero API key required)
 */
object StockVideoRepository {

    private const val TAG = "StockVideoRepository"

    private val client = OkHttpClient.Builder()
        .connectTimeout(18, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun hasPexelsKey(): Boolean {
        val k = BuildConfig.PEXELS_API_KEY
        return k.isNotBlank() && k != "PEXELS_API_KEY_PLACEHOLDER"
    }

    fun hasPixabayKey(): Boolean {
        val k = BuildConfig.PIXABAY_API_KEY
        return k.isNotBlank() && k != "PIXABAY_API_KEY_PLACEHOLDER"
    }

    suspend fun searchStockMediaForScene(
        primaryQuery: String,
        fallbackQueries: List<String>,
        quality: RealVideoQuality,
        aspectRatio: ExportAspectRatio
    ): List<StockMediaClip> = withContext(Dispatchers.IO) {
        val queriesToTry = (listOf(primaryQuery) + fallbackQueries).distinct()
        val collected = mutableListOf<StockMediaClip>()

        for (q in queriesToTry) {
            if (collected.size >= 5) break

            if (hasPexelsKey()) {
                collected += runCatching { searchPexelsVideos(q, quality, aspectRatio) }
                    .onFailure { Log.w(TAG, "Pexels search failed: ${it.message}") }
                    .getOrDefault(emptyList())
            }
            if (hasPixabayKey() && collected.size < 5) {
                collected += runCatching { searchPixabayVideos(q, quality) }
                    .onFailure { Log.w(TAG, "Pixabay search failed: ${it.message}") }
                    .getOrDefault(emptyList())
            }
            if (collected.size < 4) {
                collected += runCatching { searchWikimediaCommonsVideos(q) }
                    .onFailure { Log.w(TAG, "Wikimedia video search failed: ${it.message}") }
                    .getOrDefault(emptyList())
            }
            if (collected.size < 3) {
                collected += runCatching { searchInternetArchiveVideos(q) }
                    .onFailure { Log.w(TAG, "Archive.org search failed: ${it.message}") }
                    .getOrDefault(emptyList())
            }
        }

        // High-res CC0 Wikimedia photo fallback ONLY if zero playable videos matched across sources
        if (collected.isEmpty()) {
            for (q in queriesToTry) {
                val imgs = runCatching { searchWikimediaCommonsImages(q) }.getOrDefault(emptyList())
                if (imgs.isNotEmpty()) {
                    collected += imgs
                    break
                }
            }
        }

        collected.distinctBy { it.downloadUrl }
    }

    private fun searchPexelsVideos(
        query: String,
        quality: RealVideoQuality,
        aspectRatio: ExportAspectRatio
    ): List<StockMediaClip> {
        val orient = when (aspectRatio) {
            ExportAspectRatio.LANDSCAPE_16_9, ExportAspectRatio.CINEMA_4_3 -> "landscape"
            ExportAspectRatio.PORTRAIT_9_16 -> "portrait"
            ExportAspectRatio.SQUARE_1_1 -> "square"
        }
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.pexels.com/videos/search?query=$encoded&per_page=6&orientation=$orient"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", BuildConfig.PEXELS_API_KEY)
            .header("User-Agent", "ToonMotionStudio/1.0")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val json = JSONObject(body)
            val arr = json.optJSONArray("videos") ?: return emptyList()
            return parsePexelsJsonArray(arr, quality)
        }
    }

    internal fun parsePexelsJsonArray(arr: JSONArray, quality: RealVideoQuality): List<StockMediaClip> {
        val out = mutableListOf<StockMediaClip>()
        val targetH = quality.shortSide
        for (i in 0 until arr.length()) {
            val v = arr.optJSONObject(i) ?: continue
            val files = v.optJSONArray("video_files") ?: continue
            var bestUrl: String? = null
            var bestW = 1280
            var bestH = 720
            var bestScore = Int.MAX_VALUE
            for (fIdx in 0 until files.length()) {
                val f = files.optJSONObject(fIdx) ?: continue
                val mime = f.optString("file_type")
                val link = f.optString("link")
                val w = f.optInt("width", 0)
                val h = f.optInt("height", 0)
                if (!mime.contains("mp4", true) || link.isBlank() || w <= 0 || h <= 0) continue
                val shortDim = minOf(w, h)
                if (shortDim > 1440) continue
                val dist = kotlin.math.abs(shortDim - targetH)
                if (dist < bestScore) {
                    bestScore = dist
                    bestUrl = link
                    bestW = w
                    bestH = h
                }
            }
            if (bestUrl != null) {
                out += StockMediaClip(
                    id = "pexels_${v.optInt("id")}",
                    source = StockSource.PEXELS,
                    title = "Pexels Clip #${v.optInt("id")}",
                    downloadUrl = bestUrl,
                    thumbnailUrl = v.optString("image").takeIf { it.isNotBlank() },
                    width = bestW,
                    height = bestH,
                    durationSec = v.optInt("duration", 12).coerceAtLeast(3),
                    isImage = false
                )
            }
        }
        return out
    }

    private fun searchPixabayVideos(query: String, quality: RealVideoQuality): List<StockMediaClip> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://pixabay.com/api/videos/?key=${BuildConfig.PIXABAY_API_KEY}&q=$encoded&per_page=6"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ToonMotionStudio/1.0")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val json = JSONObject(body)
            val hits = json.optJSONArray("hits") ?: return emptyList()
            return parsePixabayJsonArray(hits, quality)
        }
    }

    internal fun parsePixabayJsonArray(hits: JSONArray, quality: RealVideoQuality): List<StockMediaClip> {
        val out = mutableListOf<StockMediaClip>()
        for (i in 0 until hits.length()) {
            val h = hits.optJSONObject(i) ?: continue
            val videos = h.optJSONObject("videos") ?: continue
            val tier = when (quality) {
                RealVideoQuality.FHD_1080P -> videos.optJSONObject("large") ?: videos.optJSONObject("medium")
                RealVideoQuality.HD_720P -> videos.optJSONObject("medium") ?: videos.optJSONObject("small")
                RealVideoQuality.SD_480P -> videos.optJSONObject("small") ?: videos.optJSONObject("medium")
            } ?: continue
            val videoUrl = tier.optString("url")
            if (videoUrl.isBlank()) continue
            out += StockMediaClip(
                id = "pixabay_${h.optInt("id")}",
                source = StockSource.PIXABAY,
                title = h.optString("tags").substringBefore(",").ifBlank { "Pixabay Video" },
                downloadUrl = videoUrl,
                thumbnailUrl = tier.optString("thumbnail").takeIf { it.isNotBlank() },
                width = tier.optInt("width", 1280),
                height = tier.optInt("height", 720),
                durationSec = h.optInt("duration", 12).coerceAtLeast(3),
                isImage = false
            )
        }
        return out
    }

    private fun searchWikimediaCommonsVideos(query: String): List<StockMediaClip> {
        val encoded = URLEncoder.encode("filetype:video $query", "UTF-8")
        val url =
            "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6&gsrsearch=$encoded&gsrlimit=8&prop=videoinfo&viprop=url|size|mime|derivatives&format=json"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ToonMotionStudio/1.0 (https://example.com)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            return parseWikimediaVideoResponse(JSONObject(body))
        }
    }

    internal fun parseWikimediaVideoResponse(root: JSONObject): List<StockMediaClip> {
        val pages = root.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val out = mutableListOf<StockMediaClip>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val pageKey = keys.next()
            val page = pages.optJSONObject(pageKey) ?: continue
            val title = page.optString("title").removePrefix("File:")
            val viArr = page.optJSONArray("videoinfo") ?: continue
            val vi = viArr.optJSONObject(0) ?: continue
            val origMime = vi.optString("mime")
            val origUrl = vi.optString("url")
            val origSize = vi.optLong("size", 0L)
            val dur = vi.optDouble("duration", 10.0).toInt().coerceIn(3, 180)
            var chosenUrl = origUrl
            var chosenW = vi.optInt("width", 1280)
            var chosenH = vi.optInt("height", 720)

            // Prefer <=720p/1080p MP4/WebM derivative if original file is very large
            val derivatives = vi.optJSONArray("derivatives")
            if (derivatives != null) {
                var bestDerivScore = Int.MIN_VALUE
                for (dIdx in 0 until derivatives.length()) {
                    val d = derivatives.optJSONObject(dIdx) ?: continue
                    val src = d.optString("src")
                    val type = d.optString("type")
                    val dw = d.optInt("width", 0)
                    val dh = d.optInt("height", 0)
                    if (src.isBlank() || dw <= 0 || dh <= 0) continue
                    if (!type.contains("mp4", true) && !type.contains("webm", true)) continue
                    if (minOf(dw, dh) > 1080) continue
                    val mp4Bonus = if (type.contains("mp4", true)) 10_000 else 0
                    val resScore = mp4Bonus + minOf(dw, dh)
                    if (resScore > bestDerivScore) {
                        bestDerivScore = resScore
                        chosenUrl = src
                        chosenW = dw
                        chosenH = dh
                    }
                }
            }
            if (chosenUrl.isBlank() || origSize > 90_000_000L && chosenUrl == origUrl) continue
            if (!origMime.contains("video", true) && !chosenUrl.endsWith(".mp4", true) && !chosenUrl.endsWith(".webm", true)) continue
            out += StockMediaClip(
                id = "wm_$pageKey",
                source = StockSource.WIKIMEDIA_VIDEO,
                title = title.substringBeforeLast(".").take(40),
                downloadUrl = chosenUrl,
                width = chosenW,
                height = chosenH,
                durationSec = dur,
                isImage = false
            )
        }
        return out
    }

    private fun searchWikimediaCommonsImages(query: String): List<StockMediaClip> {
        val encoded = URLEncoder.encode("filetype:bitmap $query", "UTF-8")
        val url =
            "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrnamespace=6&gsrsearch=$encoded&gsrlimit=6&prop=imageinfo&iiprop=url|size|mime&iiurlwidth=1280&format=json"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ToonMotionStudio/1.0 (https://example.com)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
            val out = mutableListOf<StockMediaClip>()
            val keys = pages.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val page = pages.optJSONObject(k) ?: continue
                val ii = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val mime = ii.optString("mime")
                if (!mime.contains("jpeg", true) && !mime.contains("png", true)) continue
                val imgUrl = ii.optString("thumburl").ifBlank { ii.optString("url") }
                if (imgUrl.isBlank()) continue
                out += StockMediaClip(
                    id = "wmimg_$k",
                    source = StockSource.WIKIMEDIA_IMAGE,
                    title = page.optString("title").removePrefix("File:").substringBeforeLast(".").take(40),
                    downloadUrl = imgUrl,
                    thumbnailUrl = imgUrl,
                    width = ii.optInt("thumbwidth", 1280),
                    height = ii.optInt("thumbheight", 720),
                    durationSec = 8,
                    isImage = true
                )
            }
            return out
        }
    }

    private fun searchInternetArchiveVideos(query: String): List<StockMediaClip> {
        val encodedQ = URLEncoder.encode("mediatype:movies AND ($query)", "UTF-8")
        val searchUrl =
            "https://archive.org/advancedsearch.php?q=$encodedQ&fl[]=identifier&fl[]=title&sort[]=downloads+desc&rows=5&output=json"
        val req = Request.Builder()
            .url(searchUrl)
            .header("User-Agent", "ToonMotionStudio/1.0")
            .build()
        val docs = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val json = JSONObject(resp.body?.string() ?: return emptyList())
            json.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
        }
        val out = mutableListOf<StockMediaClip>()
        for (i in 0 until minOf(docs.length(), 3)) {
            val doc = docs.optJSONObject(i) ?: continue
            val id = doc.optString("identifier")
            val title = doc.optString("title").ifBlank { id }
            if (id.isBlank()) continue
            val metaReq = Request.Builder()
                .url("https://archive.org/metadata/$id/files")
                .header("User-Agent", "ToonMotionStudio/1.0")
                .build()
            client.newCall(metaReq).execute().use { metaResp ->
                if (!metaResp.isSuccessful) return@use
                val files = JSONObject(metaResp.body?.string() ?: return@use).optJSONArray("result") ?: return@use
                for (fIdx in 0 until files.length()) {
                    val f = files.optJSONObject(fIdx) ?: continue
                    val name = f.optString("name")
                    val format = f.optString("format")
                    val sizeBytes = f.optString("size").toLongOrNull() ?: 0L
                    if (!name.endsWith(".mp4", true) && !format.contains("MPEG4", true)) continue
                    if (sizeBytes !in 150_000L..65_000_000L) continue
                    val encodedFile = name.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                    out += StockMediaClip(
                        id = "ia_$id",
                        source = StockSource.ARCHIVE_ORG,
                        title = title.take(40),
                        downloadUrl = "https://archive.org/download/$id/$encodedFile",
                        width = f.optString("width").toIntOrNull() ?: 1280,
                        height = f.optString("height").toIntOrNull() ?: 720,
                        durationSec = f.optString("length").toDoubleOrNull()?.toInt()?.coerceIn(4, 180) ?: 15,
                        isImage = false
                    )
                    break
                }
            }
        }
        return out
    }

    suspend fun downloadClipToCache(
        clip: StockMediaClip,
        cacheDir: File
    ): File? = withContext(Dispatchers.IO) {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val ext = when {
            clip.isImage && clip.downloadUrl.endsWith(".png", true) -> "png"
            clip.isImage -> "jpg"
            clip.downloadUrl.contains(".webm", true) -> "webm"
            else -> "mp4"
        }
        val safeId = clip.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val destFile = File(cacheDir, "${safeId}.$ext")
        if (destFile.exists() && destFile.length() > 16_384L) {
            return@withContext destFile
        }
        runCatching {
            val req = Request.Builder()
                .url(clip.downloadUrl)
                .header("User-Agent", "ToonMotionStudio/1.0 (https://example.com)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("text/html") || contentType.contains("application/json")) {
                    return@withContext null
                }
                val body = resp.body ?: return@withContext null
                val temp = File(cacheDir, "${safeId}.tmp")
                body.byteStream().use { input ->
                    temp.outputStream().use { out -> input.copyTo(out) }
                }
                if (temp.length() > 8_192L) {
                    if (destFile.exists()) destFile.delete()
                    temp.renameTo(destFile)
                    destFile
                } else {
                    temp.delete()
                    null
                }
            }
        }.onFailure {
            Log.w(TAG, "Download failed for ${clip.downloadUrl}: ${it.message}")
        }.getOrNull()
    }
}
