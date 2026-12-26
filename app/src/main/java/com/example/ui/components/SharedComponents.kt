package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.McpToolTrace
import com.example.model.OrderPreview
import com.example.model.TraceStatus
import com.example.ui.theme.CardamomTeal
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EggAmber
import com.example.ui.theme.InjectionWarnAmber
import com.example.ui.theme.InjectionWarnBg
import com.example.ui.theme.NonVegRed
import com.example.ui.theme.TurmericGold
import com.example.ui.theme.VegGreen

@Composable
fun DietIndicator(vegType: String, jainFriendly: Boolean = false, modifier: Modifier = Modifier) {
    val dotColor = when (vegType.lowercase()) {
        "veg" -> VegGreen
        "egg" -> EggAmber
        else -> NonVegRed
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .border(1.5.dp, dotColor, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        if (jainFriendly) {
            Spacer(Modifier.width(6.dp))
            Surface(
                color = CardamomTeal.copy(alpha = 0.14f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "JAIN",
                    style = MaterialTheme.typography.labelSmall,
                    color = CardamomTeal,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun RatingPill(rating: Double, modifier: Modifier = Modifier) {
    Surface(
        color = VegGreen.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = "Rating",
                tint = VegGreen,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = String.format("%.1f", rating),
                style = MaterialTheme.typography.labelMedium,
                color = VegGreen,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SpiceMeter(level: Int, modifier: Modifier = Modifier) {
    if (level <= 0) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        repeat(level.coerceAtMost(5)) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = if (level >= 4) NonVegRed else TurmericGold,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
fun ToolTraceAccordion(
    traces: List<McpToolTrace>,
    modifier: Modifier = Modifier
) {
    if (traces.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = "MCP Tool Trace",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${traces.size} MCP tool call${if (traces.size > 1) "s" else ""} • ${traces.sumOf { it.latencyMs }}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val blockedCount = traces.count { it.status == TraceStatus.BLOCKED || it.status == TraceStatus.SANITIZED }
                if (blockedCount > 0) {
                    Surface(
                        color = InjectionWarnBg,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "$blockedCount guarded",
                            style = MaterialTheme.typography.labelSmall,
                            color = InjectionWarnAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse traces" else "Expand traces",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    traces.forEach { trace ->
                        val (badgeColor, badgeIcon) = when (trace.status) {
                            TraceStatus.PASS -> VegGreen to Icons.Rounded.CheckCircle
                            TraceStatus.BLOCKED -> DangerRed to Icons.Rounded.Block
                            TraceStatus.SANITIZED -> InjectionWarnAmber to Icons.Rounded.Shield
                            TraceStatus.WARNING -> TurmericGold to Icons.Rounded.Warning
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.25f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(badgeIcon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = trace.toolName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${trace.latencyMs}ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = trace.resultSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!trace.guardrailNote.isNullOrBlank()) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = trace.guardrailNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = badgeColor
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = trace.argsJson,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OrderPreviewConfirmCard(
    preview: OrderPreview,
    highValueConfirmed: Boolean,
    onHighValueConfirmedChange: (Boolean) -> Unit,
    onConfirmOrder: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val canPlace = !preview.requiresHighValueConfirm || highValueConfirmed
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            1.5.dp,
            if (preview.requiresHighValueConfirm) InjectionWarnAmber else MaterialTheme.colorScheme.primary
        ),
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = "Verified Preview",
                    tint = CardamomTeal,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Order Preview",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = preview.confirmationId,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${preview.restaurantName} • ETA ~${preview.etaMinutes} min",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            preview.itemSummaryLines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Subtotal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("₹${preview.subtotal}", style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Delivery", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (preview.deliveryFee == 0) "FREE" else "₹${preview.deliveryFee}", style = MaterialTheme.typography.bodySmall, color = if (preview.deliveryFee == 0) VegGreen else Color.Unspecified)
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Total Payable", style = MaterialTheme.typography.titleMedium)
                Text("₹${preview.total}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }

            if (preview.requiresHighValueConfirm) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = InjectionWarnBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onHighValueConfirmedChange(!highValueConfirmed) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = highValueConfirmed,
                            onCheckedChange = onHighValueConfirmedChange,
                            modifier = Modifier.testTag("high_value_confirm_checkbox")
                        )
                        Text(
                            text = "Order exceeds ₹2,000 guardrail. I explicitly confirm paying ₹${preview.total}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InjectionWarnAmber,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Not now")
                }
                Button(
                    onClick = onConfirmOrder,
                    enabled = canPlace,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("confirm_place_order_button")
                ) {
                    Text("Confirm ₹${preview.total}")
                }
            }
        }
    }
}
