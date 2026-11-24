package com.alone.control.features

import android.graphics.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenFeatureDetectorTest {

    @Test
    fun testControlFeatureTargetCalculations() {
        val target = ControlFeatureTarget(
            id = "search_button",
            name = "Search",
            category = FeatureCategory.SEARCH,
            bounds = Rect()
        )

        assertEquals("search_button", target.id)
        assertEquals("Search", target.name)
        assertEquals(FeatureCategory.SEARCH, target.category)
    }

    @Test
    fun testFeatureCategoryValues() {
        val categories = FeatureCategory.values().map { it.name }
        assertTrue(categories.contains("SEARCH"))
        assertTrue(categories.contains("NAVIGATION"))
        assertTrue(categories.contains("ACTION"))
        assertTrue(categories.contains("MEDIA"))
    }
}
