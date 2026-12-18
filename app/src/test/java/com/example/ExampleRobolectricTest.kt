package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.KeyCipher
import com.example.data.local.MessageEntity
import com.example.data.local.SecurePreferences
import com.example.data.model.AiEngine
import com.example.data.remote.GeminiStreamingClient
import com.example.data.remote.OpenAiCompatibleStreamingClient
import com.example.data.update.UpdateIntegrity
import com.example.data.model.LanguageDialect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `update checksum accepts only exact SHA-256 content match`() {
        val apk = File.createTempFile("update-integrity", ".apk")
        try {
            apk.writeText("abc")
            assertTrue(
                UpdateIntegrity.matchesSha256(
                    apk,
                    "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
                )
            )
            assertFalse(UpdateIntegrity.matchesSha256(apk, "0".repeat(64)))
            assertFalse(UpdateIntegrity.matchesSha256(apk, "not-a-checksum"))
        } finally {
            apk.delete()
        }
    }

    @Test
    fun `read string and drawables from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("MIDO AI", appName)

        assertTrue(context.resources.getDrawable(R.drawable.char_gemini_happy, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_gemini_idle, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_groq_happy, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_groq_talking, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_openrouter_happy, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_openrouter_error, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_nemotron_idle, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_eyes_front, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_eyes_blink, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_mouth_talk_open, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_hands_wave_a, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_hands_wave_gemini, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_hands_wave_groq, null) != null)
        assertTrue(context.resources.getDrawable(R.drawable.char_hands_wave_openrouter, null) != null)
    }

    @Test
    fun `secure preferences stores encrypted keys for all 3 engines and stage size`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeCipher = object : KeyCipher {
            override fun encrypt(plainText: String): String = "ENC:${plainText.reversed()}"
            override fun decrypt(cipherText: String): String = cipherText.removePrefix("ENC:").reversed()
            override fun deleteKey() {}
        }
        val prefs = SecurePreferences(context, fakeCipher)

        // Default stage ratio is 50%
        assertEquals(0.50f, prefs.stageSizeRatio.value, 0.01f)
        prefs.setStageSizeRatio(0.40f)
        assertEquals(0.40f, prefs.stageSizeRatio.value, 0.01f)

        // Gemini key
        val geminiKey = "AIzaSyGeminiKey123"
        prefs.saveApiKey(AiEngine.GEMINI, geminiKey)
        assertTrue(prefs.hasKeyForEngine(AiEngine.GEMINI))
        assertEquals(geminiKey, prefs.getApiKey(AiEngine.GEMINI))

        // Groq key
        val groqKey = "gsk_GroqSecretKey456"
        prefs.saveApiKey(AiEngine.GROQ, groqKey)
        assertTrue(prefs.hasKeyForEngine(AiEngine.GROQ))
        assertEquals(groqKey, prefs.getApiKey(AiEngine.GROQ))

        // OpenRouter key
        val openRouterKey = "sk-or-v1-OpenRouter789"
        prefs.saveApiKey(AiEngine.OPENROUTER, openRouterKey)
        assertTrue(prefs.hasKeyForEngine(AiEngine.OPENROUTER))
        assertEquals(openRouterKey, prefs.getApiKey(AiEngine.OPENROUTER))
        assertTrue(prefs.hasKeyForEngine(AiEngine.NVIDIA_NEMOTRON))
        assertEquals(openRouterKey, prefs.getApiKey(AiEngine.NVIDIA_NEMOTRON))
        assertEquals(
            "nvidia/nemotron-3-ultra-550b-a55b:free",
            prefs.getModelForEngine(AiEngine.NVIDIA_NEMOTRON)
        )

        // Verify plain text is not stored in raw shared prefs
        val rawStored = context.getSharedPreferences("mido_secure_prefs", Context.MODE_PRIVATE)
            .getString("enc_key_gemini", null)
        assertNotEquals(geminiKey, rawStored)

        // Test clear
        prefs.clearApiKey(AiEngine.GEMINI)
        assertFalse(prefs.hasKeyForEngine(AiEngine.GEMINI))
        assertNull(prefs.getApiKey(AiEngine.GEMINI))
        assertTrue(prefs.hasKeyForEngine(AiEngine.GROQ))
    }

    @Test
    fun `retired saved models migrate to live defaults`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = context.getSharedPreferences("mido_settings_prefs", Context.MODE_PRIVATE)
        settings.edit()
            .clear()
            .putString("model_gemini", "gemini-2.5-flash")
            .putString("model_groq", "llama-3.3-70b-versatile")
            .putString("model_openrouter", "meta-llama/llama-3.3-70b-instruct:free")
            .commit()
        val fakeCipher = object : KeyCipher {
            override fun encrypt(plainText: String): String = plainText
            override fun decrypt(cipherText: String): String = cipherText
            override fun deleteKey() {}
        }

        val prefs = SecurePreferences(context, fakeCipher)

        assertEquals("gemini-3.5-flash-lite", prefs.getModelForEngine(AiEngine.GEMINI))
        assertEquals("openai/gpt-oss-120b", prefs.getModelForEngine(AiEngine.GROQ))
        assertEquals("openrouter/free", prefs.getModelForEngine(AiEngine.OPENROUTER))
        assertEquals(
            "openrouter/free",
            settings.getString("model_openrouter", null)
        )
    }

    @Test
    fun `gemini merges consecutive roles and labels other group engines`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val history = listOf(
            MessageEntity(
                conversationId = 1,
                role = "user",
                content = "Question",
                engine = AiEngine.GROUP.id
            ),
            MessageEntity(
                conversationId = 1,
                role = "model",
                content = "Groq response",
                engine = AiEngine.GROQ.id
            ),
            MessageEntity(
                conversationId = 1,
                role = "model",
                content = "OpenRouter response",
                engine = AiEngine.OPENROUTER.id
            ),
            MessageEntity(
                conversationId = 1,
                role = "model",
                content = "Gemini response",
                engine = AiEngine.GEMINI.id
            )
        )

        val request = GeminiStreamingClient(context).buildRequestJson("system", history, 0.3f)
        val contents = request.getJSONArray("contents")
        assertEquals(2, contents.length())
        assertEquals("user", contents.getJSONObject(0).getString("role"))
        assertEquals("model", contents.getJSONObject(1).getString("role"))
        val firstParts = contents.getJSONObject(0).getJSONArray("parts")
        assertEquals(3, firstParts.length())
        assertEquals("[Groq]: Groq response", firstParts.getJSONObject(1).getString("text"))
        assertEquals("[OpenRouter]: OpenRouter response", firstParts.getJSONObject(2).getString("text"))
        assertEquals(0.3, request.getJSONObject("generationConfig").getDouble("temperature"), 0.001)
    }

    @Test
    fun `openai group history labels other engines and sends configured temperature`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val history = listOf(
            MessageEntity( conversationId = 1, role = "user", content = "Question", engine = AiEngine.GROUP.id),
            MessageEntity(conversationId = 1, role = "model", content = "Groq response", engine = AiEngine.GROQ.id),
            MessageEntity(conversationId = 1, role = "model", content = "Gemini response", engine = AiEngine.GEMINI.id),
            MessageEntity(conversationId = 1, role = "model", content = "OpenRouter response", engine = AiEngine.OPENROUTER.id),
            MessageEntity(conversationId = 1, role = "model", content = "null", engine = AiEngine.GROQ.id)
        )

        val request = OpenAiCompatibleStreamingClient(context)
            .buildRequestJson(AiEngine.GROQ.defaultModel, "system", history, 0.4f, AiEngine.GROQ)
        val messages = request.getJSONArray("messages")
        assertEquals(4, messages.length())
        assertEquals("assistant", messages.getJSONObject(2).getString("role"))
        assertEquals("user", messages.getJSONObject(3).getString("role"))
        assertTrue(messages.getJSONObject(3).getString("content").contains("[Gemini]: Gemini response"))
        assertFalse(messages.toString().contains("\"null\""))
        assertEquals(0.4, request.getDouble("temperature"), 0.001)
    }

    @Test
    fun `temperature setting persists and is clamped to provider range`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("mido_settings_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val prefs = SecurePreferences(context, object : KeyCipher {
            override fun encrypt(plainText: String): String = plainText
            override fun decrypt(cipherText: String): String = cipherText
            override fun deleteKey() {}
        })

        prefs.setTemperature(1.6f)
        assertEquals(1.6f, prefs.temperature.value, 0.001f)
        assertEquals(
            1.6f,
            SecurePreferences(context, object : KeyCipher {
                override fun encrypt(plainText: String): String = plainText
                override fun decrypt(cipherText: String): String = cipherText
                override fun deleteKey() {}
            }).temperature.value,
            0.001f
        )
        prefs.setTemperature(5f)
        assertEquals(2f, prefs.temperature.value, 0.001f)
        prefs.setTemperature(Float.NaN)
        assertEquals(0.7f, prefs.temperature.value, 0.001f)

        prefs.setLanguageDialect(LanguageDialect.WHITE_DIALECT)
        prefs.setCharacterAnimationEnabled(false)
        prefs.setReduceMotionSetting(true)
        assertEquals(LanguageDialect.WHITE_DIALECT, prefs.languageDialect.value)
        assertFalse(prefs.characterAnimationEnabled.value)
        assertTrue(prefs.reduceMotionSetting.value)
    }

    @Test
    fun `all provider requests include clamped temperature`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val history = emptyList<MessageEntity>()
        val openAi = OpenAiCompatibleStreamingClient(context)
        for (engine in listOf(AiEngine.GROQ, AiEngine.OPENROUTER, AiEngine.NVIDIA_NEMOTRON)) {
            val chatRequest = openAi.buildRequestJson(
                modelId = engine.defaultModel,
                systemPrompt = "system",
                history = history,
                temperature = 1.4f,
                engine = engine
            )
            val testRequest = openAi.buildConnectionTestRequestJson(
                engine.defaultModel,
                1.4f,
                engine
            )
            assertEquals(1.4, chatRequest.getDouble("temperature"), 0.001)
            assertEquals(1.4, testRequest.getDouble("temperature"), 0.001)
            assertEquals(0.0, openAi.buildRequestJson(
                engine.defaultModel,
                "system",
                history,
                -1f,
                engine
            ).getDouble("temperature"), 0.001)
        }

        val gemini = GeminiStreamingClient(context)
        assertEquals(
            1.4,
            gemini.buildRequestJson("system", history, 1.4f)
                .getJSONObject("generationConfig").getDouble("temperature"),
            0.001
        )
        assertEquals(
            1.4,
            gemini.buildConnectionTestRequestJson(1.4f)
                .getJSONObject("generationConfig").getDouble("temperature"),
            0.001
        )
        assertEquals(
            2.0,
            gemini.buildRequestJson("system", history, 5f)
                .getJSONObject("generationConfig").getDouble("temperature"),
            0.001
        )
    }
}
