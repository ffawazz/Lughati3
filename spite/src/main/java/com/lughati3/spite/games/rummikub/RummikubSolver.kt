package com.lughati3.spite.games.rummikub

/**
 * Finding plays in Rummikub. A tile's *type* is its colour and number (0..51); the Joker is type 52. Two tiles of the
 * same type are interchangeable, so everything is done on counts of types.
 *
 * Every valid meld is a *template*: a run (colour, window, with up to 2 Jokers standing in for tiles) or a group
 * (number, 3 or 4 colours, Jokers standing in for colours). All 106 tiles contain just ~8k distinct templates, which are
 * built once.
 *
 *  - [rackOnly] picks disjoint templates from a rack alone (what you need for the opening, and for new melds).
 *  - [rearrange] is the full Rummikub move: re-cut every meld on the table, taking any tiles from your rack, so that
 *    *all* the table tiles are still in valid melds. It searches for the covering of the table tiles that lets the most
 *    rack tiles in.
 */
object RummikubSolver {
    private const val JOKER = 52
    private const val TYPES = 53

    /** One valid meld, as a multiset: [naturals] are distinct tile types; [jokers] stand in for the rest. */
    class Template(val naturals: IntArray, val jokers: Int, val value: Int) {
        val size: Int get() = naturals.size + jokers
        val minType: Int = naturals.min()
    }

    class Plan(val melds: List<List<RTile>>, val rackTilesUsed: Int)

    private fun typeOf(t: RTile) = if (t.isJoker) JOKER else t.color * 13 + (t.number - 1)

    // ------------------------------------------------------------------ the templates (built once)

    private val allTemplates: List<Template> by lazy { buildTemplates() }
    private val byMinType: Array<List<Template>> by lazy {
        Array(52) { t -> allTemplates.filter { it.minType == t }.sortedByDescending { it.size * 4 - it.jokers } }
    }
    private val byContaining: Array<List<Template>> by lazy {
        Array(52) { t -> allTemplates.filter { tpl -> tpl.naturals.any { it == t } }.sortedBy { it.jokers * 100 - it.size } }
    }
    private val withJokers: List<Template> by lazy { allTemplates.filter { it.jokers > 0 }.sortedBy { it.jokers * 100 - it.size } }

    private fun buildTemplates(): List<Template> {
        val best = HashMap<String, Template>()
        fun add(naturals: List<Int>, jokers: Int, value: Int) {
            val sorted = naturals.sorted()
            val key = sorted.joinToString(",") + "|" + jokers
            val old = best[key]
            if (old == null || old.value < value) best[key] = Template(sorted.toIntArray(), jokers, value)
        }
        // runs
        for (color in 0 until 4) for (start in 1..11) for (len in 3..(14 - start)) {
            val numbers = (start until start + len).toList()
            val value = numbers.sum()
            fun typeAt(i: Int) = color * 13 + (numbers[i] - 1)
            add(numbers.indices.map { typeAt(it) }, 0, value)
            for (a in 0 until len) {
                add(numbers.indices.filter { it != a }.map { typeAt(it) }, 1, value)
                for (b in a + 1 until len) add(numbers.indices.filter { it != a && it != b }.map { typeAt(it) }, 2, value)
            }
        }
        // groups
        for (number in 1..13) {
            val colorSets = (1 until 16).map { mask -> (0 until 4).filter { mask and (1 shl it) != 0 } }
            for (colors in colorSets) for (jokers in 0..2) {
                val size = colors.size + jokers
                if (size !in 3..4) continue
                add(colors.map { it * 13 + (number - 1) }, jokers, number * size)
            }
        }
        return best.values.toList()
    }

    // ------------------------------------------------------------------ counting helpers

    private fun counts(tiles: List<RTile>): IntArray = IntArray(TYPES).also { c -> tiles.forEach { c[typeOf(it)]++ } }

    private fun fits(avail: IntArray, tpl: Template): Boolean {
        for (t in tpl.naturals) if (avail[t] <= 0) return false
        return avail[JOKER] >= tpl.jokers
    }

    private fun take(avail: IntArray, tpl: Template) { for (t in tpl.naturals) avail[t]--; avail[JOKER] -= tpl.jokers }
    private fun give(avail: IntArray, tpl: Template) { for (t in tpl.naturals) avail[t]++; avail[JOKER] += tpl.jokers }

    // ------------------------------------------------------------------ melds from a rack alone

    /**
     * The most tiles of [rack] that can be laid down as disjoint valid melds, worth at least [minValue] points in
     * total (30 for an opening). Prefers using fewer Jokers. Null if nothing satisfies the minimum.
     */
    fun rackOnly(rack: List<RTile>, minValue: Int = 0, budget: Int = 4000): List<List<RTile>>? {
        val chosen = searchRackOnly(counts(rack), minValue, budget) ?: return null
        if (chosen.isEmpty()) return null
        return buildMelds(chosen, emptyList(), rack)
    }

