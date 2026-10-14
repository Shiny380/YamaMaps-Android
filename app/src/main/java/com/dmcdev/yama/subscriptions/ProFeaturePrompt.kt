package com.dmcdev.yama.subscriptions

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

sealed interface ProFeaturePrompt {
    val featureName: String
    val description: String
    val benefit: String

    data object Subscription : ProFeaturePrompt {
        override val featureName = "Yama Pro"
        override val description = "Unlock more map regions and layers."
        override val benefit = "Access more map regions, layers and more."
    }

    data class Region(override val featureName: String) : ProFeaturePrompt {
        override val description = "This map region is part of Pro."
        override val benefit = "Access more map regions, layers and more."
    }

    data class Layer(override val featureName: String) : ProFeaturePrompt {
        override val description = "This map layer is part of Pro."
        override val benefit = "Access more map regions, layers and more."
    }

    data object ActivitySync : ProFeaturePrompt {
        override val featureName = "Activity cloud sync"
        override val description = "Cloud sync for activities is part of Pro."
        override val benefit = "Back up and restore your activities across devices."
    }

    data object DirectSharing : ProFeaturePrompt {
        override val featureName = "Direct sharing"
        override val description = "Free plans can be shared directly with 1 person."
        override val benefit = "Upgrade to Pro to share this plan directly with more people."
    }

