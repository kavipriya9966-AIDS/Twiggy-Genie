package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.OrderRecord
import com.example.model.OrderStatus
import com.example.ui.TwiggyUiState
import com.example.ui.theme.CardamomTeal
import com.example.ui.theme.DangerRed
import com.example.ui.theme.VegGreen

private val lifecycleSteps = listOf(
    OrderStatus.PLACED,
    OrderStatus.ACCEPTED,
    OrderStatus.PREPARING,
    OrderStatus.OUT_FOR_DELIVERY,
    OrderStatus.DELIVERED
)

@Composable
fun OrdersScreen(
    uiState: TwiggyUiState,
    onAdvanceOrder: (OrderRecord) -> Unit,
    onCancelOrder: (OrderRecord) -> Unit,
    onReorder: (OrderRecord) -> Unit,
    onToggleAutoSim: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live Orders", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "${uiState.orders.size} order(s) • Real-time simulator",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-sim", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = uiState.autoSimulateOrders,
                        onCheckedChange = onToggleAutoSim,
                        modifier = Modifier.testTag("auto_simulate_switch")
                    )
                }
            }
        }

        if (uiState.orders.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(
                        Icons.Rounded.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("No orders yet", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Place an order via Genie or Cart to watch live PLACED → DELIVERED updates pushed into chat.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
            ) {
                items(uiState.orders, key = { it.id.ifBlank { it.orderNumber } }) { order ->
                    OrderLifecycleCard(
                        order = order,
                        onAdvance = { onAdvanceOrder(order) },
                        onCancel = { onCancelOrder(order) },
                        onReorder = { onReorder(order) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderLifecycleCard(
    order: OrderRecord,
    onAdvance: () -> Unit,
    onCancel: () -> Unit,
    onReorder: () -> Unit
) {
    val status = order.statusEnum
    val isCancelled = status == OrderStatus.CANCELLED
    val isDelivered = status == OrderStatus.DELIVERED
    val progress = when (status) {
        OrderStatus.PLACED -> 0.15f
        OrderStatus.ACCEPTED -> 0.35f
        OrderStatus.PREPARING -> 0.60f
        OrderStatus.OUT_FOR_DELIVERY -> 0.85f
        OrderStatus.DELIVERED -> 1f
        OrderStatus.CANCELLED -> 0f
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            1.dp,
            when {
                isCancelled -> DangerRed.copy(alpha = 0.35f)
                isDelivered -> VegGreen.copy(alpha = 0.4f)
                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            }
        ),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when {
                        isCancelled -> Icons.Rounded.Cancel
                        isDelivered -> Icons.Rounded.CheckCircle
                        else -> Icons.Rounded.LocalShipping
                    },
                    contentDescription = null,
                    tint = when {
                        isCancelled -> DangerRed
                        isDelivered -> VegGreen
                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("${order.orderNumber} • ${order.restaurantName}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${status.label}" + if (!status.isTerminal) " • ETA ~${order.etaMinutes} min" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            isCancelled -> DangerRed
                            isDelivered -> VegGreen
                            else -> CardamomTeal
                        }
                    )
                }
                Text("₹${order.total}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = order.itemsSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Token: ${order.confirmationId} • ${order.deliveryAddress}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!isCancelled) {
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = if (isDelivered) VegGreen else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    lifecycleSteps.forEach { step ->
                        val reached = status.stepIndex >= step.stepIndex
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (reached) {
                                            if (isDelivered) VegGreen else MaterialTheme.colorScheme.primary
                                        } else MaterialTheme.colorScheme.outlineVariant
                                    )
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = when (step) {
                                    OrderStatus.PLACED -> "Placed"
                                    OrderStatus.ACCEPTED -> "Accept"
                                    OrderStatus.PREPARING -> "Prep"
                                    OrderStatus.OUT_FOR_DELIVERY -> "Rider"
                                    OrderStatus.DELIVERED -> "Done"
                                    OrderStatus.CANCELLED -> ""
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (reached) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (status == step) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (!status.isTerminal) {
                    Button(
                        onClick = onAdvance,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("advance_order_button")
                    ) {
                        Icon(Icons.Rounded.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Next Stage")
                    }
                    if (status.isCancellable) {
                        OutlinedButton(
                            onClick = onCancel,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cancel_order_button")
                        ) {
                            Text("Cancel", color = DangerRed)
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onReorder,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reorder Usual")
                    }
                }
            }
        }
    }
}
