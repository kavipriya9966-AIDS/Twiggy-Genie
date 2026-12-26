package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.CartItem
import com.example.model.ChatMessageDoc
import com.example.model.DietType
import com.example.model.OrderRecord
import com.example.model.OrderStatus
import com.example.model.TwiggyCity
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class TwiggyFirestoreRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your Twiggy account.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProfileExists(displayName: String): Result<UserProfile> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid)
            path = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }
            val initial = UserProfile(
                userId = uid,
                displayName = displayName.trim().ifBlank { "Twiggy Guest" }.take(80),
                address = TwiggyCity.BENGALURU.defaultAddress,
                city = TwiggyCity.BENGALURU.displayName,
                diet = DietType.VEG.code,
                allergens = listOf("peanut"),
                defaultBudget = 500
            )
            docRef.set(initial.toCreateMap(uid)).await()
            Result.success(initial.copy(id = uid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        address: String,
        city: TwiggyCity,
        diet: DietType,
        allergens: List<String>,
        defaultBudget: Int,
        favoriteRestaurantName: String? = null
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid)
            path = docRef.path
            val updates = buildMap<String, Any> {
                put("displayName", displayName.trim().ifBlank { "Twiggy User" }.take(80))
                put("address", address.trim().take(240))
                put("city", city.displayName)
                put("diet", diet.code)
                put("allergens", allergens.distinct().take(10))
                put("defaultBudget", defaultBudget.coerceIn(50, 50000))
                if (!favoriteRestaurantName.isNullOrBlank()) {
                    put("favoriteRestaurantName", favoriteRestaurantName.take(120))
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFavoriteRestaurant(restaurantName: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid)
            path = docRef.path
            docRef.update(
                mapOf(
                    "favoriteRestaurantName" to restaurantName.take(120),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeCart(uid: String): Flow<List<CartItem>> = flow {
        val path = "users/$uid/cartItems"
        emitAll(
            userDoc(uid).collection("cartItems")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CartItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.dishName }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertCartItem(item: CartItem, newQuantity: Int): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/cartItems/${item.dishId}"
        return try {
            val uid = requireUserId()
            val qty = newQuantity.coerceIn(1, 50)
            val docRef = userDoc(uid).collection("cartItems").document(item.dishId)
            path = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "quantity" to qty,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(item.copy(quantity = qty).toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeCartItem(dishId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/cartItems/$dishId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("cartItems").document(dishId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearCart(items: List<CartItem>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/cartItems"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            items.forEach { item ->
                batch.delete(userDoc(uid).collection("cartItems").document(item.dishId))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeOrders(uid: String): Flow<List<OrderRecord>> = flow {
        val path = "users/$uid/orders"
        emitAll(
            userDoc(uid).collection("orders")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snap ->
                    snap.toObjects(OrderRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createOrder(order: OrderRecord): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/orders"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("orders").document()
            path = docRef.path
            docRef.set(order.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(orderId: String, newStatus: OrderStatus, etaMinutes: Int): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/orders/$orderId"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("orders").document(orderId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "status" to newStatus.code,
                    "etaMinutes" to etaMinutes.coerceIn(0, 240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeChatMessages(uid: String): Flow<List<ChatMessageDoc>> = flow {
        val path = "users/$uid/chatMessages"
        emitAll(
            userDoc(uid).collection("chatMessages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(80)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun appendChatMessage(message: ChatMessageDoc): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/chatMessages"
        return try {
            val uid = requireUserId()
            val docRef = userDoc(uid).collection("chatMessages").document()
            path = docRef.path
            docRef.set(message.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearChatHistory(messages: List<ChatMessageDoc>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/chatMessages"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            messages.filter { it.id.isNotBlank() }.forEach { msg ->
                batch.delete(userDoc(uid).collection("chatMessages").document(msg.id))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
