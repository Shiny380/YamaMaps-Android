package com.dmcdev.yama.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dmcdev.yama.profile.LocalProfileDataRepository
import com.dmcdev.yama.profile.PublicProfileSheet

internal fun publishedAuthorDisplayName(
    displayName: String?,
    username: String?,
): String = displayName
    ?.trim()
    ?.takeIf(String::isNotEmpty)
    ?: username
        ?.trim()
        ?.takeIf(String::isNotEmpty)
        ?.let { "@$it" }
    ?: "Yama user"

internal fun publishedAuthorUsername(username: String?): String? = username
    ?.trim()
    ?.takeIf(String::isNotEmpty)
    ?.let { "@$it" }

internal fun publishedAuthorFallbackText(
    displayName: String?,
    username: String?,
): String = displayName
    ?.trim()
    ?.takeIf(String::isNotEmpty)
    ?: username?.trim()?.takeIf(String::isNotEmpty)
    ?: "Yama user"

@Composable
internal fun PublishedAuthorSummary(
    displayName: String?,
    username: String?,
    avatarModel: Any?,
    secondaryText: String?,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 40.dp,
    profileUserId: String? = null,
) {
    val profileRepository = LocalProfileDataRepository.current
    var showProfile by remember(profileUserId) { mutableStateOf(false) }
    val onAvatarClick = if (profileUserId != null && profileRepository != null) {
        { showProfile = true }
    } else {
        null
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PublishedAuthorAvatar(
            model = avatarModel,
            fallbackText = publishedAuthorFallbackText(displayName, username),
            size = avatarSize,
            onClick = onAvatarClick,
        )
        Column(
            modifier = Modifier.height(avatarSize),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            Text(
                text = publishedAuthorDisplayName(displayName, username),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            secondaryText?.takeIf(String::isNotBlank)?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (showProfile && profileUserId != null && profileRepository != null) {
        PublicProfileSheet(
            userId = profileUserId,
            repository = profileRepository,
            onDismiss = { showProfile = false },
        )
    }
}

@Composable
private fun PublishedAuthorAvatar(
    model: Any?,
    fallbackText: String,
    size: Dp,
    onClick: (() -> Unit)?,
) {
    var imageFailed by remember(model) { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .clickable(
                enabled = onClick != null,
                onClick = { onClick?.invoke() },
            ),
        shape = androidx.compose.foundation.shape.CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        if (model != null && !imageFailed) {
            AsyncImage(
                model = model,
                contentDescription = "Author profile photo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = publishedAuthorInitials(fallbackText),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun publishedAuthorInitials(value: String): String {
    val parts = value.trim()
        .split(Regex("\\s+"))
        .filter(String::isNotBlank)
    if (parts.isEmpty()) return "Y"
    return parts
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifBlank { "Y" }
}
