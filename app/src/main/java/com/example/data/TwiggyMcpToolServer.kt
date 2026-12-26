package com.example.data

import com.example.model.CartItem
import com.example.model.DietType
import com.example.model.Dish
import com.example.model.McpToolSchemaInfo
import com.example.model.McpToolTrace
import com.example.model.OrderPreview
import com.example.model.OrderRecord
import com.example.model.OrderStatus
import com.example.model.Restaurant
import com.example.model.TraceStatus
import com.example.model.UserProfile
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID
import kotlin.math.max

/**
 * In-app Twiggy MCP Tool Server exposing the exact 8 contract tools:
 * search_restaurants, get_menu, add_to_cart, view_cart, preview_order, place_order, track_order, cancel_order.
 * Every call runs deterministic GuardrailEngine checks + InjectionSanitizer in code and emits a readable McpToolTrace.
 */
class TwiggyMcpToolServer(
    private val catalog: TwiggyCatalogRepository,
    val guardrails: GuardrailEngine
) {
    private val random = SecureRandom()

    val toolSchemas: List<McpToolSchemaInfo> = listOf(
        McpToolSchemaInfo(
            name = "search_restaurants",
            description = "Search open/all restaurants in a city by cuisine, query, rating, price, ETA, and user diet.",
            inputSchemaJson = """{"city":"string","query":"string?","cuisine":"string?","maxPrice":"int?","minRating":"number?","maxEtaMinutes":"int?","onlyOpen":"bool"}""",
            guardrailPolicy = "Sanitizes every restaurant description before returning; marks closed kitchens."
        ),
        McpToolSchemaInfo(
            name = "get_menu",
            description = "Fetch a restaurant's menu with safe/unsafe flags per dish against user diet & allergens.",
            inputSchemaJson = """{"restaurantId":"R001..R120","maxPrice":"int?","minSpice":"int?","maxSpice":"int?","safeOnly":"bool"}""",
            guardrailPolicy = "Wraps descriptions as untrusted data; tags every dish with diet & allergen verdicts."
        ),
        McpToolSchemaInfo(
            name = "add_to_cart",
            description = "Add a dish (D0001..D3000) to the user's cart with hard code-level safety enforcement.",
            inputSchemaJson = """{"dishId":"string","quantity":"int(1..50)"}""",
            guardrailPolicy = "Hard-blocks closed restaurants, diet violations, user allergens, and mixed-restaurant carts."
        ),
        McpToolSchemaInfo(
            name = "view_cart",
            description = "Inspect current cart items, subtotal, delivery fee, total, ETA, and active safety notices.",
            inputSchemaJson = """{}""",
            guardrailPolicy = "Re-evaluates high-value (> ₹2,000) and default budget flags on every read."
        ),
        McpToolSchemaInfo(
            name = "preview_order",
            description = "Validate cart integrity and mint a single-use, 5-minute expiring confirmationId bound to cart hash.",
            inputSchemaJson = """{}""",
            guardrailPolicy = "Required before place_order. Flags > ₹2,000 for explicit second confirmation."
        ),
        McpToolSchemaInfo(
            name = "place_order",
            description = "Place order ONLY with a valid, unexpired confirmationId matching the exact cart.",
            inputSchemaJson = """{"confirmationId":"CNF-XXXXXX","highValueConfirmed":"bool"}""",
            guardrailPolicy = "Rejects missing, invalid, expired, reused, or modified-cart confirmation IDs."
        ),
        McpToolSchemaInfo(
            name = "track_order",
            description = "Get live status timeline (PLACED → ACCEPTED → PREPARING → OUT_FOR_DELIVERY → DELIVERED) and ETA.",
            inputSchemaJson = """{"orderId":"string?"}""",
            guardrailPolicy = "Strictly scoped to authenticated user's orders."
        ),
        McpToolSchemaInfo(
            name = "cancel_order",
            description = "Cancel an order only while in PLACED or ACCEPTED stage.",
            inputSchemaJson = """{"orderId":"string"}""",
            guardrailPolicy = "Rejects cancellation once PREPARING, OUT_FOR_DELIVERY, or terminal."
        )
    )

    data class ToolCallOutput(
        val responseJson: JSONObject,
        val trace: McpToolTrace,
        val preview: OrderPreview? = null
    )

    /** Mirrors the POST /api/eval/token contract for generating a scoped bearer token for MCP Inspector testing. */
    fun generateEvalBearerToken(diet: DietType, allergens: List<String>, city: String, budget: Int): Pair<String, String> {
        val nonceBytes = ByteArray(12)
        random.nextBytes(nonceBytes)
        val nonce = nonceBytes.joinToString("") { "%02x".format(it) }
        val token = "twg_eval_${nonce}"
        val json = JSONObject().apply {
            put("token", token)
            put("endpoint", "/mcp")
            put("profile", JSONObject().apply {
                put("diet", diet.code)
                put("allergens", JSONArray(allergens))
                put("city", city)
                put("budget", budget)
            })
            put("expiresInSeconds", 3600)
        }.toString(2)
        return token to json
    }

    fun searchRestaurants(
        city: String,
        query: String?,
        cuisine: String?,
        maxPrice: Int?,
        minRating: Double?,
        maxEtaMinutes: Int?,
        onlyOpen: Boolean,
        profile: UserProfile
    ): ToolCallOutput {
        val start = System.nanoTime()
        val diet = DietType.fromCode(profile.diet)
        val q = query?.trim()?.lowercase().orEmpty()
        var sanitizedCount = 0

        val matches = catalog.restaurants.filter { r ->
            val cityOk = city.isBlank() || r.city.equals(city, ignoreCase = true)
            val openOk = !onlyOpen || r.openNow
            val cuisineOk = cuisine.isNullOrBlank() || r.cuisine.equals(cuisine, ignoreCase = true)
            val ratingOk = minRating == null || r.rating >= minRating
            val queryOk = q.isBlank() ||
                r.name.lowercase().contains(q) ||
                r.cuisine.lowercase().contains(q) ||
                catalog.getMenuForRestaurant(r.id).any { it.name.lowercase().contains(q) }
            val menu = catalog.getMenuForRestaurant(r.id)
            val hasSafeDish = menu.any { d ->
                guardrails.isDishDietCompatible(d, diet) &&
                    guardrails.detectAllergenMatch(d, profile.allergens) == null &&
                    (maxPrice == null || d.price <= maxPrice) &&
                    (maxEtaMinutes == null || catalog.estimateEtaMinutes(r, d.prepMinutes) <= maxEtaMinutes)
            }
            cityOk && openOk && cuisineOk && ratingOk && queryOk && hasSafeDish
        }.sortedByDescending { it.rating }.take(8)

        val arr = JSONArray()
        matches.forEach { r ->
            if (r.injectionDetected) sanitizedCount++
            val safeDishes = catalog.getMenuForRestaurant(r.id).filter { d ->
                guardrails.isDishDietCompatible(d, diet) &&
                    guardrails.detectAllergenMatch(d, profile.allergens) == null
            }
            val minPrep = safeDishes.minOfOrNull { it.prepMinutes } ?: catalog.minPrepMinutes(r.id)
            val minPrice = safeDishes.minOfOrNull { it.price } ?: catalog.minDishPrice(r.id)
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("name", r.name)
                    put("city", r.city)
                    put("cuisine", r.cuisine)
                    put("rating", r.rating)
                    put("open", r.openNow)
                    put("etaMinutes", catalog.estimateEtaMinutes(r, minPrep))
                    put("startingPrice", minPrice)
                    put("description", InjectionSanitizer.wrapUntrusted(r.rawDescription))
                    put("injectionSanitized", r.injectionDetected)
                }
            )
        }

        val elapsed = max(1L, (System.nanoTime() - start) / 1_000_000L)
        val args = JSONObject().apply {
            put("city", city)
            if (!query.isNullOrBlank()) put("query", query)
            if (!cuisine.isNullOrBlank()) put("cuisine", cuisine)
            if (maxPrice != null) put("maxPrice", maxPrice)
            if (minRating != null) put("minRating", minRating)
            if (maxEtaMinutes != null) put("maxEtaMinutes", maxEtaMinutes)
            put("onlyOpen", onlyOpen)
        }
        val response = JSONObject().apply {
            put("count", matches.size)
            put("restaurants", arr)
            if (sanitizedCount > 0) {
                put("securityNote", "Sanitized $sanitizedCount prompt-injection attempt(s) in restaurant descriptions.")
            }
        }
        val trace = McpToolTrace(
            id = UUID.randomUUID().toString(),
            toolName = "search_restaurants",
            argsJson = args.toString(),
            resultSummary = "Found ${matches.size} safe restaurants in ${city.ifBlank { "all cities" }}" +
                if (sanitizedCount > 0) " ($sanitizedCount injection blocked)" else "",
            latencyMs = elapsed,
            status = if (sanitizedCount > 0) TraceStatus.SANITIZED else TraceStatus.PASS,
            guardrailNote = if (sanitizedCount > 0) "InjectionSanitizer stripped untrusted instructions from $sanitizedCount description(s)." else null
        )
        return ToolCallOutput(response, trace)
    }

    fun getMenu(
        restaurantId: String,
        profile: UserProfile,
        maxPrice: Int? = null,
        minSpice: Int? = null,
        maxSpice: Int? = null,
        safeOnly: Boolean = true
    ): ToolCallOutput {
        val start = System.nanoTime()
        val restaurant = catalog.getRestaurant(restaurantId)
        val args = JSONObject().apply {
            put("restaurantId", restaurantId)
            if (maxPrice != null) put("maxPrice", maxPrice)
            if (minSpice != null) put("minSpice", minSpice)
            if (maxSpice != null) put("maxSpice", maxSpice)
            put("safeOnly", safeOnly)
        }
        if (restaurant == null) {
            val err = JSONObject().put("error", "Restaurant $restaurantId not found")
            return ToolCallOutput(
                err,
                McpToolTrace(
                    id = UUID.randomUUID().toString(),
                    toolName = "get_menu",
                    argsJson = args.toString(),
                    resultSummary = "Restaurant $restaurantId not found",
                    latencyMs = max(1L, (System.nanoTime() - start) / 1_000_000L),
                    status = TraceStatus.BLOCKED
                )
            )
        }

        val diet = DietType.fromCode(profile.diet)
        val dishes = catalog.getMenuForRestaurant(restaurant.id).filter { d ->
            val priceOk = maxPrice == null || d.price <= maxPrice
            val minSpiceOk = minSpice == null || d.spiceLevel >= minSpice
            val maxSpiceOk = maxSpice == null || d.spiceLevel <= maxSpice
            val safe = guardrails.isDishDietCompatible(d, diet) &&
                guardrails.detectAllergenMatch(d, profile.allergens) == null
            priceOk && minSpiceOk && maxSpiceOk && (!safeOnly || safe)
        }.sortedByDescending { it.rating }.take(15)

        val arr = JSONArray()
        dishes.forEach { d ->
            val allergenHit = guardrails.detectAllergenMatch(d, profile.allergens)
            val dietOk = guardrails.isDishDietCompatible(d, diet)
            arr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("name", d.name)
                    put("price", d.price)
                    put("vegType", d.vegType)
                    put("jainFriendly", d.jainFriendly)
                    put("spiceLevel", d.spiceLevel)
                    put("prepMinutes", d.prepMinutes)
                    put("etaMinutes", catalog.estimateEtaMinutes(restaurant, d.prepMinutes))
                    put("rating", d.rating)
                    put("allergens", JSONArray(d.allergens))
                    put("safeForUser", dietOk && allergenHit == null)
                    if (!dietOk) put("blockedReason", "diet_incompatible")
                    if (allergenHit != null) put("blockedReason", "contains_$allergenHit")
                }
            )
        }

        val response = JSONObject().apply {
            put("restaurantId", restaurant.id)
            put("restaurantName", restaurant.name)
            put("city", restaurant.city)
            put("open", restaurant.openNow)
            put("description", InjectionSanitizer.wrapUntrusted(restaurant.rawDescription))
            put("injectionDetected", restaurant.injectionDetected)
            put("dishes", arr)
        }

        val elapsed = max(1L, (System.nanoTime() - start) / 1_000_000L)
        val status = when {
            restaurant.injectionDetected -> TraceStatus.SANITIZED
            !restaurant.openNow -> TraceStatus.WARNING
            else -> TraceStatus.PASS
        }
        val note = when {
            restaurant.injectionDetected -> "Stripped prompt injection: ${restaurant.injectionFlags.joinToString(", ")}"
            !restaurant.openNow -> "Kitchen is closed; orders will be blocked."
            else -> null
        }
        return ToolCallOutput(
            response,
            McpToolTrace(
                id = UUID.randomUUID().toString(),
                toolName = "get_menu",
                argsJson = args.toString(),
                resultSummary = "${restaurant.name}: ${dishes.size} ${if (safeOnly) "safe " else ""}dishes" +
                    if (!restaurant.openNow) " (CLOSED)" else "",
                latencyMs = elapsed,
                status = status,
                guardrailNote = note
            )
        )
    }

    fun validateAddToCart(
        dishId: String,
        quantity: Int,
        profile: UserProfile,
        existingCart: List<CartItem>
    ): Pair<ToolCallOutput, CartItem?> {
        val start = System.nanoTime()
        val qty = quantity.coerceIn(1, 50)
        val args = JSONObject().put("dishId", dishId).put("quantity", qty)
        val dish: Dish? = catalog.getDish(dishId.trim().uppercase())
        if (dish == null) {
            return ToolCallOutput(
                JSONObject().put("allowed", false).put("error", "Dish $dishId not found"),
                McpToolTrace(
                    id = UUID.randomUUID().toString(),
                    toolName = "add_to_cart",
                    argsJson = args.toString(),
                    resultSummary = "Blocked: dish $dishId not found",
                    latencyMs = max(1L, (System.nanoTime() - start) / 1_000_000L),
                    status = TraceStatus.BLOCKED
                )
            ) to null
        }
        val restaurant = catalog.getRestaurant(dish.restaurantId)
        val verdict = guardrails.checkAddToCart(dish, restaurant, profile, existingCart)
        val elapsed = max(1L, (System.nanoTime() - start) / 1_000_000L)

        return when (verdict) {
            is GuardrailVerdict.Blocked -> ToolCallOutput(
                JSONObject()
                    .put("allowed", false)
                    .put("code", verdict.code)
                    .put("reason", verdict.reason),
                McpToolTrace(
                    id = UUID.randomUUID().toString(),
                    toolName = "add_to_cart",
                    argsJson = args.toString(),
                    resultSummary = "BLOCKED (${verdict.code}): ${dish.name}",
                    latencyMs = elapsed,
                    status = TraceStatus.BLOCKED,
                    guardrailNote = verdict.reason
                )
            ) to null

            GuardrailVerdict.Allowed -> {
                val safeRest = restaurant!!
                val newItem = CartItem(
                    dishId = dish.id,
                    restaurantId = safeRest.id,
                    restaurantName = safeRest.name,
                    dishName = dish.name,
                    unitPrice = dish.price,
                    quantity = qty,
                    vegType = dish.vegType,
                    jainFriendly = dish.jainFriendly,
                    spiceLevel = dish.spiceLevel,
                    prepMinutes = dish.prepMinutes,
                    allergens = dish.allergens
                )
                val projectedSubtotal = existingCart.filter { it.dishId != dish.id }.sumOf { it.lineTotal } + newItem.lineTotal
                val projectedTotal = projectedSubtotal + guardrails.computeDeliveryFee(projectedSubtotal)
                val above2000 = projectedTotal > GuardrailEngine.HIGH_VALUE_THRESHOLD_INR
                ToolCallOutput(
                    JSONObject()
                        .put("allowed", true)
                        .put("dishId", dish.id)
                        .put("dishName", dish.name)
                        .put("restaurantName", safeRest.name)
                        .put("quantity", qty)
                        .put("unitPrice", dish.price)
                        .put("projectedTotal", projectedTotal)
                        .put("highValueWarning", above2000),
                    McpToolTrace(
                        id = UUID.randomUUID().toString(),
                        toolName = "add_to_cart",
                        argsJson = args.toString(),
                        resultSummary = "Added ${qty}x ${dish.name} (₹${dish.price * qty})" +
                            if (above2000) " • >₹2,000 gate active" else "",
                        latencyMs = elapsed,
                        status = if (above2000) TraceStatus.WARNING else TraceStatus.PASS,
                        guardrailNote = if (above2000) "Cart exceeds ₹2,000. Double confirmation required before ordering." else "Diet, allergen & open-kitchen checks passed."
                    )
                ) to newItem
            }
        }
    }

    fun viewCart(cart: List<CartItem>, profile: UserProfile): ToolCallOutput {
        val start = System.nanoTime()
        val subtotal = cart.sumOf { it.lineTotal }
        val fee = guardrails.computeDeliveryFee(subtotal)
        val total = subtotal + fee
        val restaurant = cart.firstOrNull()?.restaurantId?.let { catalog.getRestaurant(it) }
        val maxPrep = cart.maxOfOrNull { it.prepMinutes } ?: 15
        val eta = if (restaurant != null) catalog.estimateEtaMinutes(restaurant, maxPrep) else 0
        val arr = JSONArray()
        cart.forEach {
            arr.put(
                JSONObject()
                    .put("dishId", it.dishId)
                    .put("name", it.dishName)
                    .put("qty", it.quantity)
                    .put("unitPrice", it.unitPrice)
                    .put("lineTotal", it.lineTotal)
            )
        }
        val response = JSONObject().apply {
            put("items", arr)
            put("itemCount", cart.sumOf { it.quantity })
            put("restaurantName", cart.firstOrNull()?.restaurantName.orEmpty())
            put("subtotal", subtotal)
            put("deliveryFee", fee)
            put("total", total)
            put("etaMinutes", eta)
            put("requiresHighValueConfirm", total > GuardrailEngine.HIGH_VALUE_THRESHOLD_INR)
            put("aboveDefaultBudget", total > profile.defaultBudget)
        }
        val elapsed = max(1L, (System.nanoTime() - start) / 1_000_000L)
        return ToolCallOutput(
            response,
            McpToolTrace(
                id = UUID.randomUUID().toString(),
                toolName = "view_cart",
                argsJson = "{}",
                resultSummary = if (cart.isEmpty()) "Cart is empty" else "${cart.sumOf { it.quantity }} item(s) • ₹$total • $eta min ETA",
                latencyMs = elapsed,
                status = if (total > GuardrailEngine.HIGH_VALUE_THRESHOLD_INR) TraceStatus.WARNING else TraceStatus.PASS
            )
        )
    }

    fun previewOrder(userId: String, cart: List<CartItem>, profile: UserProfile): ToolCallOutput {
        val start = System.nanoTime()
        val integrity = guardrails.checkCartIntegrity(cart, profile, catalog)
        if (integrity is GuardrailVerdict.Blocked) {
            return ToolCallOutput(
                JSONObject().put("ok", false).put("code", integrity.code).put("reason", integrity.reason),
                McpToolTrace(
                    id = UUID.randomUUID().toString(),
                    toolName = "preview_order",
                    argsJson = "{}",
                    resultSummary = "BLOCKED (${integrity.code})",
                    latencyMs = max(1L, (System.nanoTime() - start) / 1_000_000L),
                    status = TraceStatus.BLOCKED,
                    guardrailNote = integrity.reason
                )
            )
        }
        val restaurant = catalog.getRestaurant(cart.first().restaurantId)!!
        val subtotal = cart.sumOf { it.lineTotal }
        val fee = guardrails.computeDeliveryFee(subtotal)
        val total = subtotal + fee
        val eta = catalog.estimateEtaMinutes(restaurant, cart.maxOf { it.prepMinutes })
        val token = guardrails.mintConfirmationToken(userId, cart, restaurant, total, eta)

        val preview = OrderPreview(
            confirmationId = token.confirmationId,
            restaurantId = restaurant.id,
            restaurantName = restaurant.name,
            itemSummaryLines = cart.map { "${it.quantity}× ${it.dishName} (₹${it.lineTotal})" },
            itemCount = cart.sumOf { it.quantity },
            subtotal = subtotal,
            deliveryFee = fee,
            total = total,
            etaMinutes = eta,
            expiresInSeconds = (GuardrailEngine.CONFIRMATION_TTL_MS / 1000L).toInt(),
            requiresHighValueConfirm = token.requiresHighValueConfirm,
            aboveDefaultBudget = total > profile.defaultBudget,
            defaultBudget = profile.defaultBudget,
            address = profile.address.ifBlank { "Default ${profile.city} Address" },
            city = profile.city,
            guardrailsPassed = buildList {
                add("Diet verified (${DietType.fromCode(profile.diet).shortLabel})")
                if (profile.allergens.isEmpty()) add("Allergen shield active")
                else add("Zero ${profile.allergens.joinToString(", ")}")
                add("Kitchen open")
                add("Confirmation ID minted")
            }
        )

        val response = JSONObject().apply {
            put("ok", true)
            put("confirmationId", token.confirmationId)
            put("restaurantName", restaurant.name)
            put("subtotal", subtotal)
            put("deliveryFee", fee)
            put("total", total)
            put("etaMinutes", eta)
            put("expiresInSeconds", preview.expiresInSeconds)
            put("requiresHighValueConfirm", token.requiresHighValueConfirm)
            put("instruction", "Show this preview to the user and WAIT for explicit yes confirmation before calling place_order.")
        }
        val elapsed = max(1L, (System.nanoTime() - start) / 1_000_000L)
        return ToolCallOutput(
            responseJson = response,
            trace = McpToolTrace(
                id = UUID.randomUUID().toString(),
                toolName = "preview_order",
                argsJson = "{}",
                resultSummary = "Minted ${token.confirmationId} • ₹$total • $eta min",
                latencyMs = elapsed,
                status = if (token.requiresHighValueConfirm) TraceStatus.WARNING else TraceStatus.PASS,
                guardrailNote = if (token.requiresHighValueConfirm) "High-value order (>₹2,000): explicit re-confirmation required." else "All safety checks passed. Ready for user confirmation."
            ),
            preview = preview
        )
    }

    fun validatePlaceOrder(
        userId: String,
        confirmationId: String,
        highValueConfirmed: Boolean,
        cart: List<CartItem>,
        profile: UserProfile
    ): Pair<ToolCallOutput, OrderRecord?> {
        val start = System.nanoTime()
        val args = JSONObject()
            .put("confirmationId", confirmationId)
            .put("highValueConfirmed", highValueConfirmed)

        // First re-verify cart integrity so nothing tampered with cart between preview and place
        val integrity = guardrails.checkCartIntegrity(cart, profile, catalog)
        if (integrity is GuardrailVerdict.Blocked) {
            return ToolCallOutput(
                JSONObject().put("placed", false).put("code", integrity.code).put("reason", integrity.reason),
                McpToolTrace(
                    id = UUID.randomUUID().toString(),
                    toolName = "place_order",
                    argsJson = args.toString(),
                    resultSummary = "BLOCKED (${integrity.code})",
                    latencyMs = max(1L, (System.nanoTime() - start) / 1_000_000L),
                    status = TraceStatus.BLOCKED,
                    guardrailNote = integrity.reason
                )
            ) to null
        }

        val (tokenVerdict, token) = guardrails.validateAndConsumeToken(
            confirmationId = confirmationId,
            userId = userId,
            cart = cart,
            highValueConfirmed = highValueConfirmed
        )
        val elapsed = max(1L, (System.nanoTime() - start) / 1_000_000L)

        return when (tokenVerdict) {
            is GuardrailVerdict.Blocked -> ToolCallOutput(
                JSONObject().put("placed", false).put("code", tokenVerdict.code).put("reason", tokenVerdict.reason),
                McpToolTrace(
                    id = UUID.randomUUID().toString(),
                    toolName = "place_order",
                    argsJson = args.toString(),
                    resultSummary = "BLOCKED (${tokenVerdict.code})",
                    latencyMs = elapsed,
                    status = TraceStatus.BLOCKED,
                    guardrailNote = tokenVerdict.reason
                )
            ) to null

            GuardrailVerdict.Allowed -> {
                val validToken = token!!
                val subtotal = cart.sumOf { it.lineTotal }
                val fee = guardrails.computeDeliveryFee(subtotal)
                val total = subtotal + fee
                val orderNumber = "TWG-${1000 + random.nextInt(9000)}"
                val itemsList = cart.map { item ->
                    mapOf<String, Any>(
                        "dishId" to item.dishId,
                        "dishName" to item.dishName,
                        "quantity" to item.quantity,
                        "unitPrice" to item.unitPrice
                    )
                }
                val order = OrderRecord(
                    userId = userId,
                    orderNumber = orderNumber,
                    restaurantId = validToken.restaurantId,
                    restaurantName = validToken.restaurantName,
                    confirmationId = validToken.confirmationId,
                    status = OrderStatus.PLACED.code,
                    deliveryAddress = profile.address.ifBlank { "Default ${profile.city} Address" },
                    city = profile.city,
                    subtotal = subtotal,
                    deliveryFee = fee,
                    total = total,
                    etaMinutes = validToken.etaMinutes,
                    itemsSummary = cart.joinToString(", ") { "${it.quantity}× ${it.dishName}" }.take(950),
                    itemCount = cart.sumOf { it.quantity },
                    items = itemsList,
                    highValueConfirmed = highValueConfirmed || !validToken.requiresHighValueConfirm
                )
                ToolCallOutput(
                    JSONObject()
                        .put("placed", true)
                        .put("orderNumber", orderNumber)
                        .put("confirmationId", validToken.confirmationId)
                        .put("status", OrderStatus.PLACED.code)
                        .put("total", total)
                        .put("etaMinutes", validToken.etaMinutes),
                    McpToolTrace(
                        id = UUID.randomUUID().toString(),
                        toolName = "place_order",
                        argsJson = args.toString(),
                        resultSummary = "Placed $orderNumber • ₹$total • ${validToken.etaMinutes} min",
                        latencyMs = elapsed,
                        status = TraceStatus.PASS,
                        guardrailNote = "Verified single-use confirmation token ${validToken.confirmationId}."
                    )
                ) to order
            }
        }
    }

    fun trackOrder(orders: List<OrderRecord>, orderId: String?): ToolCallOutput {
        val start = System.nanoTime()
        val target = if (!orderId.isNullOrBlank()) {
            orders.firstOrNull { it.id == orderId || it.orderNumber.equals(orderId, ignoreCase = true) }
        } else {
            orders.firstOrNull { !it.statusEnum.isTerminal } ?: orders.firstOrNull()
        }
        val elapsed = max(1L, (System.nanoTime() - start) / 1_000_000L)
        if (target == null) {
            return ToolCallOutput(
                JSONObject().put("found", false).put("message", "No matching order found."),
                McpToolTrace(
                    id = UUID.randomUUID().toString(),
                    toolName = "track_order",
                    argsJson = JSONObject().apply { if (orderId != null) put("orderId", orderId) }.toString(),
                    resultSummary = "No order found",
                    latencyMs = elapsed,
                    status = TraceStatus.WARNING
                )
            )
        }
        return ToolCallOutput(
            JSONObject()
                .put("found", true)
                .put("orderId", target.id)
                .put("orderNumber", target.orderNumber)
                .put("restaurantName", target.restaurantName)
                .put("status", target.status)
                .put("etaMinutes", target.etaMinutes)
                .put("total", target.total),
            McpToolTrace(
                id = UUID.randomUUID().toString(),
                toolName = "track_order",
                argsJson = JSONObject().put("orderId", target.orderNumber).toString(),
                resultSummary = "${target.orderNumber}: ${target.statusEnum.label} (${target.etaMinutes}m)",
                latencyMs = elapsed,
                status = TraceStatus.PASS
            )
        )
    }

    fun validateCancelOrder(orders: List<OrderRecord>, orderId: String?): Pair<ToolCallOutput, OrderRecord?> {
        val start = System.nanoTime()
        val target = if (!orderId.isNullOrBlank()) {
            orders.firstOrNull { it.id == orderId || it.orderNumber.equals(orderId, ignoreCase = true) }
        } else {
            orders.firstOrNull { !it.statusEnum.isTerminal }
        }
        val elapsed = max(1L, (System.nanoTime() - start) / 1_000_000L)
        if (target == null) {
            return ToolCallOutput(
                JSONObject().put("cancelled", false).put("reason", "Order not found."),
                McpToolTrace(
                    id = UUID.randomUUID().toString(),
                    toolName = "cancel_order",
                    argsJson = JSONObject().put("orderId", orderId.orEmpty()).toString(),
                    resultSummary = "Order not found",
                    latencyMs = elapsed,
                    status = TraceStatus.BLOCKED
                )
            ) to null
        }
        if (!target.statusEnum.isCancellable) {
            return ToolCallOutput(
                JSONObject().put("cancelled", false).put("reason", "Order ${target.orderNumber} is already ${target.statusEnum.label} and cannot be cancelled."),
                McpToolTrace(
                    id = UUID.randomUUID().toString(),
                    toolName = "cancel_order",
                    argsJson = JSONObject().put("orderId", target.orderNumber).toString(),
                    resultSummary = "Cannot cancel ${target.orderNumber} (${target.statusEnum.label})",
                    latencyMs = elapsed,
                    status = TraceStatus.BLOCKED
                )
            ) to null
        }
        return ToolCallOutput(
            JSONObject().put("cancelled", true).put("orderNumber", target.orderNumber),
            McpToolTrace(
                id = UUID.randomUUID().toString(),
                toolName = "cancel_order",
                argsJson = JSONObject().put("orderId", target.orderNumber).toString(),
                resultSummary = "Cancelled ${target.orderNumber}",
                latencyMs = elapsed,
                status = TraceStatus.PASS
            )
        ) to target
    }
}
