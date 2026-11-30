package com.lughati3.spite.games.rummikub

import com.lughati3.spite.games.bedo.Seat
import kotlin.random.Random

data class RPlayer(val seat: Seat, val rack: List<RTile>, val hasMelded: Boolean = false) {
    val name: String get() = seat.name
    val isHuman: Boolean get() = seat.isHuman
}

/**
 * The table: [board] is the list of melds lying in the middle (the order of tiles inside a meld is irrelevant),
 * [pool] the face-down tiles (last = top). [passes] counts turns in a row where nobody could draw or play.
 */
data class RState(
    val players: List<RPlayer>,
    val pool: List<RTile>,
    val board: List<List<RTile>>,
    val turn: Int,
    val winner: Int? = null,
    val over: Boolean = false,
    val passes: Int = 0,
) {
    val current: RPlayer get() = players[turn]
    val isOver: Boolean get() = over
    val isDraw: Boolean get() = over && winner == null
}

sealed interface TurnResult {
    data class Ok(val state: RState) : TurnResult
    data class Invalid(val reason: String) : TurnResult
}

/**
 * Rummikub as pure functions. On your turn you either **play**: arrange the table however you like, as long as
 * (1) every meld is valid, (2) no tile is taken off the table, and (3) at least one tile comes from your rack; or you
 * **draw** a tile and your turn ends. Your first play must be 30+ points made only of tiles from your own rack,
 * without touching the tiles already on the table. The first player to empty their rack wins.
 */
class RummikubRules(private val random: Random = Random.Default) {

    fun newGame(seats: List<Seat>): RState {
        require(seats.size in MIN_PLAYERS..MAX_PLAYERS) { "Rummikub needs $MIN_PLAYERS to $MAX_PLAYERS players" }
        val deck = RTiles.deck().shuffled(random)
        var cursor = 0
        val players = seats.map { seat ->
            RPlayer(seat, deck.subList(cursor, cursor + RACK_SIZE).toList().also { cursor += RACK_SIZE }.sortedWith(compareBy({ it.number }, { it.color })))
        }
        return RState(players, deck.subList(cursor, deck.size).toList(), emptyList(), turn = random.nextInt(seats.size))
    }

    /** Checks a proposed end-of-turn arrangement. [newBoard] and [newRack] are what the player wants to leave behind. */
    fun check(s: RState, newBoard: List<List<RTile>>, newRack: List<RTile>): String? {
        if (s.over) return "The game is over."
        val me = s.current
        val oldIds = s.board.flatten().map { it.id }.toSet()
        val boardIds = newBoard.flatten().map { it.id }
        if (boardIds.size != boardIds.toSet().size) return "A tile is on the table twice."
        if (!boardIds.containsAll(oldIds)) return "You can't take tiles off the table — put them back in a meld."
        val added = boardIds.filter { it !in oldIds }
        if (added.isEmpty()) return "Play at least one tile from your rack, or draw a tile."
        val rackIds = me.rack.map { it.id }.toSet()
        if (!rackIds.containsAll(added)) return "Those tiles are not on your rack."
        if (newRack.map { it.id }.toSet() != rackIds - added.toSet() || newRack.size != me.rack.size - added.size) return "Your rack doesn't add up."
        newBoard.forEachIndexed { i, meld ->
            if (!RMelds.isValid(meld)) return "Meld ${i + 1} isn't a valid run or group."
        }
        if (!me.hasMelded) {
            // opening: the old melds must be exactly as they were, and the new melds only use your own tiles
            val oldSets = s.board.map { m -> m.map { it.id }.toSet() }
            val addedSet = added.toSet()
            var points = 0
            for (meld in newBoard) {
                val ids = meld.map { it.id }.toSet()
                if (ids in oldSets) continue
                if (!addedSet.containsAll(ids)) return "Your first play must be 30+ points from your own tiles only, without changing the table."
                points += RMelds.value(meld)
            }
            if (oldSets.any { old -> newBoard.none { m -> m.map { it.id }.toSet() == old } }) return "Your first play can't change the melds already on the table."
            if (points < OPENING_POINTS) return "Your first play must be worth at least $OPENING_POINTS points (this is $points)."
        }
        return null
    }

    fun play(s: RState, newBoard: List<List<RTile>>, newRack: List<RTile>): TurnResult {
        check(s, newBoard, newRack)?.let { return TurnResult.Invalid(it) }
        val players = s.players.mapIndexed { i, p -> if (i == s.turn) p.copy(rack = newRack, hasMelded = true) else p }
        val won = newRack.isEmpty()
        return TurnResult.Ok(
            s.copy(
                players = players, board = newBoard, passes = 0,
                over = won, winner = if (won) s.turn else null,
                turn = if (won) s.turn else (s.turn + 1) % s.players.size,
            ),
        )
    }

    /** Draw a tile (if any are left) and end the turn. If nobody can move at all the game ends. */
    fun draw(s: RState): RState {
        if (s.over) return s
        val me = s.current
        val drew = s.pool.isNotEmpty()
        val players = if (drew) s.players.mapIndexed { i, p -> if (i == s.turn) p.copy(rack = p.rack + s.pool.last()) else p } else s.players
        val passes = if (drew) 0 else s.passes + 1
        var next = s.copy(
            players = players, pool = if (drew) s.pool.dropLast(1) else s.pool,
            turn = (s.turn + 1) % s.players.size, passes = passes,
        )
        if (passes >= s.players.size) next = endBlockedGame(next)
        return next
    }

    /** The pool is empty and everyone passed: the lowest rack wins (equal lowest = draw). */
    private fun endBlockedGame(s: RState): RState {
        val values = s.players.map { RTiles.rackValue(it.rack) }
        val best = values.min()
        val winners = values.indices.filter { values[it] == best }
        return s.copy(over = true, winner = winners.singleOrNull())
    }

    companion object {
        const val MIN_PLAYERS = 2
        const val MAX_PLAYERS = 4
        const val RACK_SIZE = 14
        const val OPENING_POINTS = 30
    }
}
