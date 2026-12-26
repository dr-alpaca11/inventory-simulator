package com.jialicailan.app

import com.jialicailan.app.data.FamilyStore
import com.jialicailan.app.model.FamilyState
import com.jialicailan.app.model.ShoppingItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyStoreMergeTest {

    @Test
    fun multiMemberMergePreservesBothEditsAndBoughtStatus() {
        val grandmaState = FamilyState(
            version = 2,
            updatedAt = 250L,
            items = listOf(
                ShoppingItem("s1", "西红柿", 3.0, "斤", false, "奶奶", "", updatedAt = 250L, boughtUpdatedAt = 100L),
                ShoppingItem("s2", "瓜子", 2.0, "袋", false, "奶奶", "", updatedAt = 240L, boughtUpdatedAt = 240L)
            )
        )

        val grandpaAndSonState = FamilyState(
            version = 2,
            updatedAt = 260L,
            items = listOf(
                ShoppingItem("s1", "西红柿", 2.0, "斤", true, "奶奶", "爷爷", updatedAt = 120L, boughtUpdatedAt = 260L),
                ShoppingItem("s3", "抽纸", 1.0, "提", false, "儿子", "", updatedAt = 255L, boughtUpdatedAt = 255L)
            )
        )

        val merged = FamilyStore.mergeStates(grandmaState, grandpaAndSonState)
        val active = merged.activeItems()
        assertEquals(3, active.size)

        val tomato = active.first { it.id == "s1" }
        assertEquals(3.0, tomato.qty, 0.001)
        assertTrue(tomato.bought)
        assertEquals("爷爷", tomato.boughtBy)
        assertTrue(active.any { it.id == "s2" && it.name == "瓜子" })
        assertTrue(active.any { it.id == "s3" && it.addedBy == "儿子" })
    }
}
