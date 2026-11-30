package com.lughati3.spite.games.rummikub

import com.lughati3.spite.games.bedo.BedoLevel

/** What a computer player does with its turn. */
sealed interface RAction {
    /** Leave this arrangement behind: [board] on the table and [rack] in hand. */
    data class Play(val board: List<List<RTile>>, val rack: List<RTile>) : RAction
    /** Can't (or won't) play: draw a tile. */
    data object Draw : RAction
}

interface RummikubAi {
    fun decide(s: RState): RAction

    companion object {
        fun create(level: BedoLevel): RummikubAi = when (level) {
            BedoLevel.EASY -> EasyRummikubAi()
            BedoLevel.HARD -> HardRummikubAi()
        }
    }
}

private fun playOf(board: List<List<RTile>>, rack: List<RTile>, newMelds: List<List<RTile>>): RAction.Play {
    val used = newMelds.flatten().map { it.id }.toSet()
    return RAction.Play(board + newMelds, rack.filter { it.id !in used })
}

/**
 * Easy: a straightforward player. It opens with 30+ points from its own rack, then each turn adds single tiles to
 * melds already on the table (never touching a Joker unless it is part of a new meld) and lays down a new meld from
 * what is left. It never rearranges the table, so it often has to draw when a clever player would find a play.
 */
class EasyRummikubAi : RummikubAi {
    override fun decide(s: RState): RAction {
        val me = s.current
        if (!me.hasMelded) {
            val melds = RummikubSolver.rackOnly(me.rack, RummikubRules.OPENING_POINTS, budget = 1500) ?: return RAction.Draw
            return playOf(s.board, me.rack, melds)
        }

        val board = s.board.toMutableList()
        val rack = me.rack.toMutableList()
        // add single tiles to existing melds, one at a time
        var changed = true
        while (changed) {
            changed = false
            for (tile in rack.filter { !it.isJoker }) {
                val at = board.indexOfFirst { RMelds.isValid(it + tile) }
                if (at >= 0) { board[at] = board[at] + tile; rack.remove(tile); changed = true; break }
            }
        }
        // then a new meld from the remaining rack
        val newMelds = RummikubSolver.rackOnly(rack, 0, budget = 1500)
        if (newMelds != null) {
            val ids = newMelds.flatten().map { it.id }.toSet()
            board += newMelds
            rack.removeAll { it.id in ids }
        }
        return if (rack.size == me.rack.size) RAction.Draw else RAction.Play(board, rack)
    }
}

/**
 * Hard: re-cuts the whole table every turn. After its opening (30+ points from its own rack) it searches for the
 * arrangement of *all* the tiles on the table plus its rack that gets the most of its tiles out, splitting runs,
 * moving tiles between melds and using a Joker only when it pays. This is what strong human players do and it finds
 * plays Easy never sees.
 */
class HardRummikubAi : RummikubAi {
    override fun decide(s: RState): RAction {
        val me = s.current
        if (!me.hasMelded) {
            val melds = RummikubSolver.rackOnly(me.rack, RummikubRules.OPENING_POINTS, budget = 8000) ?: return RAction.Draw
            return playOf(s.board, me.rack, melds)
        }
        val plan = RummikubSolver.rearrange(s.board, me.rack, budget = 8000) ?: return RAction.Draw
        val onTable = plan.melds.flatten().map { it.id }.toSet()
        return RAction.Play(plan.melds, me.rack.filter { it.id !in onTable })
    }
}