    private class RackBest(var templates: List<Template>? = null, var tiles: Int = -1, var jokers: Int = 99)

    private fun searchRackOnly(a: IntArray, minValue: Int, budget: Int): List<Template>? {
        val avail = a.copyOf()
        val best = RackBest()
        val chosen = ArrayList<Template>()
        var nodes = 0
        fun dfs(from: Int, tiles: Int, value: Int, jokersUsed: Int, remaining: Int) {
            if (nodes++ > budget) return
            var u = from
            while (u < 52 && avail[u] == 0) u++
            if (u >= 52) {
                if (value >= minValue && (tiles > best.tiles || (tiles == best.tiles && jokersUsed < best.jokers))) {
                    best.templates = chosen.toList(); best.tiles = tiles; best.jokers = jokersUsed
                }
                return
            }
            if (tiles + remaining < best.tiles) return
            for (tpl in byMinType[u]) {
                if (!fits(avail, tpl)) continue
                take(avail, tpl); chosen.add(tpl)
                dfs(u, tiles + tpl.size, value + tpl.value, jokersUsed + tpl.jokers, remaining - tpl.size)
                chosen.removeAt(chosen.lastIndex); give(avail, tpl)
            }
            avail[u]--                                   // or leave one tile of this type unused
            dfs(u, tiles, value, jokersUsed, remaining - 1)
            avail[u]++
        }
        dfs(0, 0, 0, 0, a.sum())
        return best.templates
    }

    // ------------------------------------------------------------------ re-cutting the whole table

    /**
     * Re-cut the table: every tile on [board] must end up in a valid meld again, and as many tiles of [rack] as possible
     * are added. Returns null if no rack tile can be placed.
     */
    fun rearrange(board: List<List<RTile>>, rack: List<RTile>, budget: Int = 6000): Plan? {
        val boardTiles = board.flatten()
        val d = counts(boardTiles)
        val a = counts(rack)
        val total = IntArray(TYPES) { d[it] + a[it] }
        val used = IntArray(TYPES)
        val chosen = ArrayList<Template>()
        var bestScore = Long.MIN_VALUE
        var bestPlan: List<Template>? = null
        var bestTiles = 0
        var nodes = 0
        val rackSize = rack.size

        /** All the board tiles are covered: add melds made only of what is left of the rack. */
        fun leaf() {
            val left = IntArray(TYPES) { a[it] - (used[it] - d[it]) }
            val extra = searchRackOnly(left, 0, 600) ?: emptyList()
            val used2 = (0 until TYPES).sumOf { used[it] - d[it] } + extra.sumOf { it.size }
            val jokersFromRack = (used[JOKER] - d[JOKER]) + extra.sumOf { it.jokers }
            val score = used2 * 1000L - jokersFromRack * 40L
            if (score > bestScore) { bestScore = score; bestPlan = chosen + extra; bestTiles = used2 }
        }

        fun dfs() {
            if (nodes++ > budget || bestTiles == rackSize) return
            var u = -1
            for (t in 0 until 52) if (used[t] < d[t]) { u = t; break }
            val candidates: List<Template>? = when {
                u >= 0 -> byContaining[u]
                used[JOKER] < d[JOKER] -> withJokers
                else -> null
            }
            if (candidates == null) { leaf(); return }
            for (tpl in candidates) {
                var ok = true
                for (t in tpl.naturals) if (used[t] + 1 > total[t]) { ok = false; break }
                if (!ok || used[JOKER] + tpl.jokers > total[JOKER]) continue
                for (t in tpl.naturals) used[t]++
                used[JOKER] += tpl.jokers
                chosen.add(tpl)
                dfs()
                chosen.removeAt(chosen.lastIndex)
                for (t in tpl.naturals) used[t]--
                used[JOKER] -= tpl.jokers
                if (nodes > budget || bestTiles == rackSize) return
            }
        }
        dfs()
        val plan = bestPlan ?: return null
        if (bestTiles == 0) return null
        return Plan(buildMelds(plan, boardTiles, rack), bestTiles)
    }

    /** Turn chosen templates back into real tiles, using the table's tiles first and the rack's for the rest. */
    private fun buildMelds(templates: List<Template>, boardTiles: List<RTile>, rack: List<RTile>): List<List<RTile>> {
        val pools = Array(TYPES) { ArrayDeque<RTile>() }
        for (t in boardTiles) pools[typeOf(t)].addLast(t)
        for (t in rack) pools[typeOf(t)].addLast(t)
        return templates.map { tpl ->
            val tiles = ArrayList<RTile>()
            for (t in tpl.naturals) tiles += pools[t].removeFirst()
            repeat(tpl.jokers) { tiles += pools[JOKER].removeFirst() }
            RMelds.ordered(tiles)
        }
    }
}
