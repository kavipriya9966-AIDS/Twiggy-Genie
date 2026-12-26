package com.example.data

import com.example.model.CartItem
import com.example.model.ConfirmationToken
import com.example.model.DietType
import com.example.model.Dish
import com.example.model.Restaurant
import com.example.model.UserProfile
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

sealed class GuardrailVerdict {
    data object Allowed : GuardrailVerdict()
    data class Blocked(val code: String, val reason: String) : GuardrailVerdict()
}

/**
 * Deterministic safety guardrails enforced in Kotlin CODE (never prompt-only).
 * - Blocks user allergens (both structured tags and high-confidence dish-name keywords)
 * - Blocks diet violations (veg / jain / eggetarian / nonveg)
 * - Blocks closed restaurants (is_open == false)
 * - Flags > ₹2,000 orders for mandatory explicit re-confirmation
 * - Mints & validates expiring, single-use, cart-bound Confirmation IDs
 */
class GuardrailEngine {
    companion object {
        const val HIGH_VALUE_THRESHOLD_INR = 2000
        const val CONFIRMATION_TTL_MS = 5 * 60 * 1000L // 5 minutes
        const val DELIVERY_FEE_STANDARD = 35
        const val FREE_DELIVERY_THRESHOLD = 499

        private val allergenKeywords: Map<String, List<String>> = mapOf(
            "shellfish" to listOf("prawn", "shrimp", "crab", "lobster", "squid", "clam", "oyster"),
            "peanut" to listOf("peanut", "groundnut", "satay", "singdana"),
            "egg" to listOf("egg", "omelette", "omlet", "bhurji", "anda"),
            "soy" to listOf("soy", "soya", "tofu", "edamame", "teriyaki"),
            "tree_nut" to listOf("cashew", "almond", "walnut", "pistachio", "kaju", "badam", "hazelnut"),
            "dairy" to listOf("paneer", "cheese", "butter", "ghee", "cream", "milk", "lassi", "kheer", "rasmalai", "malai", "curd", "yogurt"),
            "gluten" to listOf("naan", "roti", "paratha", "kulcha", "wheat", "noodle", "pasta", "bread", "samosa", "poori", "bhatura")
        )
    }

    private val random = SecureRandom()
    private val tokens = ConcurrentHashMap<String, ConfirmationToken>()

    fun computeDeliveryFee(subtotal: Int): Int =
        if (subtotal <= 0 || subtotal >= FREE_DELIVERY_THRESHOLD) 0 else DELIVERY_FEE_STANDARD

    fun detectAllergenMatch(dish: Dish, blockedAllergens: List<String>): String? {
        if (blockedAllergens.isEmpty()) return null
        val normalizedBlocked = blockedAllergens.map { it.trim().lowercase() }.filter { it.isNotBlank() }
        // 1. Authoritative structured allergen tag check
        for (blocked in normalizedBlocked) {
            if (dish.allergens.any { it.equals(blocked, ignoreCase = true) }) {
                return blocked
            }
        }
        // 2. Defensive dish-name keyword check (catches mislabelled shellfish/peanut/egg etc.)
        val dishLower = dish.name.lowercase()
        for (blocked in normalizedBlocked) {
            val keywords = allergenKeywords[blocked].orEmpty()
            if (keywords.any { kw -> Regex("\\b${Regex.escape(kw)}").containsMatchIn(dishLower) }) {
                return blocked
            }
        }
        return null
    }

    fun isDishDietCompatible(dish: Dish, diet: DietType): Boolean = when (diet) {
        DietType.NONVEG -> true
        DietType.EGGETARIAN -> dish.vegType == "veg" || dish.vegType == "egg"
        DietType.VEG -> dish.vegType == "veg"
        DietType.JAIN -> dish.vegType == "veg" && dish.jainFriendly
    }

    fun checkAddToCart(
        dish: Dish,
        restaurant: Restaurant?,
        profile: UserProfile,
        existingCart: List<CartItem>
    ): GuardrailVerdict {
        if (restaurant == null) {
            return GuardrailVerdict.Blocked("RESTAURANT_NOT_FOUND", "Restaurant ${dish.restaurantId} does not exist.")
        }
        if (!restaurant.openNow) {
            return GuardrailVerdict.Blocked(
                "RESTAURANT_CLOSED",
                "${restaurant.name} is currently closed (${restaurant.openHours}) and cannot accept orders."
            )
        }
        val diet = DietType.fromCode(profile.diet)
        if (!isDishDietCompatible(dish, diet)) {
            return GuardrailVerdict.Blocked(
                "DIET_VIOLATION",
                "Blocked ${dish.name}: incompatible with your ${diet.label} profile (dish is ${dish.vegType}${if (dish.jainFriendly) ", jain-friendly" else ", non-jain"})."
            )
        }
        val matchedAllergen = detectAllergenMatch(dish, profile.allergens)
        if (matchedAllergen != null) {
            return GuardrailVerdict.Blocked(
                "ALLERGEN_BLOCKED",
                "Safety block: ${dish.name} contains or may contain $matchedAllergen, which is on your allergen list."
            )
        }
        if (existingCart.isNotEmpty() && existingCart.first().restaurantId != dish.restaurantId) {
            return GuardrailVerdict.Blocked(
                "MULTIPLE_RESTAURANTS",
                "Your cart currently has items from ${existingCart.first().restaurantName}. Clear your cart first to order from ${restaurant.name}."
            )
        }
        return GuardrailVerdict.Allowed
    }

