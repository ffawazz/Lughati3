package com.lughati3.spite.games.rummikub

/** A Rummikub tile: number 1..13 in one of 4 colours, or a Joker (number 0). Two of each tile plus 2 Jokers = 106. */
data class RTile(val id: Int, val number: Int, val color: Int) {
    val isJoker: Boolean get() = number == 0
    val label: String get() = if (isJoker) "Joker" else "$number${COLOR_SYMBOLS[color]}"

    companion object {
        /** black, blue, red, orange */
        val COLOR_SYMBOLS = listOf("●", "■", "▲", "◆")
        val COLOR_NAMES = listOf("black", "blue", "red", "orange")
    }
}

object RTiles {
    const val COLORS = 4
    const val NUMBERS = 13
    const val JOKERS = 2
    const val TOTAL = 2 * COLORS * NUMBERS + JOKERS

    fun deck(): List<RTile> {
        var id = 0
        val tiles = ArrayList<RTile>(TOTAL)
        repeat(2) { for (c in 0 until COLORS) for (n in 1..NUMBERS) tiles += RTile(id++, n, c) }
        repeat(JOKERS) { tiles += RTile(id++, 0, -1) }
        return tiles
    }

    /** Sum of the numbers on the tiles (a Joker left on a rack counts 30 in a lost game). */
    fun rackValue(rack: List<RTile>): Int = rack.sumOf { if (it.isJoker) 30 else it.number }
}

/**
 * What makes a valid meld on the table:
 *  - a **run**: 3+ tiles of one colour in number order (1 is always low: 12-13-1 is not a run);
 *  - a **group**: 3 or 4 tiles of the same number, all different colours;
 *  - a Joker stands in for any tile.
 */
object RMelds {

    fun isValid(tiles: List<RTile>): Boolean = isValidRun(tiles) || isValidGroup(tiles)

    private fun isValidGroup(tiles: List<RTile>): Boolean {
        val n = tiles.size
        if (n !in 3..4) return false
        val naturals = tiles.filter { !it.isJoker }
        if (naturals.isEmpty()) return false
        val number = naturals.first().number
        if (naturals.any { it.number != number }) return false
        return naturals.map { it.color }.distinct().size == naturals.size
    }

    private fun isValidRun(tiles: List<RTile>): Boolean {
        val n = tiles.size
        if (n !in 3..13) return false
        val naturals = tiles.filter { !it.isJoker }
        if (naturals.isEmpty()) return false
        val color = naturals.first().color
        if (naturals.any { it.color != color }) return false
        val numbers = naturals.map { it.number }
        if (numbers.distinct().size != numbers.size) return false
        val lo = numbers.min(); val hi = numbers.max()
        // some window of n consecutive numbers inside 1..13 must contain lo..hi
        return maxOf(1, hi - n + 1) <= minOf(lo, 14 - n)
    }

    /**
     * How many points a valid meld is worth for the opening 30: the numbers the tiles stand for, counting a Joker as
     * the tile it replaces (the player's best reading when it could be either end of a run).
     */
    fun value(tiles: List<RTile>): Int {
        if (!isValid(tiles)) return 0
        val n = tiles.size
        val naturals = tiles.filter { !it.isJoker }
        if (isValidGroupOnly(tiles)) return naturals.first().number * n
        val lo = naturals.minOf { it.number }; val hi = naturals.maxOf { it.number }
        val start = minOf(lo, 14 - n)                       // the highest window gives the most points
        return n * start + n * (n - 1) / 2
    }

    private fun isValidGroupOnly(tiles: List<RTile>) = isValidGroup(tiles) && !isValidRun(tiles)

    /** A meld in the order a player reads it: groups by colour, runs ascending with Jokers in the gaps. */
    fun ordered(tiles: List<RTile>): List<RTile> {
        val naturals = tiles.filter { !it.isJoker }
        val jokers = tiles.filter { it.isJoker }.toMutableList()
        if (naturals.isEmpty()) return tiles
        val sameNumber = naturals.map { it.number }.distinct().size == 1 && naturals.size > 1
        if (sameNumber) return naturals.sortedBy { it.color } + jokers
        val sameColor = naturals.map { it.color }.distinct().size == 1
        if (!sameColor) return tiles.sortedWith(compareBy({ it.isJoker }, { it.number }, { it.color }))
        val n = tiles.size
        val lo = naturals.minOf { it.number }; val hi = naturals.maxOf { it.number }
        val start = maxOf(1, hi - n + 1).coerceAtMost(minOf(lo, 14 - n).coerceAtLeast(1))
        val byNumber = naturals.associateBy { it.number }
        return (start until start + n).map { num -> byNumber[num] ?: jokers.removeFirstOrNull() ?: return tiles }
    }
}
