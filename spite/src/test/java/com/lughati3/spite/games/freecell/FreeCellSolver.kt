package com.lughati3.spite.games.freecell

import com.lughati3.spite.model.Suit
import java.util.PriorityQueue

/**
 * A FreeCell solver used to rate deals. It is a greedy best-first search over single-card moves with the usual "safe"
 * automatic moves to the foundations. The number of nodes it has to expand before it finds a solution is a good measure of
 * how tricky a deal is, and a solution it returns can be replayed on the real game engine to prove the deal is winnable.
 *
 * Cards are 0..51 as suit * 13 + (rank - 1) with the suits in `Suit.entries` order (♠ ♥ ♦ ♣), so red = suit 1 or 2.
 */
class FreeCellSolver(private val budget: Int = 300_000) {

    /** One move. kinds: source 0 = cascade, 1 = cell; destination 0 = cascade, 1 = cell, 2 = foundation. */
    data class Move(val srcKind: Int, val src: Int, val dstKind: Int, val dst: Int)
    class Result(val solved: Boolean, val moves: List<Move>, val nodes: Int)

    private class S(
        val c: Array<IntArray>, val cells: IntArray, val f: IntArray,
        val parent: S?, val moves: List<Move>, val depth: Int, val h: Int,
    )

    private fun suit(card: Int) = card / 13
    private fun rank(card: Int) = card % 13          // 0 = Ace
    private fun red(card: Int) = suit(card) == 1 || suit(card) == 2

    /** Solves the deal given as 8 cascades of card codes (index 0 = the card at the top, last = the playable card). */
    fun solve(cascades: List<List<Int>>): Result {
        val start = settle(S(Array(8) { cascades[it].toIntArray() }, IntArray(4) { -1 }, IntArray(4), null, emptyList(), 0, 0))
        val open = PriorityQueue<S>(compareBy<S> { it.h }.thenBy { it.depth })
        val seen = HashSet<Long>()
        open.add(start); seen.add(key(start))
        var nodes = 0
        while (open.isNotEmpty() && nodes < budget) {
            val s = open.poll()
            nodes++
            if (s.f.sum() == 52) return Result(true, pathOf(s), nodes)
            for (next in successors(s)) if (seen.add(key(next))) open.add(next)
        }
        return Result(false, emptyList(), nodes)
    }

    private fun pathOf(s: S): List<Move> {
        val chain = ArrayList<S>()
        var cur: S? = s
        while (cur != null) { chain += cur; cur = cur.parent }
        return chain.reversed().flatMap { it.moves }
    }

    // ------------------------------------------------------------------ search

    private fun key(s: S): Long {
        val cols = LongArray(8) { i ->
            var h = 1125899906842597L
            for (card in s.c[i]) h = 31 * h + card + 1
            h
        }
        cols.sort()                                           // the order of cascades does not matter
        var h = 17L
        for (x in cols) h = h * 1000003 + x
        val cells = s.cells.filter { it >= 0 }.sorted()
        for (x in cells) h = h * 131 + x + 7
        for (x in s.f) h = h * 17 + x
        return h
    }

    private fun successors(s: S): List<S> {
        val out = ArrayList<S>()
        fun add(srcKind: Int, src: Int, dstKind: Int, dst: Int) {
            val card = if (srcKind == 0) s.c[src].last() else s.cells[src]
            val c = Array(8) { s.c[it] }
            val cells = s.cells.copyOf()
            val f = s.f.copyOf()
            if (srcKind == 0) c[src] = s.c[src].copyOf(s.c[src].size - 1) else cells[src] = -1
            when (dstKind) {
                0 -> c[dst] = s.c[dst].copyOf(s.c[dst].size + 1).also { it[it.size - 1] = card }
                1 -> cells[dst] = card
                else -> f[suit(card)]++
            }
            val moved = Move(srcKind, src, dstKind, dst)
            out += settle(S(c, cells, f, s, listOf(moved), s.depth + 1, 0))
        }
        val emptyCell = s.cells.indexOfFirst { it < 0 }
        // from cascades
        for (i in 0 until 8) {
            if (s.c[i].isEmpty()) continue
            val card = s.c[i].last()
            if (s.f[suit(card)] == rank(card)) add(0, i, 2, suit(card))
            for (j in 0 until 8) {
                if (i == j) continue
                val target = s.c[j]
                if (target.isEmpty()) {
                    if (s.c[i].size > 1) { add(0, i, 0, j); break }      // one empty column is as good as another
                } else {
                    val b = target.last()
                    if (rank(b) == rank(card) + 1 && red(b) != red(card)) add(0, i, 0, j)
                }
            }
            if (emptyCell >= 0) add(0, i, 1, emptyCell)
        }
        // from cells
        for (k in 0 until 4) {
            val card = s.cells[k]
            if (card < 0) continue
            if (s.f[suit(card)] == rank(card)) add(1, k, 2, suit(card))
            var usedEmpty = false
            for (j in 0 until 8) {
                val target = s.c[j]
                if (target.isEmpty()) { if (!usedEmpty) { add(1, k, 0, j); usedEmpty = true } }
                else {
                    val b = target.last()
                    if (rank(b) == rank(card) + 1 && red(b) != red(card)) add(1, k, 0, j)
                }
            }
        }
        return out
    }

    /** Apply every safe move to the foundations, then score the position. */
    private fun settle(start: S): S {
        val c = Array(8) { start.c[it] }
        val cells = start.cells.copyOf()
        val f = start.f.copyOf()
        val extra = ArrayList<Move>()
        var moved = true
        while (moved) {
            moved = false
            for (i in 0 until 8) {
                if (c[i].isEmpty()) continue
                val card = c[i].last()
                if (safe(card, f)) { c[i] = c[i].copyOf(c[i].size - 1); f[suit(card)]++; extra += Move(0, i, 2, suit(card)); moved = true }
            }
            for (k in 0 until 4) {
                val card = cells[k]
                if (card >= 0 && safe(card, f)) { cells[k] = -1; f[suit(card)]++; extra += Move(1, k, 2, suit(card)); moved = true }
            }
        }
        return S(c, cells, f, start.parent, start.moves + extra, start.depth, score(c, cells, f))
    }

    /** A card can go up for free when it can no longer be needed to build on: both opposite-colour foundations are past it. */
    private fun safe(card: Int, f: IntArray): Boolean {
        if (f[suit(card)] != rank(card)) return false
        val opp = if (red(card)) intArrayOf(0, 3) else intArrayOf(1, 2)
        return f[opp[0]] >= rank(card) && f[opp[1]] >= rank(card)
    }

    /** Lower is better: cards still to go up, cards burying ones that are needed soon, and cells in use. */
    private fun score(c: Array<IntArray>, cells: IntArray, f: IntArray): Int {
        var h = 4 * (52 - f.sum())
        for (col in c) for ((i, card) in col.withIndex()) {
            if (rank(card) - f[suit(card)] <= 2) h += col.size - 1 - i
        }
        h += 2 * cells.count { it >= 0 }
        return h
    }
}