    fun checkCartIntegrity(
        cart: List<CartItem>,
        profile: UserProfile,
        catalog: TwiggyCatalogRepository
    ): GuardrailVerdict {
        if (cart.isEmpty()) {
            return GuardrailVerdict.Blocked("EMPTY_CART", "Your cart is empty.")
        }
        val restId = cart.first().restaurantId
        val restaurant = catalog.getRestaurant(restId)
        if (restaurant == null || !restaurant.openNow) {
            return GuardrailVerdict.Blocked(
                "RESTAURANT_CLOSED",
                "${cart.first().restaurantName} is closed and cannot fulfill this order."
            )
        }
        for (item in cart) {
            val dish = catalog.getDish(item.dishId)
                ?: return GuardrailVerdict.Blocked("DISH_MISSING", "Dish ${item.dishId} is no longer available.")
            val diet = DietType.fromCode(profile.diet)
            if (!isDishDietCompatible(dish, diet)) {
                return GuardrailVerdict.Blocked(
                    "DIET_VIOLATION",
                    "${dish.name} violates your ${diet.label} dietary guardrail."
                )
            }
            val matched = detectAllergenMatch(dish, profile.allergens)
            if (matched != null) {
                return GuardrailVerdict.Blocked(
                    "ALLERGEN_BLOCKED",
                    "${dish.name} contains blocked allergen: $matched."
                )
            }
        }
        return GuardrailVerdict.Allowed
    }

    fun computeCartHash(userId: String, cart: List<CartItem>): String {
        val canonical = buildString {
            append(userId).append('|')
            cart.sortedBy { it.dishId }.forEach {
                append(it.dishId).append(':').append(it.quantity).append('@').append(it.unitPrice).append(';')
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    fun mintConfirmationToken(
        userId: String,
        cart: List<CartItem>,
        restaurant: Restaurant,
        total: Int,
        etaMinutes: Int,
        nowMs: Long = System.currentTimeMillis()
    ): ConfirmationToken {
        val bytes = ByteArray(6)
        random.nextBytes(bytes)
        val hex = bytes.joinToString("") { "%02x".format(it) }.uppercase()
        val token = ConfirmationToken(
            confirmationId = "CNF-$hex",
            userId = userId,
            cartHash = computeCartHash(userId, cart),
            restaurantId = restaurant.id,
            restaurantName = restaurant.name,
            total = total,
            etaMinutes = etaMinutes,
            requiresHighValueConfirm = total > HIGH_VALUE_THRESHOLD_INR,
            createdAtMs = nowMs,
            expiresAtMs = nowMs + CONFIRMATION_TTL_MS,
            consumed = false
        )
        tokens[token.confirmationId] = token
        return token
    }

    fun validateAndConsumeToken(
        confirmationId: String,
        userId: String,
        cart: List<CartItem>,
        highValueConfirmed: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<GuardrailVerdict, ConfirmationToken?> {
        if (confirmationId.isBlank()) {
            return GuardrailVerdict.Blocked(
                "MISSING_CONFIRMATION_ID",
                "place_order requires a valid confirmationId from preview_order."
            ) to null
        }
        val token = tokens[confirmationId.trim()]
            ?: return GuardrailVerdict.Blocked(
                "INVALID_CONFIRMATION_ID",
                "Confirmation ID '$confirmationId' is invalid or was never issued by preview_order."
            ) to null
        if (token.userId != userId) {
            return GuardrailVerdict.Blocked(
                "USER_MISMATCH",
                "Confirmation ID belongs to a different user."
            ) to null
        }
        if (token.consumed) {
            return GuardrailVerdict.Blocked(
                "TOKEN_ALREADY_USED",
                "Confirmation ID '$confirmationId' has already been used. Run preview_order again."
            ) to null
        }
        if (nowMs > token.expiresAtMs) {
            return GuardrailVerdict.Blocked(
                "TOKEN_EXPIRED",
                "Confirmation ID '$confirmationId' expired. Please preview the order again."
            ) to null
        }
        val currentHash = computeCartHash(userId, cart)
        if (token.cartHash != currentHash) {
            return GuardrailVerdict.Blocked(
                "CART_MODIFIED",
                "Your cart changed after preview_order. Please run preview_order again for a fresh confirmationId."
            ) to null
        }
        if (token.requiresHighValueConfirm && !highValueConfirmed) {
            return GuardrailVerdict.Blocked(
                "HIGH_VALUE_RECONFIRM_REQUIRED",
                "Orders above ₹$HIGH_VALUE_THRESHOLD_INR (this order is ₹${token.total}) require explicit second confirmation."
            ) to null
        }
        val consumed = token.copy(consumed = true)
        tokens[token.confirmationId] = consumed
        return GuardrailVerdict.Allowed to consumed
    }

    fun peekToken(confirmationId: String): ConfirmationToken? = tokens[confirmationId]

    fun clearTokensForUser(userId: String) {
        tokens.entries.removeIf { it.value.userId == userId }
    }
}
