package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.KeyCipher
import com.example.data.local.SecurePreferences
import com.example.data.model.AiEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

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
}
