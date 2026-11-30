package com.lughati3.spite.model

/** What kind of player sits on a chair when setting up a game. */
enum class SeatKind(val label: String) {
    HUMAN("Person"), EASY("AI · Easy"), HARD("AI · Hard");

    val next: SeatKind get() = entries[(ordinal + 1) % entries.size]
}
