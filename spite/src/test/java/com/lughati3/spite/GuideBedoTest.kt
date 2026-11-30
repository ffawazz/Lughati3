package com.lughati3.spite

import com.lughati3.spite.model.GameId
import com.lughati3.spite.ui.help.guideFor
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideBedoTest {
    @Test fun bedoGuideDescribesDeclaringAndArrangingByHand() {
        val text = guideFor(GameId.BEDO).sections.flatMap { listOf(it.title) + it.lines }.joinToString(" ")
        assertTrue(text.contains("Declare win"))
        assertTrue(text.contains("rejected"))
        assertTrue(text.contains("Drag a card to move it"))
        assertTrue(text.contains("heap"))
    }
}
