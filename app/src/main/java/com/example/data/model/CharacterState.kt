package com.example.data.model

/**
 * What one character is actually doing right now. Resolved per engine, never
 * globally: an engine busy on its own task keeps showing that task while the
 * others discuss or listen.
 */
enum class CharacterState(val clipName: String, val loops: Boolean = true) {
    NORMAL("idle"),
    LISTENING("listening"),
    THINKING("thinking"),
    EXPLAINING("explaining"),
    SEARCHING("searching"),
    WORKING("working"),
    CONFUSION("confusion"),
    // One shot. A looping laugh looks wrong, so the player hands back to NORMAL.
    LAUGHING("laughing", loops = false)
}

/** One engine's current activity, for the stage and the busy indicator. */
data class EngineActivity(
    val state: CharacterState = CharacterState.NORMAL,
    val label: String? = null,
    val busy: Boolean = false,
    val startedAt: Long = 0L
)
