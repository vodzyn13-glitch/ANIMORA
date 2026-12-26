package com.example

import android.graphics.Bitmap
import com.example.core.FreeImageEnginePreference
import com.example.core.MediaStorage
import com.example.data.ai.GeminiRestApiException
import com.example.data.ai.PollinationsUrlBuilder
import com.example.data.ai.StoryErrorFormatter
import com.example.data.ai.StoryJsonParser
import com.example.data.model.AspectRatioOption
import com.example.data.model.CharacterSheet
import com.example.data.model.FreeModelRegistry
import com.example.data.model.ImageEngineMode
import com.example.data.model.ImageModelOption
import com.example.data.model.ImageStudioMode
import com.example.data.model.StoryLimits
import com.example.data.model.VeoModelOption
import com.example.data.video.KenBurnsMotion
import com.example.data.video.VideoRenderPlanner
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StoryEngineAndFreeImageTest {

    @Test
    fun storyLimitsMatchRequirements() {
        assertEquals(1, StoryLimits.MIN_SCENES)
        assertEquals(10, StoryLimits.MAX_SCENES)
        assertEquals(9, StoryLimits.DEFAULT_SCENES)
        assertEquals(1, StoryLimits.MIN_MAIN_CHARACTERS)
        assertEquals(10, StoryLimits.MAX_MAIN_CHARACTERS)
        assertEquals(2, StoryLimits.DEFAULT_MAIN_CHARACTERS)
        assertEquals(0, StoryLimits.MIN_SUPPORTING_CHARACTERS)
        assertEquals(10, StoryLimits.MAX_SUPPORTING_CHARACTERS)
        assertEquals(0, StoryLimits.DEFAULT_SUPPORTING_CHARACTERS)
    }

    @Test
    fun parseTenScenesTenMainTenSupportingWithFullProfiles() {
        val mainChars = JSONArray().apply {
            for (i in 1..10) {
                put(
                    JSONObject().apply {
                        put("name", "Utama $i")
                        put("role", "Peran Utama $i")
                        put("physicalDescription", "Tinggi sedang, rambut hitam bergelombang, ciri khas #$i")
                        put("colorPalette", "Ungu tua, emas #$i")
                        put("clothing", "Jaket petualang bernomor $i")
                        put("personality", "Berani dan setia kawan")
                        put("visualPrompt", "3D cartoon hero $i in deep purple jacket with gold scarf")
                        put("voiceTone", "Hangat & tegas")
                    }
                )
            }
        }
        val supportChars = JSONArray().apply {
            for (i in 1..10) {
                put(
                    JSONObject().apply {
                        put("name", "Pendukung $i")
                        put("role", "Sekutu $i")
                        put("physicalDescription", "Ceria, kacamata bulat #$i")
                        put("colorPalette", "Biru cyan, putih")
                        put("clothing", "Rompi kerja #$i")
                        put("personality", "Lucu dan membantu")
                        put("visualPrompt", "Cartoon sidekick $i wearing cyan vest")
                        put("voiceTone", "Ceria")
                    }
                )
            }
        }
        val scenes = JSONArray().apply {
            for (i in 1..10) {
                put(
                    JSONObject().apply {
                        put("sceneNumber", i)
                        put("title", "Babak $i")
                        put("description", "Aksi unik di lokasi $i tanpa pengulangan.")
                        put("charactersPresent", JSONArray().apply {
                            put("Utama $i")
                            put("Pendukung $i")
                        })
                        put("narration", "Narasi Indonesia adegan ke-$i.")
                        put("dialogue", "Utama $i: Ayo lanjut ke tahap berikutnya!")
                        put("imagePrompt", "3D cartoon scene $i featuring Utama $i and Pendukung $i")
                        put("videoPrompt", "Slow dolly in on Utama $i during scene $i")
                        put("durationSeconds", 6)
                    }
                )
            }
        }

        val root = JSONObject().apply {
            put("title", "Ekspedisi Sepuluh Lentera")
            put("topic", "Petualangan Nusantara")
            put("premise", "Sepuluh sahabat mencari sumber cahaya di kepulauan ungu.")
            put("environment", "Hutan bambu bercahaya dan langit senja.")
            put("fullNarration", "Cerita panjang 10 babak.")
            put("dialogueSummary", "Dialog lengkap 10 babak.")
            put("characters", mainChars)
            put("supportingCharacters", supportChars)
            put("scenes", scenes)
        }

        val parsed = StoryJsonParser.parseStoryJson(root.toString())
        val normalized = StoryJsonParser.normalizeStoryCounts(
            base = parsed,
            targetScenes = 10,
            targetMainChars = 10,
            targetSupportingChars = 10
        )

        assertEquals(10, normalized.characters.size)
        assertEquals(10, normalized.supportingCharacters.size)
        assertEquals(10, normalized.scenes.size)

        // Verify separation & profile fields
        assertTrue(normalized.characters.all { it.category == "UTAMA" })
        assertTrue(normalized.supportingCharacters.all { it.category == "PENDUKUNG" })
        assertEquals("Jaket petualang bernomor 10", normalized.characters[9].clothing)
        assertEquals("Ungu tua, emas #10", normalized.characters[9].colorPalette)
        assertEquals("Rompi kerja #10", normalized.supportingCharacters[9].clothing)

        // Verify scene numbering & fields
        assertEquals(1L, normalized.scenes.first().sceneNumber)
        assertEquals(10L, normalized.scenes.last().sceneNumber)
        assertEquals(listOf("Utama 10", "Pendukung 10"), normalized.scenes.last().charactersPresent)
        assertTrue(normalized.scenes.last().description.isNotBlank())

        // Verify consistency lock block contains main & supporting character designs
        val lock = StoryJsonParser.buildCharacterConsistencyBlock(
            normalized.characters,
            normalized.supportingCharacters
        )
        assertTrue(lock.contains("Utama 10"))
        assertTrue(lock.contains("Pendukung 10"))
        assertTrue(lock.contains("Ungu tua, emas #10"))

        // Verify normalizeStoryCounts automatically embeds character visual lock prompt into scene imagePrompt
        assertTrue(normalized.scenes.last().imagePrompt.contains("3D cartoon hero 10 in deep purple jacket"))
        assertTrue(normalized.scenes.last().imagePrompt.contains("Cartoon sidekick 10 wearing cyan vest"))
    }

    @Test
    fun mergeCharacterVisualLockIsConsistentAndIdempotent() {
        val main = CharacterSheet(
            name = "Bima",
            category = "UTAMA",
            visualPrompt = "3D cartoon boy Bima wearing indigo hoodie and glowing amber scarf"
        )
        val support = CharacterSheet(
            name = "Kiki",
            category = "PENDUKUNG",
            visualPrompt = "Small white robotic cat Kiki with round violet visor"
        )
        val absent = CharacterSheet(
            name = "Raka",
            category = "PENDUKUNG",
            visualPrompt = "Tall wizard Raka holding a jade staff"
        )
        val allChars = listOf(main, support, absent)

        val basePrompt = "Warm sunset over bamboo bridge, cinematic depth of field"
        val mergedOnce = StoryJsonParser.mergeCharacterVisualLock(
            baseImagePrompt = basePrompt,
            charactersPresent = listOf("Bima", "Kiki"),
            allCharacters = allChars
        )
        assertTrue(mergedOnce.contains("Bima: 3D cartoon boy Bima wearing indigo hoodie"))
        assertTrue(mergedOnce.contains("Kiki: Small white robotic cat Kiki with round violet visor"))
        assertFalse(mergedOnce.contains("Raka"))

        // Calling again should not duplicate the already-present character lock text
        val mergedTwice = StoryJsonParser.mergeCharacterVisualLock(
            baseImagePrompt = mergedOnce,
            charactersPresent = listOf("Bima", "Kiki"),
            allCharacters = allChars
        )
        assertEquals(mergedOnce, mergedTwice)
    }

    @Test
    fun pollinationsUrlBuilderRespectsAspectRatiosAndNoLogo() {
        assertEquals(720 to 1280, PollinationsUrlBuilder.dimensionsFor(AspectRatioOption.RATIO_9_16))
        assertEquals(1280 to 720, PollinationsUrlBuilder.dimensionsFor(AspectRatioOption.RATIO_16_9))
        assertEquals(1024 to 1024, PollinationsUrlBuilder.dimensionsFor(AspectRatioOption.RATIO_1_1))

        val portraitUrl = PollinationsUrlBuilder.buildUrl(
            prompt = "3D cartoon adventure in purple forest",
            aspectRatio = AspectRatioOption.RATIO_9_16,
            seed = 42
        )
        assertTrue(portraitUrl.startsWith("https://image.pollinations.ai/prompt/"))
        assertTrue(portraitUrl.contains("width=720"))
        assertTrue(portraitUrl.contains("height=1280"))
        assertTrue(portraitUrl.contains("nologo=true"))
        assertTrue(portraitUrl.contains("seed=43"))

        val squareUrl = PollinationsUrlBuilder.buildUrl(
            prompt = "Cute cartoon dragon",
            aspectRatio = AspectRatioOption.RATIO_1_1,
            seed = 10
        )
        assertTrue(squareUrl.contains("width=1024&height=1024"))
    }

    @Test
    fun videoRenderPlannerDimensionsAndMotionMapping() {
        assertEquals(720 to 1280, VideoRenderPlanner.outputDimensions(AspectRatioOption.RATIO_9_16))
        assertEquals(1280 to 720, VideoRenderPlanner.outputDimensions(AspectRatioOption.RATIO_16_9))
        assertEquals(720 to 720, VideoRenderPlanner.outputDimensions(AspectRatioOption.RATIO_1_1))

        assertEquals(KenBurnsMotion.PAN_LEFT, VideoRenderPlanner.pickMotion("Slow pan left across valley", 0))
        assertEquals(KenBurnsMotion.PAN_RIGHT, VideoRenderPlanner.pickMotion("Kamera geser kanan perlahan", 1))
        assertEquals(KenBurnsMotion.ZOOM_OUT, VideoRenderPlanner.pickMotion("Dramatic zoom out reveal", 2))
        assertEquals(KenBurnsMotion.ZOOM_IN, VideoRenderPlanner.pickMotion("Gentle push in on hero face", 3))
        assertEquals(KenBurnsMotion.ZOOM_IN, VideoRenderPlanner.pickMotion("Static wide shot", 0))
        assertEquals(KenBurnsMotion.ZOOM_OUT, VideoRenderPlanner.pickMotion("Static wide shot", 1))

        assertEquals(listOf(4, 6, 8), VideoRenderPlanner.ALLOWED_SCENE_DURATIONS_SEC)
        assertEquals(4, VideoRenderPlanner.normalizeSceneDuration(2))
        assertEquals(4, VideoRenderPlanner.normalizeSceneDuration(4))
        assertEquals(6, VideoRenderPlanner.normalizeSceneDuration(6))
        assertEquals(8, VideoRenderPlanner.normalizeSceneDuration(8))
        assertEquals(8, VideoRenderPlanner.normalizeSceneDuration(12))
        assertEquals(54, VideoRenderPlanner.estimateTotalDurationSeconds(9, 6))
        assertEquals(40, VideoRenderPlanner.estimateTotalDurationSeconds(10, 4))
    }

    @Test
    fun freeModelRegistryAndEngineFlagsAreAccurate() {
        assertTrue(FreeModelRegistry.isFreeImageModel(FreeModelRegistry.GEMINI_FREE_IMAGE))
        assertTrue(FreeModelRegistry.isFreeImageModel(FreeModelRegistry.GEMINI_FREE_IMAGE_FALLBACK))
        assertTrue(FreeModelRegistry.isFreeImageModel(FreeModelRegistry.POLLINATIONS_FREE))
        assertTrue(FreeModelRegistry.isFreeImageModel(FreeModelRegistry.LOCAL_IMPORT_FREE))
        assertFalse(FreeModelRegistry.isFreeImageModel(ImageModelOption.IMAGEN_3.modelId))

        assertEquals("GEMINI FREE", FreeModelRegistry.imageEngineBadge(FreeModelRegistry.GEMINI_FREE_IMAGE))
        assertEquals("POLLINATIONS FREE", FreeModelRegistry.imageEngineBadge(FreeModelRegistry.POLLINATIONS_FREE))
        assertEquals("IMPOR GRATIS", FreeModelRegistry.imageEngineBadge(FreeModelRegistry.LOCAL_IMPORT_FREE))
        assertEquals("PRO / PAID", FreeModelRegistry.imageEngineBadge(ImageModelOption.IMAGEN_3.modelId))

        assertTrue(FreeModelRegistry.isFreeLocalVideo(FreeModelRegistry.LOCAL_VIDEO_FREE))
        assertFalse(FreeModelRegistry.isFreeLocalVideo(VeoModelOption.VEO_2_0.modelId))
        assertTrue(ImageEngineMode.GEMINI_FREE.isFree)
        assertTrue(ImageEngineMode.POLLINATIONS_FREE.isFree)
        assertTrue(ImageEngineMode.FREE_IMPORT.isFree)
        assertFalse(ImageEngineMode.PREMIUM_NANO_BANANA.isFree)
        assertEquals("GEMINI_FREE", FreeImageEnginePreference.GEMINI_FREE.name)
    }

    @Test
    fun freeImageModeCropRespectsAspectRatios() {
        assertEquals(ImageEngineMode.FREE_IMPORT.name, "FREE_IMPORT")
        assertEquals(ImageStudioMode.FREE_IMPORT.name, "FREE_IMPORT")

        val source = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)
        val portrait = MediaStorage.cropBitmapToAspectRatio(source, AspectRatioOption.RATIO_9_16.floatRatio)
        val landscape = MediaStorage.cropBitmapToAspectRatio(source, AspectRatioOption.RATIO_16_9.floatRatio)

        assertTrue(portrait.width < portrait.height)
        assertTrue(landscape.width > landscape.height)
    }

    @Test
    fun storyErrorFormatterExposesTechnicalDetailsAndHttpBody() {
        val restErr = GeminiRestApiException(
            model = "gemini-2.5-flash",
            httpCode = 403,
            responseBody = """{"error":{"message":"API key not valid. Please pass a valid API key."}}""",
            message = "HTTP 403 (gemini-2.5-flash): API key not valid."
        )
        val formattedRest = StoryErrorFormatter.format(restErr, "Gemini REST BYO Key")
        assertTrue(formattedRest.contains("HTTP 403"))
        assertTrue(formattedRest.contains("gemini-2.5-flash"))
        assertTrue(formattedRest.contains("API key not valid"))
        assertTrue(formattedRest.contains("[Gemini REST BYO Key]"))

        val rootCause = IllegalStateException("AppCheck token rejected (403)")
        val opaqueErr = RuntimeException("Something unexpected happened.", rootCause)
        val formattedOpaque = StoryErrorFormatter.format(opaqueErr, "Built-in Free Engine")
        assertTrue(formattedOpaque.contains("RuntimeException"))
        assertTrue(formattedOpaque.contains("AppCheck token rejected (403)"))
        assertTrue(formattedOpaque.contains("aistudio.google.com"))
    }
}
