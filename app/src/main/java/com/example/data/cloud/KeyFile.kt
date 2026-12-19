package com.example.data.cloud

import com.example.data.model.AiEngine
import org.json.JSONObject

/**
 * One private file that carries a person's own API keys to one person they
 * choose. The app ships with no keys of its own and never uploads this file:
 * the owner exports keys already in their app, encrypted on the phone with a
 * code they pick at export time (same VaultCrypto as the cloud vault), and
 * whoever imports it enters that code. Greeting codes decrypt nothing.
 *
 * Whoever holds both the file and the code holds the keys, and a short
 * numeric code is weak if the file leaks. The UI says so plainly.
 */
object KeyFile {
    private const val FORMAT = "mido-ai-keys"
    const val MIN_CODE_LENGTH = 6

    fun export(keys: Map<AiEngine, String>, code: String): String {
        require(code.length >= MIN_CODE_LENGTH) { "code too short" }
        val present = keys.filterKeys { it in AiEngine.keyEntryEngines }
            .mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }
        require(present.isNotEmpty()) { "no keys" }
        val plain = JSONObject().apply {
            present.forEach { (engine, key) -> put(engine.id, key) }
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", 1)
            .put("payload", VaultCrypto(code.toCharArray()).encrypt(plain.toString()))
            .toString(2)
    }

    /** Throws on a wrong code or a damaged/foreign file; changes nothing. */
    fun import(text: String, code: String): Map<AiEngine, String> {
        val root = JSONObject(text.trim())
        require(root.optString("format") == FORMAT && root.optInt("version") == 1) {
            "not a MIDO AI key file"
        }
        val plain = JSONObject(
            VaultCrypto(code.toCharArray()).decrypt(root.getString("payload"))
        )
        val keys = AiEngine.keyEntryEngines.mapNotNull { engine ->
            plain.optString(engine.id).trim()
                .takeIf { it.isNotEmpty() && it.length <= UserKeysRepository.MAX_KEY_LENGTH }
                ?.let { engine to it }
        }.toMap()
        require(keys.isNotEmpty()) { "no keys in file" }
        return keys
    }
}