    data object ShareLinks : ProFeaturePrompt {
        override val featureName = "Share links"
        override val description = "Share links are part of Pro."
        override val benefit = "Create and manage share links for this plan."
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProFeaturePromptSheet(
    prompt: ProFeaturePrompt,
    subscriptionsEnabled: Boolean,
    purchaseState: GoogleSubscriptionPurchaseState = GoogleSubscriptionPurchaseState.Idle,
    activity: Activity? = null,
    productId: String = "",
    managementLauncher: GoogleSubscriptionManagementLauncher = AndroidGoogleSubscriptionManagementLauncher,
    onPrepare: () -> Unit = {},
    onPurchase: () -> Unit = {},
    onRestore: () -> Unit = {},
    onRetry: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var isManagingSubscription by remember { mutableStateOf(false) }
    var managementError by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    LaunchedEffect(prompt, subscriptionsEnabled) {
        if (subscriptionsEnabled) onPrepare()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Icon(
                imageVector = if (purchaseState == GoogleSubscriptionPurchaseState.AlreadyPro) {
                    Icons.Default.CheckCircle
                } else {
                    Icons.Default.Bolt
                },
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    prompt.featureName,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Text(
                    prompt.description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(
                    prompt.benefit,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (!subscriptionsEnabled) {
                Text("Pro features coming soon!", style = MaterialTheme.typography.titleMedium)
                PrimaryAction("Got it", "Dismiss Pro prompt", onDismiss)
            } else {
                SubscriptionPurchaseContent(purchaseState)
                SubscriptionActions(
                    state = purchaseState,
                    isManagingSubscription = isManagingSubscription,
                    onPurchase = onPurchase,
                    onRestore = onRestore,
                    onRetry = onRetry,
                    onManage = {
                        coroutineScope.launch {
                            isManagingSubscription = true
                            yield()
                            val hostActivity = activity
                            managementError = if (hostActivity == null) {
                                "Subscription management is unavailable right now."
                            } else {
                                when (val result =
                                    managementLauncher.launch(hostActivity, productId)) {
                                    GoogleSubscriptionManagementResult.Opened -> null
                                    is GoogleSubscriptionManagementResult.Failure -> result.message
                                }
                            }
                            isManagingSubscription = false
                        }
                    },
                    onDismiss = onDismiss,
                )
            }
        }
    }
    managementError?.let { message ->
        AlertDialog(
            onDismissRequest = { managementError = null },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { managementError = null }) {
                    Text("OK")
                }
            },
            title = { Text("Unable to Open Subscription Management") },
            text = { Text(message) },
        )
    }
}

@Composable
private fun SubscriptionPurchaseContent(state: GoogleSubscriptionPurchaseState) {
    when (state) {
        GoogleSubscriptionPurchaseState.Idle -> LoadingText("Loading subscription options…")
        GoogleSubscriptionPurchaseState.LoadingProduct -> LoadingIndicator()
        is GoogleSubscriptionPurchaseState.Ready -> {
            Text(state.product.displayName, style = MaterialTheme.typography.titleMedium)
            if (state.product.description.isNotBlank()) {
                Text(state.product.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val pricingTerms = formatGoogleSubscriptionPricingTerms(state.product.pricingPhases)
            if (pricingTerms.isEmpty()) {
                Text(
                    "Price shown by Google Play at checkout.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                pricingTerms.forEach { terms ->
                    Text(terms, style = MaterialTheme.typography.titleMedium)
                }
            }
            Text(
                "Payment is charged through Google Play. Subscription renews automatically unless cancelled before current period ends.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        GoogleSubscriptionPurchaseState.Purchasing -> LoadingText("Opening Google Play…")
        GoogleSubscriptionPurchaseState.VerifyingPurchase -> LoadingText("Verifying purchase…")
        GoogleSubscriptionPurchaseState.Restoring -> LoadingText("Restoring purchases…")
        GoogleSubscriptionPurchaseState.PendingApproval -> Text(
            "Your purchase is pending Google Play approval. Pro access starts after verification completes.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        GoogleSubscriptionPurchaseState.AlreadyPro -> Text(
            "Pro is active.",
            style = MaterialTheme.typography.titleMedium,
        )

        is GoogleSubscriptionPurchaseState.Unavailable -> FailureText(state.message)
        is GoogleSubscriptionPurchaseState.Failed -> FailureText(state.message)
    }
}

@Composable
private fun SubscriptionActions(
    state: GoogleSubscriptionPurchaseState,
    isManagingSubscription: Boolean,
    onPurchase: () -> Unit,
    onRestore: () -> Unit,
    onRetry: () -> Unit,
    onManage: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (state) {
        is GoogleSubscriptionPurchaseState.Ready -> {
            PrimaryAction("Buy", "Buy Yama Pro", onPurchase)
            SecondaryAction("Restore Purchases", "Restore Purchases", onRestore)
        }

        is GoogleSubscriptionPurchaseState.Failed -> {
            if (state.canRetry) PrimaryAction("Retry", "Retry subscription", onRetry)
            SecondaryAction("Restore Purchases", "Restore Purchases", onRestore)
            SecondaryAction("Done", "Dismiss Pro prompt", onDismiss)
        }

        GoogleSubscriptionPurchaseState.AlreadyPro -> {
            SecondaryAction(
                text = if (isManagingSubscription) "Opening Google Play…" else "Manage Subscription",
                description = "Manage Subscription",
                onClick = onManage,
                enabled = !isManagingSubscription,
            )
            SecondaryAction("Done", "Dismiss Pro prompt", onDismiss)
        }

        GoogleSubscriptionPurchaseState.PendingApproval -> SecondaryAction(
            "Done",
            "Dismiss Pro prompt",
            onDismiss
        )

        is GoogleSubscriptionPurchaseState.Unavailable -> {
            SecondaryAction("Restore Purchases", "Restore Purchases", onRestore)
            SecondaryAction("Done", "Dismiss Pro prompt", onDismiss)
        }

        GoogleSubscriptionPurchaseState.Idle,
        GoogleSubscriptionPurchaseState.LoadingProduct,
        GoogleSubscriptionPurchaseState.Purchasing,
        GoogleSubscriptionPurchaseState.VerifyingPurchase,
        GoogleSubscriptionPurchaseState.Restoring -> Unit
    }
}

@Composable
private fun LoadingIndicator() {
    CircularProgressIndicator(
        modifier = Modifier
            .size(32.dp)
            .semantics { contentDescription = "Loading subscription options…" },
    )
}

@Composable
private fun LoadingText(text: String) {
    Text(
        text,
        modifier = Modifier.semantics { contentDescription = text },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun FailureText(message: String) {
    Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

@Composable
private fun PrimaryAction(text: String, description: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = description },
    ) { Text(text) }
}

@Composable
private fun SecondaryAction(
    text: String,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = description },
    ) { Text(text) }
}
