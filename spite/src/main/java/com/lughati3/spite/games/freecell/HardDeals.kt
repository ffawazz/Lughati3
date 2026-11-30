package com.lughati3.spite.games.freecell

import kotlin.random.Random

/**
 * Deal numbers for FreeCell's Hard level. They were picked by running a solver over 4,000 random deals and keeping 60
 * from the 90th–99th percentile of difficulty: each needs 12k–120k search steps (a typical deal needs about 600), yet
 * every one has been solved, with the solution replayed on the real rules, so a Hard deal is tricky but always winnable.
 */
object HardDeals {
    val SEEDS: LongArray = longArrayOf(
        271320540L, 389307058L, 1774907096L, 1516012162L, 1886213038L, 55663197L, 1875980416L, 1445236817L,
        1476853692L, 426626680L, 1610120532L, 1494678112L, 39773329L, 1465250851L, 328242031L, 405511359L,
        138528910L, 200594919L, 1511262816L, 140433606L, 1969905252L, 629260311L, 939695098L, 596956386L,
        1526747919L, 2124015195L, 1933491578L, 55108524L, 183154646L, 1836251799L, 1217002155L, 1635474203L,
        1711627328L, 392845064L, 1765727249L, 37208214L, 1285937846L, 538705036L, 753219521L, 46513056L,
        1173301433L, 384425630L, 568376134L, 1674633682L, 247385088L, 255799718L, 255061969L, 944540777L,
        833766048L, 1162086070L, 209063764L, 1044625314L, 27652024L, 651470420L, 1386104866L, 1882268219L,
        1176835214L, 254455375L, 476882010L, 391772519L,
    )

    fun random(random: Random = Random.Default): Long = SEEDS[random.nextInt(SEEDS.size)]
}

enum class FreeCellLevel(val label: String) { NORMAL("Normal"), HARD("Hard") }
