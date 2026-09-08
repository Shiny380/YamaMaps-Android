package com.dmcdev.yama.cloud

internal data class PendingTransientMapOpenRequest(
    val requestToken: Int,
    val target: TransientMapOpenTarget,
)

internal sealed interface TransientMapOpenTarget {
    val regionId: String

    data class Plan(
        val plan: TransientPlan,
    ) : TransientMapOpenTarget {
        override val regionId: String = plan.regionId
    }

    data class Activity(
        val activity: TransientActivity,
    ) : TransientMapOpenTarget {
        override val regionId: String = requireNotNull(activity.route.regionMetadata?.regionId)
    }
}

internal fun resolvePendingTransientMapOpenRequest(
    request: PendingTransientMapOpenRequest?,
    activeCanvasRegionId: String?,
    activeRecordingRegionId: String?,
): TransientMapOpenTarget? {
    request ?: return null
    return request.target.takeIf { target ->
        when (target) {
            is TransientMapOpenTarget.Plan -> activeCanvasRegionId == target.regionId
            is TransientMapOpenTarget.Activity -> activeRecordingRegionId == target.regionId
        }
    }
}
