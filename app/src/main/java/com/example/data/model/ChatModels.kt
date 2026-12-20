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
        keyConsoleUrl = "https://aistudio.google.com/api-keys",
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
        keyConsoleUrl = "https://openrouter.ai/settings/keys",
        keyConsoleName = "openrouter.ai/keys"
    ),
    COHERE(
        id = "cohere",
        displayName = "Cohere",
        arabicBadge = "Cohere",
        stageColor = Color(0xFF76B900), // Matches the 4th green character hoodie & clips
        defaultModel = "command-a-03-2025",
        keyConsoleUrl = "https://dashboard.cohere.com/api-keys",
        keyConsoleName = "dashboard.cohere.com"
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
            if (id.equals("nemotron", ignoreCase = true) || id.equals("mistral", ignoreCase = true)) return COHERE
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GEMINI
        }
        val selectableEngines: List<AiEngine> get() = entries.toList()
        val individualEngines: List<AiEngine> get() = listOf(GEMINI, GROQ, OPENROUTER, COHERE)
        val keyEntryEngines: List<AiEngine> get() = listOf(GEMINI, GROQ, OPENROUTER, COHERE)
    }
}

enum class AppThemeMode(val labelAr: String, val subtitleAr: String) {
    NAVY(
        labelAr = "كحلي داكن",
        subtitleAr = "المظهر الافتراضي المريح للعين"
    ),
    AMOLED(
        labelAr = "أسود AMOLED",
        subtitleAr = "أسود عميق لتوفير البطارية"
    ),
    LIGHT(
        labelAr = "فاتح",
        subtitleAr = "واجهة ناصعة بنص كحلي واضح"
    );

    companion object {
        fun fromName(name: String?): AppThemeMode {
            return entries.firstOrNull { it.name == name } ?: NAVY
        }
    }
}

enum class AppAccentColor(
    val labelAr: String,
    val color: Color,
    val softColor: Color,
    val onAccentColor: Color
) {
    CYAN(
        labelAr = "أزرق",
        color = Color(0xFF0BB4F6),
        softColor = Color(0xFF17B7F9),
        onAccentColor = Color(0xFF071A2E)
    ),
    SKY(
        labelAr = "سماوي",
        color = Color(0xFF38BDF8),
        softColor = Color(0xFF7DD3FC),
        onAccentColor = Color(0xFF071A2E)
    ),
    INDIGO(
        labelAr = "بنفسجي",
        color = Color(0xFF818CF8),
        softColor = Color(0xFFA5B4FC),
        onAccentColor = Color(0xFF0F172A)
    ),
    EMERALD(
        labelAr = "أخضر",
        color = Color(0xFF10B981),
        softColor = Color(0xFF34D399),
        onAccentColor = Color(0xFF052E1E)
    ),
    AMBER(
        labelAr = "برتقالي",
        color = Color(0xFFF59E0B),
        softColor = Color(0xFFFBBF24),
        onAccentColor = Color(0xFF1F1300)
    );

    companion object {
        fun fromName(name: String?): AppAccentColor {
            return entries.firstOrNull { it.name == name } ?: CYAN
        }
    }
}

enum class AppFontScale(val labelAr: String, val scale: Float) {
    SMALL(labelAr = "صغير", scale = 0.90f),
    MEDIUM(labelAr = "متوسط", scale = 1.00f),
    LARGE(labelAr = "كبير", scale = 1.12f);

    companion object {
        fun fromName(name: String?): AppFontScale {
            return entries.firstOrNull { it.name == name } ?: MEDIUM
        }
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
