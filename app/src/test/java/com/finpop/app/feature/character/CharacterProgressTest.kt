package com.finpop.app.feature.character

import com.finpop.app.data.character.characterProgress
import org.junit.Assert.*
import org.junit.Test

class CharacterProgressTest {
    @Test fun progressUsesActualLevelInterval() {
        val p = characterProgress(170, 5)
        assertEquals(150L, p.lower)
        assertEquals(200L, p.upper)
        assertEquals(30L, p.remaining)
        assertEquals(0.4f, p.fraction, 0.001f)
    }
    @Test fun firstLevelsAndExactPromotionHaveCorrectBounds() {
        assertEquals(10L, characterProgress(0, 1).upper)
        assertEquals(40L, characterProgress(10, 2).remaining)
        assertEquals(0f, characterProgress(50, 3).fraction, 0f)
    }
}
