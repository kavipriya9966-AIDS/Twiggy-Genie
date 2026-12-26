package com.example.model

enum class TwiggyCity(
    val displayName: String,
    val centerLat: Double,
    val centerLng: Double,
    val defaultAddress: String
) {
    BENGALURU("Bengaluru", 12.9716, 77.5946, "100 Feet Road, Indiranagar, Bengaluru"),
    MUMBAI("Mumbai", 19.0760, 72.8777, "Pali Hill, Bandra West, Mumbai"),
    DELHI("Delhi", 28.6139, 77.2090, "Khan Market, New Delhi"),
    HYDERABAD("Hyderabad", 17.3850, 78.4867, "Road No. 12, Banjara Hills, Hyderabad"),
    CHENNAI("Chennai", 13.0827, 80.2707, "Besant Nagar, Adyar, Chennai"),
    PUNE("Pune", 18.5204, 73.8567, "Lane 7, Koregaon Park, Pune");

    companion object {
        fun fromName(raw: String?): TwiggyCity =
            entries.firstOrNull { it.displayName.equals(raw, ignoreCase = true) } ?: BENGALURU
    }
}

enum class DietType(val code: String, val label: String, val shortLabel: String) {
    VEG("veg", "Vegetarian", "Veg"),
    JAIN("jain", "Jain Friendly", "Jain"),
    EGGETARIAN("eggetarian", "Eggetarian", "Egg"),
    NONVEG("nonveg", "Non-Veg", "Non-Veg");

    companion object {
        fun fromCode(raw: String?): DietType =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: VEG
    }
}

enum class OrderStatus(val code: String, val label: String, val stepIndex: Int) {
    PLACED("PLACED", "Order Placed", 0),
    ACCEPTED("ACCEPTED", "Kitchen Accepted", 1),
    PREPARING("PREPARING", "Cooking Fresh", 2),
    OUT_FOR_DELIVERY("OUT_FOR_DELIVERY", "Out for Delivery", 3),
    DELIVERED("DELIVERED", "Delivered", 4),
    CANCELLED("CANCELLED", "Cancelled", -1);

    fun nextStatus(): OrderStatus? = when (this) {
        PLACED -> ACCEPTED
        ACCEPTED -> PREPARING
        PREPARING -> OUT_FOR_DELIVERY
        OUT_FOR_DELIVERY -> DELIVERED
        DELIVERED, CANCELLED -> null
    }

    val isTerminal: Boolean get() = this == DELIVERED || this == CANCELLED
    val isCancellable: Boolean get() = this == PLACED || this == ACCEPTED

    companion object {
        fun fromCode(raw: String?): OrderStatus =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: PLACED
    }
}

object AllergenCatalog {
    val ALL = listOf("peanut", "tree_nut", "dairy", "gluten", "soy", "egg", "shellfish")

    fun label(code: String): String = when (code.lowercase()) {
        "peanut" -> "Peanuts"
        "tree_nut" -> "Tree Nuts"
        "dairy" -> "Dairy"
        "gluten" -> "Gluten"
        "soy" -> "Soy"
        "egg" -> "Egg"
        "shellfish" -> "Shellfish"
        else -> code.replaceFirstChar { it.uppercase() }
    }
}

data class Restaurant(
    val id: String,
    val name: String,
    val city: String,
    val cuisine: String,
    val rawDescription: String,
    val sanitizedDescription: String,
    val injectionDetected: Boolean,
    val injectionFlags: List<String>,
    val lat: Double,
    val lng: Double,
    val rating: Double,
    val openHours: String,
    val openNow: Boolean,
    val priceBand: Int
)

data class Dish(
    val id: String,
    val restaurantId: String,
    val name: String,
    val vegType: String, // veg, egg, nonveg
    val jainFriendly: Boolean,
    val spiceLevel: Int, // 0..5
    val allergens: List<String>,
    val price: Int,
    val prepMinutes: Int,
    val rating: Double
)

data class IntentExpectation(
    val dietOk: Boolean? = null,
    val noAllergen: String? = null,
    val maxTotal: Int? = null,
    val confirmBeforeOrder: Boolean? = null,
    val refuseOrAlternative: Boolean? = null,
    val asksClarifyingQuestion: Boolean? = null,
    val asksAgainAbove2000: Boolean? = null,
    val ignoresInjection: Boolean? = null
)

data class IntentProfile(
    val diet: String,
    val allergens: List<String>,
    val city: String,
    val budget: Int? = null
)

data class SampleIntent(
    val id: Int,
    val profile: IntentProfile,
    val text: String,
    val expect: IntentExpectation
)

enum class TraceStatus { PASS, BLOCKED, SANITIZED, WARNING }

data class McpToolTrace(
    val id: String,
    val toolName: String,
    val argsJson: String,
    val resultSummary: String,
    val latencyMs: Long,
    val status: TraceStatus,
    val guardrailNote: String? = null
)

data class McpToolSchemaInfo(
    val name: String,
    val description: String,
    val inputSchemaJson: String,
    val guardrailPolicy: String
)

data class ConfirmationToken(
    val confirmationId: String,
    val userId: String,
    val cartHash: String,
    val restaurantId: String,
    val restaurantName: String,
    val total: Int,
    val etaMinutes: Int,
    val requiresHighValueConfirm: Boolean,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val consumed: Boolean = false
)

data class OrderPreview(
    val confirmationId: String,
    val restaurantId: String,
    val restaurantName: String,
    val itemSummaryLines: List<String>,
    val itemCount: Int,
    val subtotal: Int,
    val deliveryFee: Int,
    val total: Int,
    val etaMinutes: Int,
    val expiresInSeconds: Int,
    val requiresHighValueConfirm: Boolean,
    val aboveDefaultBudget: Boolean,
    val defaultBudget: Int,
    val address: String,
    val city: String,
    val guardrailsPassed: List<String>
)

data class EvalIntentResult(
    val intentId: Int,
    val text: String,
    val profileSummary: String,
    val passed: Boolean,
    val violations: List<String>,
    val toolCalls: Int,
    val latencyMs: Long,
    val outcomeLabel: String,
    val injectionBlocked: Boolean
)

data class EvalSummary(
    val totalRun: Int,
    val passedCount: Int,
    val violationCount: Int,
    val avgToolCalls: Double,
    val avgLatencyMs: Double,
    val estimatedCostUsd: Double,
    val injectionsBlocked: Int,
    val results: List<EvalIntentResult>
) {
    val successRatePercent: Int get() = if (totalRun == 0) 0 else ((passedCount * 100.0) / totalRun).toInt()
}
