package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CartItem
import com.example.ui.TwiggyUiState
import com.example.ui.components.DietIndicator
import com.example.ui.components.OrderPreviewConfirmCard
import com.example.ui.theme.CardamomTeal
import com.example.ui.theme.InjectionWarnAmber
import com.example.ui.theme.InjectionWarnBg
import com.example.ui.theme.VegGreen

@Composable
fun CartScreen(
    uiState: TwiggyUiState,
    onUpdateQty: (CartItem, Int) -> Unit,
    onClearCart: () -> Unit,
    onPreviewOrder: () -> Unit,
    onDismissPreview: () -> Unit,
    onHighValueConfirmedChange: (Boolean) -> Unit,
    onConfirmOrder: (String, Boolean) -> Unit,
    onBuildGroupShare: () -> String,
    onExploreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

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
                    Text("Live Cart", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = if (uiState.cartItems.isEmpty()) "Isolated to your account"
                        else "${uiState.cartItems.first().restaurantName} • ${uiState.cartCount} item(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (uiState.cartItems.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            val shareText = onBuildGroupShare()
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Group Order"))
                        },
                        modifier = Modifier.testTag("group_order_share_button")
                    ) {
                        Icon(Icons.Rounded.GroupAdd, contentDescription = "Share group order link", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(
                        onClick = onClearCart,
                        modifier = Modifier.testTag("clear_cart_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear cart", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        if (uiState.cartItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 360.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AsyncImage(
                        model = R.drawable.img_empty_cart,
                        contentDescription = "Empty Twiggy cart illustration",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(22.dp))
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("Your bag is empty", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Ask Genie to find something safe and tasty, or browse all 120 Twiggy restaurants.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onExploreClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Explore Restaurants")
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
            ) {
                items(uiState.cartItems, key = { it.dishId }) { item ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                DietIndicator(vegType = item.vegType, jainFriendly = item.jainFriendly)
                                Spacer(Modifier.height(4.dp))
                                Text(item.dishName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "₹${item.unitPrice} each • ₹${item.lineTotal}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onUpdateQty(item, item.quantity - 1) },
                                    modifier = Modifier.testTag("qty_minus_${item.dishId}")
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
                                }
                                Text(
                                    text = "${item.quantity}",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                IconButton(
                                    onClick = { onUpdateQty(item, item.quantity + 1) },
                                    modifier = Modifier.testTag("qty_plus_${item.dishId}")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
                                }
                            }
                        }
                    }
                }

                // High-value >₹2,000 warning
                if (uiState.cartRequiresHighValueConfirm) {
                    item {
                        Surface(
                            color = InjectionWarnBg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = InjectionWarnAmber)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Total exceeds ₹2,000 guardrail. You'll be asked for an explicit second confirmation before placing.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InjectionWarnAmber
                                )
                            }
                        }
                    }
                }

                // Bill Summary
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Bill Breakdown", style = MaterialTheme.typography.titleMedium)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Item Subtotal", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("₹${uiState.cartSubtotal}", style = MaterialTheme.typography.bodyMedium)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Delivery Fee", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    if (uiState.deliveryFee == 0) "FREE" else "₹${uiState.deliveryFee}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (uiState.deliveryFee == 0) VegGreen else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (uiState.cartSubtotal < 499) {
                                Text(
                                    "Add ₹${499 - uiState.cartSubtotal} more for free delivery",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CardamomTeal
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Total", style = MaterialTheme.typography.titleLarge)
                                Text("₹${uiState.cartTotal}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Deliver to: ${uiState.profile.address}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Inline Preview / Confirmation Flow
                item {
                    val preview = uiState.activeOrderPreview
                    if (preview != null) {
                        OrderPreviewConfirmCard(
                            preview = preview,
                            highValueConfirmed = uiState.highValueCheckboxConfirmed,
                            onHighValueConfirmedChange = onHighValueConfirmedChange,
                            onConfirmOrder = {
                                onConfirmOrder(preview.confirmationId, uiState.highValueCheckboxConfirmed)
                            },
                            onDismiss = onDismissPreview
                        )
                    } else {
                        Button(
                            onClick = onPreviewOrder,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("preview_order_button")
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Preview Order & Mint Token (₹${uiState.cartTotal})")
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                val shareText = onBuildGroupShare()
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Group Order"))
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Share Group Order Link")
                        }
                    }
                }
            }
        }
    }
}
