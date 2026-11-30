package com.lughati3.spite.games.rummikub

import com.lughati3.spite.games.bedo.BedoLevel
import com.lughati3.spite.games.bedo.Seat

/** Tile builders shared by the Rummikub tests: colours 0..3 = black, blue, red, orange. */
class TileFactory {
    private var id = 0
    fun t(number: Int, color: Int) = RTile(id++, number, color)
    fun joker() = RTile(id++, 0, -1)
    fun run(color: Int, vararg numbers: Int) = numbers.map { t(it, color) }
}

const val BLACK = 0; const val BLUE = 1; const val RED = 2; const val ORANGE = 3

fun seat(name: String, level: BedoLevel? = null) = Seat(name, level)

fun table(
    racks: List<List<RTile>>, board: List<List<RTile>> = emptyList(), melded: List<Boolean>? = null,
    pool: List<RTile> = emptyList(), turn: Int = 0, levels: List<BedoLevel?>? = null,
) = RState(
    players = racks.mapIndexed { i, r -> RPlayer(seat("P$i", levels?.get(i)), r, melded?.get(i) ?: false) },
    pool = pool, board = board, turn = turn,
)
