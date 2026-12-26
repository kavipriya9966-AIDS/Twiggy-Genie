package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Twiggy Guest",
    val address: String = TwiggyCity.BENGALURU.defaultAddress,
    val city: String = TwiggyCity.BENGALURU.displayName,
    val diet: String = DietType.VEG.code,
    val allergens: List<String> = emptyList(),
    val defaultBudget: Int = 500,
    val favoriteRestaurantName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("displayName", displayName.trim().ifBlank { "Twiggy User" }.take(80))
        put("address", address.trim().take(240))
        put("city", TwiggyCity.fromName(city).displayName)
        put("diet", DietType.fromCode(diet).code)
        put("allergens", allergens.distinct().take(10))
        put("defaultBudget", defaultBudget.coerceIn(50, 50000))
        if (favoriteRestaurantName.isNotBlank()) {
            put("favoriteRestaurantName", favoriteRestaurantName.take(120))
        }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class CartItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dishId: String = "",
    val restaurantId: String = "",
    val restaurantName: String = "",
    val dishName: String = "",
    val unitPrice: Int = 0,
    val quantity: Int = 1,
    val vegType: String = "veg",
    val jainFriendly: Boolean = false,
    val spiceLevel: Int = 1,
    val prepMinutes: Int = 15,
    val allergens: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val lineTotal: Int get() = unitPrice * quantity

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "dishId" to dishId.take(32),
        "restaurantId" to restaurantId.take(32),
        "restaurantName" to restaurantName.take(120),
        "dishName" to dishName.take(120),
        "unitPrice" to unitPrice.coerceIn(1, 5000),
        "quantity" to quantity.coerceIn(1, 50),
        "vegType" to if (vegType in listOf("veg", "egg", "nonveg")) vegType else "veg",
        "jainFriendly" to jainFriendly,
        "spiceLevel" to spiceLevel.coerceIn(0, 5),
        "prepMinutes" to prepMinutes.coerceIn(1, 180),
        "allergens" to allergens.distinct().take(10),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class OrderRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderNumber: String = "",
    val restaurantId: String = "",
    val restaurantName: String = "",
    val confirmationId: String = "",
    val status: String = OrderStatus.PLACED.code,
    val deliveryAddress: String = "",
    val city: String = TwiggyCity.BENGALURU.displayName,
    val subtotal: Int = 0,
    val deliveryFee: Int = 35,
    val total: Int = 0,
    val etaMinutes: Int = 25,
    val itemsSummary: String = "",
    val itemCount: Int = 0,
    val items: List<Map<String, Any>> = emptyList(),
    val highValueConfirmed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: OrderStatus get() = OrderStatus.fromCode(status)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "orderNumber" to orderNumber.take(40),
        "restaurantId" to restaurantId.take(32),
        "restaurantName" to restaurantName.take(120),
        "confirmationId" to confirmationId.take(64),
        "status" to OrderStatus.PLACED.code,
        "deliveryAddress" to deliveryAddress.ifBlank { TwiggyCity.fromName(city).defaultAddress }.take(240),
        "city" to TwiggyCity.fromName(city).displayName,
        "subtotal" to subtotal.coerceIn(1, 200000),
        "deliveryFee" to deliveryFee.coerceIn(0, 500),
        "total" to total.coerceIn(1, 200500),
        "etaMinutes" to etaMinutes.coerceIn(0, 240),
        "itemsSummary" to itemsSummary.ifBlank { "Order items" }.take(1000),
        "itemCount" to itemCount.coerceIn(1, 200),
        "items" to items.take(50),
        "highValueConfirmed" to highValueConfirmed,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ChatMessageDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "assistant",
    val text: String = "",
    val toolTraceSummary: String = "",
    val orderIdRef: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = buildMap {
        put("userId", uid)
        put("role", if (role in listOf("user", "assistant", "system")) role else "assistant")
        put("text", text.take(4000))
        if (toolTraceSummary.isNotBlank()) put("toolTraceSummary", toolTraceSummary.take(4000))
        if (orderIdRef.isNotBlank()) put("orderIdRef", orderIdRef.take(80))
        put("createdAt", FieldValue.serverTimestamp())
    }
}
