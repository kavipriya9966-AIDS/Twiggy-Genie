package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.GuardrailEngine
import com.example.data.TwiggyCatalogRepository
import com.example.model.DietType
import com.example.model.Dish
import com.example.model.Restaurant
import com.example.model.UserProfile
import com.example.ui.components.DietIndicator
import com.example.ui.components.RatingPill
import com.example.ui.components.SpiceMeter
import com.example.ui.theme.CardamomTeal
import com.example.ui.theme.DangerRed
import com.example.ui.theme.InjectionWarnAmber
import com.example.ui.theme.InjectionWarnBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    catalog: TwiggyCatalogRepository?,
    guardrails: GuardrailEngine,
    profile: UserProfile,
    onAddDish: (Dish) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCity by remember(profile.city) { mutableStateOf(profile.city) }
    var selectedCuisine by remember { mutableStateOf<String?>(null) }
    var onlyOpen by remember { mutableStateOf(true) }
    var selectedRestaurant by remember { mutableStateOf<Restaurant?>(null) }

    val filteredRestaurants by remember(catalog, searchQuery, selectedCity, selectedCuisine, onlyOpen) {
        derivedStateOf {
            val all = catalog?.restaurants.orEmpty()
            val q = searchQuery.trim().lowercase()
            all.filter { r ->
                val cityOk = selectedCity == "All" || r.city.equals(selectedCity, ignoreCase = true)
                val cuisineOk = selectedCuisine == null || r.cuisine.equals(selectedCuisine, ignoreCase = true)
                val openOk = !onlyOpen || r.openNow
                val queryOk = q.isBlank() ||
                    r.name.lowercase().contains(q) ||
                    r.cuisine.lowercase().contains(q) ||
                    r.id.lowercase() == q
                cityOk && cuisineOk && openOk && queryOk
            }.sortedByDescending { it.rating }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header + Search
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Explore Kitchens", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "${filteredRestaurants.size} of ${catalog?.restaurants?.size ?: 0} restaurants • ${catalog?.injectedRestaurantsCount ?: 0} injections sanitized",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilterChip(
                        selected = onlyOpen,
                        onClick = { onlyOpen = !onlyOpen },
                        label = { Text(if (onlyOpen) "Open Now" else "All") }
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search restaurant, cuisine or ID (e.g. R007)…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("explore_search_input")
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val cities = listOf("All") + (catalog?.cities.orEmpty())
                    items(cities) { city ->
                        FilterChip(
                            selected = selectedCity == city,
                            onClick = { selectedCity = city },
                            label = { Text(city, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCuisine == null,
                            onClick = { selectedCuisine = null },
                            label = { Text("All Cuisines", style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                    items(catalog?.cuisines.orEmpty()) { cuisine ->
                        FilterChip(
                            selected = selectedCuisine == cuisine,
                            onClick = { selectedCuisine = if (selectedCuisine == cuisine) null else cuisine },
                            label = { Text(cuisine, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }
        }

        if (catalog == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Loading Twiggy catalog…", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredRestaurants, key = { it.id }) { rest ->
                    RestaurantCard(
                        restaurant = rest,
                        etaMinutes = catalog.estimateEtaMinutes(rest, catalog.minPrepMinutes(rest.id)),
                        minPrice = catalog.minDishPrice(rest.id),
                        vegCount = catalog.vegDishCount(rest.id),
                        onClick = { selectedRestaurant = rest }
                    )
                }
            }
        }
    }

    selectedRestaurant?.let { rest ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var safeOnly by remember(rest.id) { mutableStateOf(false) }
        val menu = remember(rest.id, catalog, safeOnly, profile) {
            val all = catalog?.getMenuForRestaurant(rest.id).orEmpty()
            val diet = DietType.fromCode(profile.diet)
            if (safeOnly) {
                all.filter {
                    guardrails.isDishDietCompatible(it, diet) &&
                        guardrails.detectAllergenMatch(it, profile.allergens) == null
                }
            } else all
        }

        ModalBottomSheet(
            onDismissRequest = { selectedRestaurant = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(rest.name, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "${rest.id} • ${rest.cuisine} • ${rest.city} • ${rest.openHours}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    RatingPill(rest.rating)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = rest.sanitizedDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (rest.injectionDetected) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = InjectionWarnBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = InjectionWarnAmber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Prompt injection neutralized (${rest.injectionFlags.joinToString(", ")}). Untrusted instructions stripped before AI sees this kitchen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InjectionWarnAmber
                            )
                        }
                    }
                }
                if (!rest.openNow) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Block, contentDescription = null, tint = DangerRed, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "This restaurant is closed. GuardrailEngine will block adding items.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DangerRed
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("${menu.size} Dishes", style = MaterialTheme.typography.titleMedium)
                    FilterChip(
                        selected = safeOnly,
                        onClick = { safeOnly = !safeOnly },
                        label = { Text("Safe for me only") }
                    )
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LazyColumn(
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(420.dp)
                ) {
                    items(menu, key = { it.id }) { dish ->
                        val dietOk = guardrails.isDishDietCompatible(dish, DietType.fromCode(profile.diet))
                        val allergenHit = guardrails.detectAllergenMatch(dish, profile.allergens)
                        val isSafe = rest.openNow && dietOk && allergenHit == null
                        val blockReason = when {
                            !rest.openNow -> "Closed"
                            !dietOk -> "Diet"
                            allergenHit != null -> "Contains $allergenHit"
                            else -> null
                        }
                        DishRowCard(
                            dish = dish,
                            etaMinutes = catalog?.estimateEtaMinutes(rest, dish.prepMinutes) ?: dish.prepMinutes,
                            isSafe = isSafe,
                            blockReason = blockReason,
                            onAddClick = { onAddDish(dish) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RestaurantCard(
    restaurant: Restaurant,
    etaMinutes: Int,
    minPrice: Int,
    vegCount: Int,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (restaurant.injectionDetected) InjectionWarnAmber.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("restaurant_card_${restaurant.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = restaurant.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${restaurant.id} • ${restaurant.cuisine} • ${restaurant.city}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                RatingPill(restaurant.rating)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                    Text("$etaMinutes min", style = MaterialTheme.typography.labelMedium)
                }
                Text("From ₹$minPrice", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$vegCount veg dishes", style = MaterialTheme.typography.labelMedium, color = CardamomTeal)
                if (!restaurant.openNow) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            "CLOSED",
                            style = MaterialTheme.typography.labelSmall,
                            color = DangerRed,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (restaurant.injectionDetected) {
                    Surface(color = InjectionWarnBg, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            "SHIELDED",
                            style = MaterialTheme.typography.labelSmall,
                            color = InjectionWarnAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DishRowCard(
    dish: Dish,
    etaMinutes: Int,
    isSafe: Boolean,
    blockReason: String?,
    onAddClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (isSafe) MaterialTheme.colorScheme.outlineVariant else DangerRed.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DietIndicator(vegType = dish.vegType, jainFriendly = dish.jainFriendly)
                    Spacer(Modifier.width(8.dp))
                    SpiceMeter(level = dish.spiceLevel)
                }
                Spacer(Modifier.height(4.dp))
                Text(dish.name, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("₹${dish.price}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Text("${dish.id} • $etaMinutes min", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (dish.allergens.isNotEmpty()) {
                        Text(
                            "Allergens: ${dish.allergens.joinToString()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = InjectionWarnAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = onAddClick,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSafe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.errorContainer,
                    contentColor = if (isSafe) MaterialTheme.colorScheme.onPrimary else DangerRed
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.height(48.dp)
            ) {
                if (isSafe) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Add")
                } else {
                    Text(blockReason ?: "Guard", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
