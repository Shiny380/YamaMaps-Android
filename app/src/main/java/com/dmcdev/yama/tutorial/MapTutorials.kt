package com.dmcdev.yama.tutorial

object MapTutorials {
    val mapToolsTarget = TutorialTargetId("map_tools")
    val bearingBoxTarget = TutorialTargetId("bearing_box")
    val expandedBearingBoxTarget = TutorialTargetId("expanded_bearing_box")
    val mapMenuModesTarget = TutorialTargetId("map_menu_modes")
    val mapMenuViewTarget = TutorialTargetId("map_menu_view")
    val mainMenuRegionsListTarget = TutorialTargetId("main_menu_regions_list")
    val mainMenuCommunityTarget = TutorialTargetId("main_menu_community")
    val planPaletteTarget = TutorialTargetId("plan_palette")
    val planToolRowTarget = TutorialTargetId("plan_tool_row")
    val planLineToolTarget = TutorialTargetId("plan_line_tool")
    val planInfoTarget = TutorialTargetId("plan_info")
    val planPickerTarget = TutorialTargetId("plan_picker")
    val planCanvasTarget = TutorialTargetId("plan_canvas")

    val mapBasics = TutorialDefinition(
        id = TutorialId("map_basics"),
        route = TutorialRoute.MAP,
        steps = listOf(
            TutorialStep(
                targetId = bearingBoxTarget,
                title = "Bearing Box",
                body = "See your bearing.\nTap bearing to expand and continue.",
                advancesOnTargetTap = true,
            ),
            TutorialStep(
                targetId = expandedBearingBoxTarget,
                title = "Bearing Box",
                body = "Tap coordinates to copy.",
            ),
            TutorialStep(
                targetId = mapToolsTarget,
                title = "Menu",
                body = "Tap to open menu and continue.",
                advancesOnTargetTap = true,
            ),
            TutorialStep(
                targetId = mapMenuModesTarget,
                title = "Modes",
                body = "Enter planning or recording mode.",
            ),
            TutorialStep(
                targetId = mapMenuViewTarget,
                title = "View",
                body = "View existing recordings and plans.",
            ),
        ),
    )

    val plan = TutorialDefinition(
        id = TutorialId("plan"),
        route = TutorialRoute.PLAN,
        steps = listOf(
            TutorialStep(planPaletteTarget, "Planning Mode", "Quick tutorial."),
            TutorialStep(planToolRowTarget, "Tools", "Select a tool or shape."),
            TutorialStep(planLineToolTarget, "Line Tool", "Tap to add points."),
            TutorialStep(
                planLineToolTarget,
                "Line Tool Freehand",
                "Hold end point or initial point to enter freehand mode.",
            ),
            TutorialStep(
                planInfoTarget,
                "Info",
                "Add info and manage syncing, sharing and publishing.",
            ),
            TutorialStep(
                planPickerTarget,
                "Picker",
                "Open, import, or export plans; create a new plan.",
            ),
            TutorialStep(
                planCanvasTarget,
                "Go Share!",
                "Mark up the map and share with friends or community.",
            ),
        ),
    )

    val mainMenu = TutorialDefinition(
        id = TutorialId("main_menu"),
        route = TutorialRoute.MAIN_MENU,
        steps = listOf(
            TutorialStep(
                targetId = null,
                title = "Welcome to Yama Maps",
                body = "山",
                presentation = TutorialStepPresentation.CARD_ONLY,
            ),
            TutorialStep(
                targetId = mainMenuRegionsListTarget,
                title = "Yama Maps Regions",
                body = "Our high detail custom curated maps for smaller regions.",
            ),
            TutorialStep(
                targetId = mainMenuRegionsListTarget,
                title = "Mapbox Regions",
                body = "These are the standard maps for larger regions.",
            ),
            TutorialStep(
                targetId = mainMenuCommunityTarget,
                title = "Community Data",
                body = "See what plans and guides have been created and contribute your own.",
            ),
        ),
    )

    val all = listOf(mainMenu, mapBasics, plan)
}
