package com.example.data.model

import androidx.compose.ui.graphics.Color

enum class AiEngine(
    val id: String,
    val displayName: String,
    val arabicBadge: String,
    val stageColor: Color,
    val defaultModel: String,
    val keyConsoleUrl: String,
    val keyConsoleName: String
) {
    GEMINI(
        id = "gemini",
        displayName = "Gemini",
        arabicBadge = "Gemini",
        stageColor = Color(0xFF0BB4F6), // Blue
        defaultModel = "gemini-3.5-flash-lite",
        keyConsoleUrl = "https://aistudio.google.com/app/apikey",
        keyConsoleName = "Google AI Studio"
    ),
    GROQ(
        id = "groq",
        displayName = "Groq",
        arabicBadge = "Groq",
        stageColor = Color(0xFFF05138), // Orange-Red
        defaultModel = "openai/gpt-oss-120b",
        keyConsoleUrl = "https://console.groq.com/keys",
        keyConsoleName = "console.groq.com"
    ),
    OPENROUTER(
        id = "openrouter",
        displayName = "OpenRouter",
        arabicBadge = "OpenRouter",
        stageColor = Color(0xFF1E293B), // Black/Dark
        defaultModel = "openrouter/free",
        keyConsoleUrl = "https://openrouter.ai/keys",
        keyConsoleName = "openrouter.ai/keys"
    ),
    NVIDIA_NEMOTRON(
        id = "nemotron",
        displayName = "Nemotron",
        arabicBadge = "Nemotron",
        stageColor = Color(0xFF76B900), // NVIDIA Green
        defaultModel = "nvidia/nemotron-3-ultra-550b-a55b:free",
        keyConsoleUrl = "https://openrouter.ai/keys",
        keyConsoleName = "openrouter.ai/keys"
    ),
    GROUP(
        id = "group",
        displayName = "محادثة جماعية",
        arabicBadge = "جماعي",
        stageColor = Color(0xFF4F46E5), // Indigo
        defaultModel = "multi-engine",
        keyConsoleUrl = "",
        keyConsoleName = ""
    );

    val isSingleEngine: Boolean get() = this != GROUP

    companion object {
        fun fromId(id: String?): AiEngine {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GEMINI
        }
        val selectableEngines: List<AiEngine> get() = entries.toList()
        val individualEngines: List<AiEngine> get() = listOf(GEMINI, GROQ, OPENROUTER, NVIDIA_NEMOTRON)
        val keyEntryEngines: List<AiEngine> get() = listOf(GEMINI, GROQ, OPENROUTER)
    }
}

enum class ChatMode(
    val labelAr: String,
    val subtitleAr: String,
    val systemPrompt: String
) {
    FAST(
        labelAr = "سريع",
        subtitleAr = "إجابة سريعة ومباشرة",
        systemPrompt = "أجب باللغة العربية بسرعة وبشكل مباشر ومختصر دون إطالة أو مقدمات."
    ),
    BALANCED(
        labelAr = "متوازن",
        subtitleAr = "شرح وافٍ مع أمثلة دقيقة",
        systemPrompt = "أنت مساعد ذكي ودود باللغة العربية. قدّم شرحاً متوازناً وواضحاً خطوة بخطوة مع أمثلة عملية واستخدم كتل كود Markdown عند الحاجة."
    ),
    DEEP(
        labelAr = "عميق",
        subtitleAr = "تحليل شامل ومراجعة دقيقة",
        systemPrompt = "أنت خبير تقني دقيق باللغة العربية. حلل الموضوع بعمق شامل، راجع الأخطاء البرمجية والمنطقية، وقدّم أفضل الممارسات وحلولاً محسنة داخل كتل كود Markdown."
    );

    companion object {
        fun fromName(name: String?): ChatMode {
            return entries.firstOrNull { it.name == name } ?: BALANCED
        }
    }
}

enum class LanguageDialect(val labelAr: String, val promptInstruction: String) {
    SIMPLIFIED_FUSHA(
        labelAr = "فصحى مبسطة",
        promptInstruction = "استخدم لغة عربية فصحى معاصرة وميسرة وسلسة الفهم."
    ),
    TECHNICAL_FUSHA(
        labelAr = "فصحى تقنية واحترافية",
        promptInstruction = "استخدم مصطلحات تقنية برمجية وهندسية دقيقة بالفصحى مع إبقاء الأكواد والأسماء التقنية بالإنجليزية."
    ),
    WHITE_DIALECT(
        labelAr = "لهجة بيضاء ودية",
        promptInstruction = "تحدث بلهجة عربية بيضاء بسيطة وسلسة وعفوية ومحببة."
    );

    companion object {
        fun fromName(name: String?): LanguageDialect {
            return entries.firstOrNull { it.name == name } ?: SIMPLIFIED_FUSHA
        }
    }
}

enum class ChatErrorType {
    NO_KEY,
    INVALID_KEY,
    NO_NETWORK,
    QUOTA_EXCEEDED,
    API_ERROR;

    companion object {
        fun fromName(name: String?): ChatErrorType? {
            return entries.firstOrNull { it.name == name }
        }
    }
}

enum class CharacterExpression {
    HAPPY,
    IDLE,
    BLINK,
    THINKING,
    TALKING,
    WAITING,
    ERROR
}
