package com.dmcdev.yama.intro

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import com.dmcdev.yama.resolveExternalUrl
import com.dmcdev.yama.website_roadmap_url
import kotlinx.coroutines.launch

private const val INTRO_PAGE_COUNT = 8
private val INTRO_DIALOG_HEIGHT = 550.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IntroductionDialog(
    isCompleting: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(pageCount = { INTRO_PAGE_COUNT })
    val coroutineScope = rememberCoroutineScope()
    val dialogHeight = INTRO_DIALOG_HEIGHT.coerceAtMost(
        LocalConfiguration.current.screenHeightDp.dp * 0.9f,
    )

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .height(dialogHeight),
                shape = MaterialTheme.shapes.extraLarge,
                tonalElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(top = 24.dp, bottom = 8.dp),
                ) {
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalPager(
                        state = pagerState,
                        userScrollEnabled = !isCompleting,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 24.dp),
                    ) { page ->
                        IntroductionPage(page = page)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, top = 12.dp, end = 24.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }
                            },
                            enabled = pagerState.currentPage > 0 && !isCompleting,
                        ) {
                            Text("Back")
                        }
                        IntroPageIndicators(
                            currentPage = pagerState.currentPage,
                            pageCount = pagerState.pageCount,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                if (isLastIntroPage(pagerState.currentPage, pagerState.pageCount)) {
                                    onDone()
                                } else {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                    }
                                }
                            },
                            enabled = !isCompleting,
                        ) {
                            Text(
                                if (isCompleting) {
                                    "Saving..."
                                } else {
                                    resolveIntroPrimaryButtonLabel(
                                        currentPage = pagerState.currentPage,
                                        pageCount = pagerState.pageCount,
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroPageIndicators(
    currentPage: Int,
    pageCount: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { pageIndex ->
            val color = if (pageIndex == currentPage) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            }
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(if (pageIndex == currentPage) 10.dp else 8.dp)
                    .background(color = color, shape = CircleShape),
            )
        }
    }
}

@Composable
private fun IntroductionPage(page: Int) {
    when (page) {
        0 -> IntroductionPageWelcome()
        1 -> IntroductionPageRegions()
        2 -> IntroductionPageBearingBox()
        3 -> IntroductionPageRecord()
        4 -> IntroductionPagePlan1()
        5 -> IntroductionPagePlan2()
        6 -> IntroductionPagePlan3()
        else -> IntroductionPageComplete()
    }
}

@Composable
private fun IntroductionPageWelcome() {
    IntroductionPageLayout(
        title = "Welcome to Yama Maps! 山",
        description = "A quick intro before you explore.",
        bullets = listOf(
            "This is not just another MapBox app with a different skin",
            "Better planning and tracking tools",
            "Higher detail, custom curated maps",
            "Community info",
        ),
    )
}

@Composable
private fun IntroductionPageComplete() {
    IntroductionPageLayout(
        title = "Now go explore!",
        description = "Feel free to send me feedback in the settings page.\n\n" +
                "This goes directly to my personal email so spark up a discussion!",
        bullets = listOf(
            "Criticism, feature requests, new region request, new idea, bugs, all of it",
        ),
    ) {
        val context = LocalContext.current
        val linkColor = MaterialTheme.colorScheme.primary
        val bodyColor = MaterialTheme.colorScheme.onSurfaceVariant
        val prefix = "Check out the roadmap if you like where this is going: "
        val url = website_roadmap_url
        val annotatedText = buildAnnotatedString {
            append(prefix)
            pushStringAnnotation(tag = "URL", annotation = url)
            withStyle(
                style = SpanStyle(
                    color = linkColor,
                    textDecoration = TextDecoration.Underline,
                ),
            ) {
                append(url)
            }
            pop()
        }

        ClickableText(
            text = annotatedText,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyLarge.copy(
                color = bodyColor,
            ),
            onClick = { offset ->
                annotatedText
                    .getStringAnnotations(tag = "URL", start = offset, end = offset)
                    .firstOrNull()
                    ?.let { annotation ->
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    resolveExternalUrl(annotation.item).toUri(),
                                ),
                            )
                        }
                    }
            },
        )
    }
}

@Composable
private fun IntroductionPageBearingBox() {
    IntroductionPageLayout(
        title = "Bearing Box",
        description = "The info box up the top of the map",
        bullets = listOf(
            "Tap to expand and collapse",
            "Tap coordinates to copy them",
            "Your location info",
            "Crosshair location info",
            "Bearing"
        ),
    )
}

@Composable
private fun IntroductionPageRegions() {
    IntroductionPageLayout(
        title = "Regions and Maps",
        description = "Browse available custom curated region maps.\n\n" +
                "Or simply explore the world.",
        bullets = listOf(
            "Best available elevation data",
            "See your area in the highest available detail",
            "All the visual layers you need for your trips",
            "Local styles available",
            "Download for offline",
        ),
    )
}

@Composable
private fun IntroductionPageRecord() {
    IntroductionPageLayout(
        title = "Record",
        description = "Standard record a route tools with stats",
        bullets = listOf(
            "Import/Export",
            "Elevation graph",
            "Live stats"
        ),
    )
}

@Composable
private fun IntroductionPagePlan1() {
    IntroductionPageLayout(
        title = "Plan",
        description = "Enter planning mode and scribble the map to your hearts content",
        bullets = listOf(
            "POIs",
            "Line tool: Straight + Freehand + Live track",
            "Shape tools: Polygon, Rectangle, Ellipse",
            "Eraser",
            "Color code everything",
            "Tap on drawings again to edit them",
            "Notes, notes, notes",
        ),
    )
}

@Composable
private fun IntroductionPagePlan2() {
    IntroductionPageLayout(
        title = "Plan  |  Line tool",
        description = "How to use my favourite tool",
        bullets = listOf(
            "Place points by tapping the map",
            "Enter freehand mode by holding the first tap or last point before dragging",
            "Move points by dragging them",
            "Continue/edit an existing line by selecting the line and holding either of the end points",
            "See the elevation graph",
        ),
    )
}

@Composable
private fun IntroductionPagePlan3() {
    IntroductionPageLayout(
        title = "Plan  |  Line tool",
        description = "Track your distance along a line",
        bullets = listOf(
            "Select a line and click track",
            "Top bearing box will show your distance to both start + end points",
        ),
    )
}

@Composable
private fun IntroductionPageLayout(
    title: String,
    description: String,
    bullets: List<String>,
    content: @Composable () -> Unit? = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(32.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(start = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            bullets.forEach { bullet ->
                Text(
                    text = "• $bullet",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Start,
                )
            }
        }
        content()
    }
}

internal fun isLastIntroPage(currentPage: Int, pageCount: Int): Boolean {
    return pageCount > 0 && currentPage == pageCount - 1
}

internal fun resolveIntroPrimaryButtonLabel(currentPage: Int, pageCount: Int): String {
    return if (isLastIntroPage(currentPage, pageCount)) "Done" else "Next"
}

internal fun shouldRenderIntroductionDialog(
    showIntroductionDialog: Boolean,
    hasExternalConfirm: Boolean,
    hasCanvasCloseDialog: Boolean,
    hasCanvasSaveDialog: Boolean,
): Boolean {
    return showIntroductionDialog &&
            !hasExternalConfirm &&
            !hasCanvasCloseDialog &&
            !hasCanvasSaveDialog
}
