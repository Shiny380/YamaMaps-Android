package com.dmcdev.yama.cloud

import com.dmcdev.yama.draw.MapDrawing
import com.dmcdev.yama.record.RecordedRoute

/** Downloaded cloud content kept only for current map session. */
internal data class TransientPlan(
    val cloudDocumentId: String,
    val regionId: String,
    val title: String,
    val notes: String,
    val drawings: List<MapDrawing>,
)

/** Downloaded cloud content kept only for current map session. */
internal data class TransientActivity(
    val cloudActivityId: String,
    val route: RecordedRoute,
)
