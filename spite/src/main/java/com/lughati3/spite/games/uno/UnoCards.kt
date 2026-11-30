package com.lughati3.spite.games.uno

enum class UnoColor(val label: String) { RED("Red"), YELLOW("Yellow"), GREEN("Green"), BLUE("Blue") }

enum class UnoKind { NUMBER, SKIP, REVERSE, DRAW_TWO, WILD, WILD_FOUR }

/** An Uno card. Wild cards have no colour until they are played. */
data class UnoCard(val id: Int, val color: UnoColor?, val kind: UnoKind, val number: Int = 0) {
    val isWild: Boolean get() = kind == UnoKind.WILD || kind == UnoKind.WILD_FOUR

    val label: String
        get() = when (kind) {
            UnoKind.NUMBER -> "${color!!.label} $number"
            UnoKind.SKIP -> "${color!!.label} Skip"
            UnoKind.REVERSE -> "${color!!.label} Reverse"
            UnoKind.DRAW_TWO -> "${color!!.label} Draw 2"
            UnoKind.WILD -> "Wild"
            UnoKind.WILD_FOUR -> "Wild Draw 4"
        }

    /** What the card is worth in the "points left in hand" sense (used by the AI to dump heavy cards first). */
    val weight: Int
        get() = when (kind) {
            UnoKind.NUMBER -> number
            UnoKind.SKIP, UnoKind.REVERSE, UnoKind.DRAW_TWO -> 20
            UnoKind.WILD, UnoKind.WILD_FOUR -> 50
        }
}

object UnoDeck {
    const val SIZE = 108

    /** 108 cards: per colour one 0, two each of 1-9, Skip, Reverse and Draw Two (25), plus 4 Wild and 4 Wild Draw Four. */
    fun create(): List<UnoCard> {
        var id = 0
        val cards = ArrayList<UnoCard>(SIZE)
        for (color in UnoColor.entries) {
            cards += UnoCard(id++, color, UnoKind.NUMBER, 0)
            for (n in 1..9) repeat(2) { cards += UnoCard(id++, color, UnoKind.NUMBER, n) }
            for (kind in listOf(UnoKind.SKIP, UnoKind.REVERSE, UnoKind.DRAW_TWO)) repeat(2) { cards += UnoCard(id++, color, kind) }
        }
        repeat(4) { cards += UnoCard(id++, null, UnoKind.WILD) }
        repeat(4) { cards += UnoCard(id++, null, UnoKind.WILD_FOUR) }
        return cards
    }
}
