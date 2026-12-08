package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.PlaceholderAiRepository
import com.example.data.local.ProjectRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches ToonMotion Studio`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("টুনমোশন স্টুডিও", appName)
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
    fun `stock video repository parses pexels pixabay and wikimedia json matching requested quality`() {
        val pexelsArr = org.json.JSONArray("""
            [
              {
                "id": 42,
                "duration": 14,
                "image": "https://images.pexels.com/videos/42/thumb.jpg",
                "video_files": [
                  { "file_type": "video/mp4", "width": 854, "height": 480, "link": "https://videos.pexels.com/42_480.mp4" },
                  { "file_type": "video/mp4", "width": 1920, "height": 1080, "link": "https://videos.pexels.com/42_1080.mp4" }
                ]
              }
            ]
        """.trimIndent())
        val pexelsSd = com.example.engine.StockVideoRepository.parsePexelsJsonArray(
            pexelsArr, com.example.domain.model.RealVideoQuality.SD_480P
        )
        val pexelsFhd = com.example.engine.StockVideoRepository.parsePexelsJsonArray(
            pexelsArr, com.example.domain.model.RealVideoQuality.FHD_1080P
        )
        assertEquals("https://videos.pexels.com/42_480.mp4", pexelsSd.first().downloadUrl)
        assertEquals("https://videos.pexels.com/42_1080.mp4", pexelsFhd.first().downloadUrl)
        assertEquals(com.example.domain.model.StockSource.PEXELS, pexelsFhd.first().source)

        val pixabayHits = org.json.JSONArray("""
            [
              {
                "id": 99,
                "tags": "river, nature, village",
                "duration": 18,
                "videos": {
                  "large": { "url": "https://pixabay.com/99_1080.mp4", "width": 1920, "height": 1080, "thumbnail": "https://pixabay.com/99.jpg" },
                  "medium": { "url": "https://pixabay.com/99_720.mp4", "width": 1280, "height": 720, "thumbnail": "https://pixabay.com/99.jpg" },
                  "small": { "url": "https://pixabay.com/99_480.mp4", "width": 854, "height": 480, "thumbnail": "https://pixabay.com/99.jpg" }
                }
              }
            ]
        """.trimIndent())
        val pixabayHd = com.example.engine.StockVideoRepository.parsePixabayJsonArray(
            pixabayHits, com.example.domain.model.RealVideoQuality.HD_720P
        )
        assertEquals("https://pixabay.com/99_720.mp4", pixabayHd.first().downloadUrl)
        assertEquals("river", pixabayHd.first().title)

        val wmJson = org.json.JSONObject("""
            {
              "query": {
                "pages": {
                  "1001": {
                    "title": "File:Sundarbans_river_boat.webm",
                    "videoinfo": [
                      {
                        "url": "https://upload.wikimedia.org/original_huge.webm",
                        "mime": "video/webm",
                        "width": 3840,
                        "height": 2160,
                        "size": 120000000,
                        "duration": 16.4,
                        "derivatives": [
                          { "src": "https://upload.wikimedia.org/480p.mp4", "type": "video/mp4", "width": 854, "height": 480 },
                          { "src": "https://upload.wikimedia.org/720p.mp4", "type": "video/mp4", "width": 1280, "height": 720 }
                        ]
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent())
        val wmClips = com.example.engine.StockVideoRepository.parseWikimediaVideoResponse(wmJson)
        assertEquals(1, wmClips.size)
        assertEquals("https://upload.wikimedia.org/720p.mp4", wmClips.first().downloadUrl)
        assertEquals(com.example.domain.model.StockSource.WIKIMEDIA_VIDEO, wmClips.first().source)
        assertEquals(false, com.example.engine.StockVideoRepository.hasPexelsKey())
        assertEquals(false, com.example.engine.StockVideoRepository.hasPixabayKey())
    }
}

