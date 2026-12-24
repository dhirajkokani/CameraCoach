package com.personal.cameracoach.ideas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShotRecipeCatalogTest {

    @Test
    fun containsExactly60UniqueRecipesWithThreeToFourSteps() {
        val recipes = ShotRecipeCatalog.recipes
        assertEquals(60, recipes.size)
        assertEquals(60, recipes.map { it.id }.toSet().size)
        assertEquals(60, recipes.map { it.title }.toSet().size)

        recipes.forEach { recipe ->
            assertTrue("Empty title for ${recipe.id}", recipe.title.isNotBlank())
            assertTrue("Empty category for ${recipe.id}", recipe.category.isNotBlank())
            assertTrue("Empty embeddingText for ${recipe.id}", recipe.embeddingText.isNotBlank())
            assertTrue(
                "Recipe ${recipe.id} must have 3-4 steps, had ${recipe.steps.size}",
                recipe.steps.size in 3..4
            )
            recipe.steps.forEach { step ->
                assertTrue("Blank step in ${recipe.id}", step.isNotBlank())
            }
        }
    }

    @Test
    fun balancedAcrossAllFourCategories() {
        val counts = ShotRecipeCatalog.recipes.groupingBy { it.category }.eachCount()
        assertEquals(15, counts["Portrait"])
        assertEquals(15, counts["Full body"])
        assertEquals(15, counts["Food"])
        assertEquals(15, counts["Scenery"])
    }
}
