package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.CartScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.GenieScreen
import com.example.ui.screens.OrdersScreen
import com.example.ui.screens.ProfileEvalsScreen

enum class TwiggyTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    GENIE("Genie", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "tab_genie"),
    EXPLORE("Explore", Icons.Rounded.Restaurant, Icons.Outlined.Restaurant, "tab_explore"),
    CART("Cart", Icons.Rounded.ShoppingBag, Icons.Outlined.ShoppingBag, "tab_cart"),
    ORDERS("Orders", Icons.Rounded.LocalShipping, Icons.Outlined.LocalShipping, "tab_orders"),
    SAFETY("Safety", Icons.Rounded.Shield, Icons.Outlined.Shield, "tab_safety")
}

@Composable
fun TwiggyAppShell(
    viewModel: TwiggyViewModel,
    onSignOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var currentTab by remember { mutableStateOf(TwiggyTab.GENIE) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Return to Genie home tab on back press from secondary tabs
    BackHandler(enabled = currentTab != TwiggyTab.GENIE) {
        currentTab = TwiggyTab.GENIE
    }

    LaunchedEffect(uiState.snackMessage) {
        uiState.snackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnack()
        }
    }

    uiState.errorMessage?.let { err ->
        AlertDialog(
            onDismissRequest = { viewModel.clearError() },
            title = { Text("Guardrail Notice") },
            text = { Text(err) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearError() }) {
                    Text("Got it")
                }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val screenContent: @Composable (Modifier) -> Unit = { contentMod ->
            when (currentTab) {
                TwiggyTab.GENIE -> GenieScreen(
                    uiState = uiState,
                    onSendMessage = { text, speak -> viewModel.sendGenieMessage(text, speak) },
                    onConfirmOrder = { confId, highVal ->
                        viewModel.confirmAndPlaceOrder(confId, highVal) {
                            currentTab = TwiggyTab.ORDERS
                        }
                    },
                    onDismissPreview = viewModel::dismissOrderPreview,
                    onHighValueConfirmedChange = viewModel::setHighValueConfirmed,
                    onToggleTts = viewModel::toggleTts,
                    onSetListening = viewModel::setListening,
                    onClearChat = viewModel::clearChat,
                    onOpenCart = { currentTab = TwiggyTab.CART },
                    onOpenOrders = { currentTab = TwiggyTab.ORDERS },
                    modifier = contentMod
                )
                TwiggyTab.EXPLORE -> ExploreScreen(
                    catalog = viewModel.catalog,
                    guardrails = viewModel.guardrails,
                    profile = uiState.profile,
                    onAddDish = { dish -> viewModel.addDishFromExplore(dish, 1) },
                    modifier = contentMod
                )
                TwiggyTab.CART -> CartScreen(
                    uiState = uiState,
                    onUpdateQty = viewModel::updateCartItemQuantity,
                    onClearCart = viewModel::clearEntireCart,
                    onPreviewOrder = { viewModel.previewCurrentOrder() },
                    onDismissPreview = viewModel::dismissOrderPreview,
                    onHighValueConfirmedChange = viewModel::setHighValueConfirmed,
                    onConfirmOrder = { confId, highVal ->
                        viewModel.confirmAndPlaceOrder(confId, highVal) {
                            currentTab = TwiggyTab.ORDERS
                        }
                    },
                    onBuildGroupShare = viewModel::buildGroupOrderShareText,
                    onExploreClick = { currentTab = TwiggyTab.EXPLORE },
                    modifier = contentMod
                )
                TwiggyTab.ORDERS -> OrdersScreen(
                    uiState = uiState,
                    onAdvanceOrder = viewModel::advanceActiveOrderNow,
                    onCancelOrder = viewModel::cancelOrder,
                    onReorder = { order ->
                        viewModel.reorderPastOrder(order)
                        currentTab = TwiggyTab.CART
                    },
                    onToggleAutoSim = viewModel::toggleAutoSimulate,
                    modifier = contentMod
                )
                TwiggyTab.SAFETY -> ProfileEvalsScreen(
                    uiState = uiState,
                    toolServer = viewModel.toolServer,
                    onSaveProfile = viewModel::saveProfile,
                    onRunEval = viewModel::runEvalSuite,
                    onGenerateToken = viewModel::generateMcpEvalToken,
                    onSignOut = onSignOut,
                    modifier = contentMod
                )
            }
        }

        if (useRail) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        TwiggyTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = { TabIconWithBadge(tab, selected, uiState.cartCount) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        screenContent(Modifier.fillMaxSize())
                    }
                }
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        TwiggyTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = { TabIconWithBadge(tab, selected, uiState.cartCount) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                screenContent(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(tab: TwiggyTab, selected: Boolean, cartCount: Int) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == TwiggyTab.CART && cartCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (cartCount > 9) "9+" else "$cartCount")
                }
            }
        ) {
            Icon(icon, contentDescription = tab.label)
        }
    } else {
        Icon(icon, contentDescription = tab.label)
    }
}
