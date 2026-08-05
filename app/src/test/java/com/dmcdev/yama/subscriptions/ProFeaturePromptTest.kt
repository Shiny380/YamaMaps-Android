package com.dmcdev.yama.subscriptions

import org.junit.Assert.assertEquals
import org.junit.Test

class ProFeaturePromptTest {
    @Test
    fun regionPrompt_usesRegionSpecificCopy() {
        val prompt = ProFeaturePrompt.Region("Alpine")

        assertEquals("Alpine", prompt.featureName)
        assertEquals("This map region is part of Pro.", prompt.description)
        assertEquals("Access more map regions, layers and more.", prompt.benefit)
    }

    @Test
    fun layerPrompt_usesLayerSpecificCopy() {
        val prompt = ProFeaturePrompt.Layer("Satellite")

        assertEquals("Satellite", prompt.featureName)
        assertEquals("This map layer is part of Pro.", prompt.description)
        assertEquals("Access more map regions, layers and more.", prompt.benefit)
    }
}
