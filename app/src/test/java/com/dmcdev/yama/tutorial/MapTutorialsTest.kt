package com.dmcdev.yama.tutorial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapTutorialsTest {

    @Test
    fun mapBasics_definesProductionMapFlow() {
        val tutorial = MapTutorials.mapBasics

        assertEquals(TutorialRoute.MAP, tutorial.route)
        assertEquals(
            listOf(
                MapTutorials.bearingBoxTarget,
                MapTutorials.expandedBearingBoxTarget,
                MapTutorials.mapToolsTarget,
                MapTutorials.mapMenuModesTarget,
                MapTutorials.mapMenuViewTarget,
            ),
            tutorial.steps.map(TutorialStep::targetId),
        )
        assertEquals("Bearing Box", tutorial.steps[0].title)
        assertEquals("See your bearing.\nTap to expand.", tutorial.steps[0].body)
        assertTrue(tutorial.steps[0].advancesOnTargetTap)
        assertFalse(tutorial.steps[1].advancesOnTargetTap)
        assertTrue(tutorial.steps[2].advancesOnTargetTap)
        assertTrue(tutorial.steps.drop(3).all { !it.advancesOnTargetTap })
    }

    @Test
    fun mainMenu_reusesRegionListForFirstThreeSteps() {
        val tutorial = MapTutorials.mainMenu

        assertEquals(TutorialRoute.MAIN_MENU, tutorial.route)
        assertEquals(
            listOf(
                null,
                MapTutorials.mainMenuRegionsListTarget,
                MapTutorials.mainMenuRegionsListTarget,
                MapTutorials.mainMenuCommunityTarget,
            ),
            tutorial.steps.map(TutorialStep::targetId),
        )
        assertEquals(TutorialStepPresentation.CARD_ONLY, tutorial.steps.first().presentation)
    }

    @Test
    fun all_containsEveryTutorial() {
        assertEquals(
            listOf(MapTutorials.mainMenu, MapTutorials.mapBasics, MapTutorials.plan),
            MapTutorials.all,
        )
    }

    @Test
    fun plan_definesBlockedPlanningFlow() {
        val tutorial = MapTutorials.plan

        assertEquals(TutorialRoute.PLAN, tutorial.route)
        assertEquals(7, tutorial.steps.size)
        assertTrue(tutorial.steps.all { !it.advancesOnTargetTap })
        assertEquals(MapTutorials.planLineToolTarget, tutorial.steps[2].targetId)
        assertEquals(MapTutorials.planLineToolTarget, tutorial.steps[3].targetId)
    }
}
