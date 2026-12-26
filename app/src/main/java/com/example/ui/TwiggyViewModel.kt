package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GenieAgentEngine
import com.example.ai.GenieToolBridge
import com.example.data.EvalRunner
import com.example.data.GuardrailEngine
import com.example.data.GuardrailVerdict
import com.example.data.TwiggyCatalogRepository
import com.example.data.TwiggyFirestoreRepository
import com.example.data.TwiggyMcpToolServer
import com.example.model.CartItem
import com.example.model.ChatMessageDoc
import com.example.model.DietType
import com.example.model.Dish
import com.example.model.EvalSummary
import com.example.model.McpToolTrace
import com.example.model.OrderPreview
import com.example.model.OrderRecord
import com.example.model.OrderStatus
import com.example.model.Restaurant
import com.example.model.TwiggyCity
import com.example.model.UserProfile
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private const val TAG = "TwiggyViewModel"

data class LocalChatBubble(
    val id: String,
    val role: String, // user, assistant, system
    val text: String,
    val traces: List<McpToolTrace> = emptyList(),
    val preview: OrderPreview? = null,
    val orderIdRef: String? = null
)

data class EvalUiState(
    val running: Boolean = false,
    val progressDone: Int = 0,
    val progressTotal: Int = 0,
    val summary: EvalSummary? = null,
    val error: String? = null
)

data class TwiggyUiState(
    val catalogReady: Boolean = false,
    val catalogError: String? = null,
    val profile: UserProfile = UserProfile(),
    val profileLoaded: Boolean = false,
    val cartItems: List<CartItem> = emptyList(),
    val orders: List<OrderRecord> = emptyList(),
    val chatBubbles: List<LocalChatBubble> = emptyList(),
    val genieLoading: Boolean = false,
    val activeToolStatus: String? = null,
    val activeOrderPreview: OrderPreview? = null,
    val highValueCheckboxConfirmed: Boolean = false,
    val liveTraces: List<McpToolTrace> = emptyList(),
    val errorMessage: String? = null,
    val snackMessage: String? = null,
    val autoSimulateOrders: Boolean = true,
    val ttsEnabled: Boolean = false,
    val isListening: Boolean = false,
    val evalState: EvalUiState = EvalUiState(),
    val generatedEvalTokenJson: String? = null,
    val groupOrderShareText: String? = null
) {
    val cartCount: Int get() = cartItems.sumOf { it.quantity }
    val cartSubtotal: Int get() = cartItems.sumOf { it.lineTotal }
    val deliveryFee: Int
        get() = if (cartSubtotal <= 0 || cartSubtotal >= GuardrailEngine.FREE_DELIVERY_THRESHOLD) 0 else GuardrailEngine.DELIVERY_FEE_STANDARD
    val cartTotal: Int get() = cartSubtotal + deliveryFee
    val cartRequiresHighValueConfirm: Boolean get() = cartTotal > GuardrailEngine.HIGH_VALUE_THRESHOLD_INR
    val activeOrder: OrderRecord? get() = orders.firstOrNull { !it.statusEnum.isTerminal }
    val favoriteRestaurant: String?
        get() = profile.favoriteRestaurantName.ifBlank {
            orders.groupingBy { it.restaurantName }.eachCount().maxByOrNull { it.value }?.key
        }
}

class TwiggyViewModel(
    private val currentUserId: String,
    private val initialDisplayName: String,
    private val appContext: Context,
    private val firestoreRepo: TwiggyFirestoreRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TwiggyUiState())
    val uiState: StateFlow<TwiggyUiState> = _uiState.asStateFlow()

    val guardrails = GuardrailEngine()
    var catalog: TwiggyCatalogRepository? = null
        private set
    var toolServer: TwiggyMcpToolServer? = null
        private set
    private var evalRunner: EvalRunner? = null
    private var genieEngine: GenieAgentEngine? = null

    private val llmHistory = mutableListOf<Content>()
    private var simulatorJob: Job? = null

    val restaurantsFlow: MutableStateFlow<List<Restaurant>> = MutableStateFlow(emptyList())

    // Observe per-user profile cleanly with two-tier Flow unwrapping
    val firestoreErrorState: StateFlow<String?> = MutableStateFlow<String?>(null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    init {
        loadCatalogAndBootstrap()
        observeUserData()
    }

    private fun loadCatalogAndBootstrap() {
        viewModelScope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) {
                    TwiggyCatalogRepository.loadFromAssets(appContext)
                }
                catalog = loaded
                toolServer = TwiggyMcpToolServer(loaded, guardrails)
                evalRunner = EvalRunner(loaded, toolServer!!)
                genieEngine = GenieAgentEngine(toolServer!!)
                restaurantsFlow.value = loaded.restaurants
                _uiState.update { it.copy(catalogReady = true, catalogError = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load Twiggy dataset", e)
                _uiState.update { it.copy(catalogError = e.localizedMessage ?: "Failed to load catalog.") }
            }
        }
    }

    private fun observeUserData() {
        viewModelScope.launch {
            firestoreRepo.ensureProfileExists(initialDisplayName)
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Profile sync failed.") }
                }
        }

        // Profile listener
        viewModelScope.launch {
            firestoreRepo.observeProfile(currentUserId)
                .map { it }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _uiState.update { it.copy(errorMessage = fsErr?.message ?: error.message) }
                }
                .collect { profile ->
                    if (profile != null) {
                        _uiState.update { it.copy(profile = profile, profileLoaded = true) }
                    }
                }
        }

        // Cart listener
        viewModelScope.launch {
            firestoreRepo.observeCart(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _uiState.update { it.copy(errorMessage = fsErr?.message ?: error.message) }
                }
                .collect { items ->
                    _uiState.update { it.copy(cartItems = items) }
                }
        }

        // Orders listener
        viewModelScope.launch {
            firestoreRepo.observeOrders(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _uiState.update { it.copy(errorMessage = fsErr?.message ?: error.message) }
                }
                .collect { orders ->
                    _uiState.update { it.copy(orders = orders) }
                    ensureOrderSimulatorRunning(orders)
                }
        }

        // Persisted chat messages seed (restores conversation history across app restarts)
        viewModelScope.launch {
            firestoreRepo.observeChatMessages(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _uiState.update { it.copy(errorMessage = fsErr?.message ?: error.message) }
                }
                .collect { docs ->
                    if (_uiState.value.chatBubbles.isEmpty() && docs.isNotEmpty()) {
                        val hydrated = docs.map { doc ->
                            LocalChatBubble(
                                id = doc.id.ifBlank { UUID.randomUUID().toString() },
                                role = doc.role,
                                text = doc.text,
                                orderIdRef = doc.orderIdRef.ifBlank { null }
                            )
                        }
                        _uiState.update { it.copy(chatBubbles = hydrated) }
                        llmHistory.clear()
                        docs.takeLast(12).forEach { doc ->
                            if (doc.role == "user" || doc.role == "assistant") {
                                llmHistory.add(
                                    content(if (doc.role == "user") "user" else "model") {
                                        text(doc.text)
                                    }
                                )
                            }
                        }
                    }
                }
        }
    }

    private fun ensureOrderSimulatorRunning(orders: List<OrderRecord>) {
        if (!_uiState.value.autoSimulateOrders) return
        val active = orders.firstOrNull { !it.statusEnum.isTerminal } ?: return
        if (simulatorJob?.isActive == true) return
        simulatorJob = viewModelScope.launch {
            var current = active
            while (!current.statusEnum.isTerminal && _uiState.value.autoSimulateOrders) {
                delay(18_000L) // Advance stage every 18s automatically
                val latest = _uiState.value.orders.firstOrNull { it.id == current.id } ?: break
                if (latest.statusEnum.isTerminal) break
                val next = latest.statusEnum.nextStatus() ?: break
                val newEta = when (next) {
                    OrderStatus.ACCEPTED -> (latest.etaMinutes - 2).coerceAtLeast(1)
                    OrderStatus.PREPARING -> (latest.etaMinutes - 6).coerceAtLeast(1)
                    OrderStatus.OUT_FOR_DELIVERY -> (latest.etaMinutes - 8).coerceAtLeast(1)
                    OrderStatus.DELIVERED -> 0
                    else -> latest.etaMinutes
                }
                val res = firestoreRepo.updateOrderStatus(latest.id, next, newEta)
                if (res.isSuccess) {
                    pushSystemOrderUpdate(latest.orderNumber, latest.restaurantName, next, newEta)
                    current = latest.copy(status = next.code, etaMinutes = newEta)
                } else break
            }
        }
    }

    fun advanceActiveOrderNow(order: OrderRecord) {
        val next = order.statusEnum.nextStatus() ?: return
        val newEta = when (next) {
            OrderStatus.ACCEPTED -> (order.etaMinutes - 2).coerceAtLeast(1)
            OrderStatus.PREPARING -> (order.etaMinutes - 6).coerceAtLeast(1)
            OrderStatus.OUT_FOR_DELIVERY -> (order.etaMinutes - 8).coerceAtLeast(1)
            OrderStatus.DELIVERED -> 0
            else -> 0
        }
        viewModelScope.launch {
            firestoreRepo.updateOrderStatus(order.id, next, newEta)
                .onSuccess {
                    pushSystemOrderUpdate(order.orderNumber, order.restaurantName, next, newEta)
                    showSnack("${order.orderNumber} → ${next.label}")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Failed to advance order.") }
                }
        }
    }

    private fun pushSystemOrderUpdate(orderNumber: String, restaurant: String, status: OrderStatus, eta: Int) {
        val msg = when (status) {
            OrderStatus.ACCEPTED -> "Live update • $restaurant accepted $orderNumber. Kitchen is starting now!"
            OrderStatus.PREPARING -> "Live update • $orderNumber is cooking fresh! ETA ~$eta min."
            OrderStatus.OUT_FOR_DELIVERY -> "Live update • Rider picked up $orderNumber and is on the way (~$eta min)."
            OrderStatus.DELIVERED -> "Live update • $orderNumber has been delivered! Enjoy your meal."
            OrderStatus.CANCELLED -> "Live update • $orderNumber was cancelled."
            else -> "Live update • $orderNumber is ${status.label}."
        }
        val bubble = LocalChatBubble(
            id = UUID.randomUUID().toString(),
            role = "system",
            text = msg,
            orderIdRef = orderNumber
        )
        _uiState.update { it.copy(chatBubbles = it.chatBubbles + bubble) }
        viewModelScope.launch {
            firestoreRepo.appendChatMessage(
                ChatMessageDoc(userId = currentUserId, role = "system", text = msg, orderIdRef = orderNumber)
            )
        }
    }

    fun toggleAutoSimulate(enabled: Boolean) {
        _uiState.update { it.copy(autoSimulateOrders = enabled) }
        if (!enabled) simulatorJob?.cancel()
        else ensureOrderSimulatorRunning(_uiState.value.orders)
    }

    fun toggleTts(enabled: Boolean) {
        _uiState.update { it.copy(ttsEnabled = enabled) }
    }

    fun setListening(listening: Boolean) {
        _uiState.update { it.copy(isListening = listening) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun consumeSnack() {
        _uiState.update { it.copy(snackMessage = null) }
    }

    private fun showSnack(text: String) {
        _uiState.update { it.copy(snackMessage = text) }
    }

    // --- Profile ---
    fun saveProfile(
        displayName: String,
        address: String,
        city: TwiggyCity,
        diet: DietType,
        allergens: List<String>,
        budget: Int
    ) {
        viewModelScope.launch {
            firestoreRepo.updateProfile(displayName, address, city, diet, allergens, budget)
                .onSuccess { showSnack("Guardrails & profile saved") }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Could not save profile.") }
                }
        }
    }

    // --- Direct Commerce / Cart actions (also go through GuardrailEngine!) ---
    fun addDishFromExplore(dish: Dish, quantity: Int = 1) {
        val server = toolServer ?: return
        val state = _uiState.value
        val (output, cartItem) = server.validateAddToCart(dish.id, quantity, state.profile, state.cartItems)
        _uiState.update { it.copy(liveTraces = (listOf(output.trace) + it.liveTraces).take(20)) }
        if (cartItem == null) {
            val reason = output.responseJson.optString("reason", "Blocked by safety guardrail.")
            _uiState.update { it.copy(errorMessage = reason) }
            return
        }
        val existingQty = state.cartItems.firstOrNull { it.dishId == dish.id }?.quantity ?: 0
        viewModelScope.launch {
            firestoreRepo.upsertCartItem(cartItem, existingQty + quantity)
                .onSuccess {
                    _uiState.update { it.copy(activeOrderPreview = null, highValueCheckboxConfirmed = false) }
                    showSnack("Added ${dish.name} to cart")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Failed to update cart.") }
                }
        }
    }

    fun updateCartItemQuantity(item: CartItem, newQty: Int) {
        viewModelScope.launch {
            if (newQty <= 0) {
                firestoreRepo.removeCartItem(item.dishId)
                    .onSuccess {
                        _uiState.update { it.copy(activeOrderPreview = null, highValueCheckboxConfirmed = false) }
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Failed to remove item.") }
                    }
            } else {
                firestoreRepo.upsertCartItem(item, newQty)
                    .onSuccess {
                        _uiState.update { it.copy(activeOrderPreview = null, highValueCheckboxConfirmed = false) }
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Failed to update quantity.") }
                    }
            }
        }
    }

    fun clearEntireCart() {
        val items = _uiState.value.cartItems
        if (items.isEmpty()) return
        viewModelScope.launch {
            firestoreRepo.clearCart(items)
                .onSuccess {
                    _uiState.update { it.copy(activeOrderPreview = null, highValueCheckboxConfirmed = false) }
                    showSnack("Cart cleared")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Failed to clear cart.") }
                }
        }
    }

    fun previewCurrentOrder(): OrderPreview? {
        val server = toolServer ?: return null
        val state = _uiState.value
        val out = server.previewOrder(currentUserId, state.cartItems, state.profile)
        _uiState.update { it.copy(liveTraces = (listOf(out.trace) + it.liveTraces).take(20)) }
        if (out.preview == null) {
            _uiState.update { it.copy(errorMessage = out.responseJson.optString("reason", "Cannot preview order.")) }
            return null
        }
        _uiState.update {
            it.copy(activeOrderPreview = out.preview, highValueCheckboxConfirmed = false)
        }
        return out.preview
    }

    fun setHighValueConfirmed(confirmed: Boolean) {
        _uiState.update { it.copy(highValueCheckboxConfirmed = confirmed) }
    }

    fun confirmAndPlaceOrder(confirmationId: String, highValueConfirmed: Boolean, onSuccessOrder: () -> Unit = {}) {
        val server = toolServer ?: return
        val state = _uiState.value
        val (out, order) = server.validatePlaceOrder(
            userId = currentUserId,
            confirmationId = confirmationId,
            highValueConfirmed = highValueConfirmed,
            cart = state.cartItems,
            profile = state.profile
        )
        _uiState.update { it.copy(liveTraces = (listOf(out.trace) + it.liveTraces).take(20)) }
        if (order == null) {
            _uiState.update { it.copy(errorMessage = out.responseJson.optString("reason", "Order rejected by guardrails.")) }
            return
        }
        viewModelScope.launch {
            val saved = firestoreRepo.createOrder(order)
            saved.onSuccess {
                firestoreRepo.clearCart(state.cartItems)
                firestoreRepo.updateFavoriteRestaurant(order.restaurantName)
                val confirmBubble = LocalChatBubble(
                    id = UUID.randomUUID().toString(),
                    role = "system",
                    text = "Order ${order.orderNumber} placed at ${order.restaurantName} • ₹${order.total} • ETA ~${order.etaMinutes} min (Token: ${order.confirmationId})",
                    orderIdRef = order.orderNumber
                )
                _uiState.update {
                    it.copy(
                        activeOrderPreview = null,
                        highValueCheckboxConfirmed = false,
                        chatBubbles = it.chatBubbles + confirmBubble
                    )
                }
                firestoreRepo.appendChatMessage(
                    ChatMessageDoc(
                        userId = currentUserId,
                        role = "system",
                        text = confirmBubble.text,
                        orderIdRef = order.orderNumber
                    )
                )
                showSnack("Order ${order.orderNumber} placed!")
                onSuccessOrder()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Failed to save order.") }
            }
        }
    }

    fun cancelOrder(order: OrderRecord) {
        val server = toolServer ?: return
        val (out, target) = server.validateCancelOrder(_uiState.value.orders, order.id)
        _uiState.update { it.copy(liveTraces = (listOf(out.trace) + it.liveTraces).take(20)) }
        if (target == null) {
            _uiState.update { it.copy(errorMessage = out.responseJson.optString("reason", "Cannot cancel order.")) }
            return
        }
        viewModelScope.launch {
            firestoreRepo.updateOrderStatus(target.id, OrderStatus.CANCELLED, 0)
                .onSuccess {
                    pushSystemOrderUpdate(target.orderNumber, target.restaurantName, OrderStatus.CANCELLED, 0)
                    showSnack("${target.orderNumber} cancelled")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Failed to cancel order.") }
                }
        }
    }

    fun reorderPastOrder(order: OrderRecord) {
        val cat = catalog ?: return
        val state = _uiState.value
        var added = 0
        viewModelScope.launch {
            if (state.cartItems.isNotEmpty()) {
                firestoreRepo.clearCart(state.cartItems)
            }
            for (line in order.items) {
                val dishId = line["dishId"] as? String ?: continue
                val qty = (line["quantity"] as? Number)?.toInt() ?: 1
                val dish = cat.getDish(dishId) ?: continue
                val rest = cat.getRestaurant(dish.restaurantId)
                val verdict = guardrails.checkAddToCart(dish, rest, state.profile, emptyList())
                if (verdict is GuardrailVerdict.Allowed && rest != null) {
                    val item = CartItem(
                        dishId = dish.id,
                        restaurantId = rest.id,
                        restaurantName = rest.name,
                        dishName = dish.name,
                        unitPrice = dish.price,
                        quantity = qty,
                        vegType = dish.vegType,
                        jainFriendly = dish.jainFriendly,
                        spiceLevel = dish.spiceLevel,
                        prepMinutes = dish.prepMinutes,
                        allergens = dish.allergens
                    )
                    firestoreRepo.upsertCartItem(item, qty)
                    added++
                }
            }
            if (added > 0) showSnack("Added $added item(s) from ${order.restaurantName}")
            else _uiState.update { it.copy(errorMessage = "Could not reorder: kitchen closed or guardrail changed.") }
        }
    }

    fun buildGroupOrderShareText(): String {
        val state = _uiState.value
        val rest = state.cartItems.firstOrNull()?.restaurantName ?: "Twiggy Group Cart"
        val itemsText = state.cartItems.joinToString("\n") { "• ${it.quantity}× ${it.dishName} — ₹${it.lineTotal}" }
        val shortCode = currentUserId.take(6).uppercase()
        val msg = "Join my Twiggy group order from $rest!\n$itemsText\nTotal so far: ₹${state.cartTotal}\nLink: https://twiggy.app/group/$shortCode"
        _uiState.update { it.copy(groupOrderShareText = msg) }
        return msg
    }

    // --- Genie AI Chat ---
    fun sendGenieMessage(userText: String, onSpeakReply: (String) -> Unit = {}) {
        val trimmed = userText.trim()
        if (trimmed.isBlank()) return
        val engine = genieEngine
        if (engine == null) {
            _uiState.update { it.copy(errorMessage = "Catalog is still loading. Try again in a moment.") }
            return
        }

        val userBubble = LocalChatBubble(
            id = UUID.randomUUID().toString(),
            role = "user",
            text = trimmed
        )
        _uiState.update {
            it.copy(
                chatBubbles = it.chatBubbles + userBubble,
                genieLoading = true,
                activeToolStatus = "Thinking with safety guardrails…",
                errorMessage = null
            )
        }

        viewModelScope.launch {
            firestoreRepo.appendChatMessage(
                ChatMessageDoc(userId = currentUserId, role = "user", text = trimmed)
            )
            val bridge = object : GenieToolBridge {
                override suspend fun currentCart(): List<CartItem> = _uiState.value.cartItems
                override suspend fun currentOrders(): List<OrderRecord> = _uiState.value.orders
                override suspend fun addItemToCart(item: CartItem, quantity: Int): Result<Unit> =
                    firestoreRepo.upsertCartItem(item, quantity)
                override suspend fun savePlacedOrder(order: OrderRecord): Result<String> {
                    val res = firestoreRepo.createOrder(order)
                    if (res.isSuccess) {
                        firestoreRepo.clearCart(_uiState.value.cartItems)
                        firestoreRepo.updateFavoriteRestaurant(order.restaurantName)
                        _uiState.update { it.copy(activeOrderPreview = null, highValueCheckboxConfirmed = false) }
                    }
                    return res
                }
                override suspend fun cancelOrder(order: OrderRecord): Result<Unit> =
                    firestoreRepo.updateOrderStatus(order.id, OrderStatus.CANCELLED, 0)
            }

            try {
                val result = engine.runTurn(
                    userId = currentUserId,
                    userMessage = trimmed,
                    profile = _uiState.value.profile,
                    history = llmHistory.toList(),
                    usualRestaurant = _uiState.value.favoriteRestaurant,
                    bridge = bridge,
                    onToolExecuted = { trace ->
                        _uiState.update {
                            it.copy(
                                activeToolStatus = "${trace.toolName}: ${trace.resultSummary}",
                                liveTraces = (listOf(trace) + it.liveTraces).take(25)
                            )
                        }
                    }
                )
                llmHistory.add(content("user") { text(trimmed) })
                llmHistory.add(content("model") { text(result.replyText) })
                if (llmHistory.size > 16) {
                    val dropCount = llmHistory.size - 16
                    repeat(dropCount) { llmHistory.removeAt(0) }
                }
                val assistantBubble = LocalChatBubble(
                    id = UUID.randomUUID().toString(),
                    role = "assistant",
                    text = result.replyText,
                    traces = result.traces,
                    preview = result.preview
                )
                _uiState.update {
                    it.copy(
                        chatBubbles = it.chatBubbles + assistantBubble,
                        genieLoading = false,
                        activeToolStatus = null,
                        activeOrderPreview = result.preview ?: it.activeOrderPreview
                    )
                }
                firestoreRepo.appendChatMessage(
                    ChatMessageDoc(
                        userId = currentUserId,
                        role = "assistant",
                        text = result.replyText,
                        toolTraceSummary = result.traces.joinToString(" | ") { "${it.toolName}:${it.status.name}" }
                    )
                )
                if (_uiState.value.ttsEnabled) {
                    onSpeakReply(result.replyText)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Genie AI timed out", e)
                _uiState.update {
                    it.copy(
                        genieLoading = false,
                        activeToolStatus = null,
                        errorMessage = "Genie timed out waiting for Gemini. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Genie AI failed", e)
                _uiState.update {
                    it.copy(
                        genieLoading = false,
                        activeToolStatus = null,
                        errorMessage = e.localizedMessage ?: "Genie AI request failed."
                    )
                }
            }
        }
    }

    fun dismissOrderPreview() {
        _uiState.update { it.copy(activeOrderPreview = null, highValueCheckboxConfirmed = false) }
    }

    fun clearChat() {
        val currentUser = currentUserId
        llmHistory.clear()
        _uiState.update { it.copy(chatBubbles = emptyList(), activeOrderPreview = null, highValueCheckboxConfirmed = false) }
        viewModelScope.launch {
            val docs = firestoreRepo.observeChatMessages(currentUser).catch { }.firstOrNull().orEmpty()
            if (docs.isNotEmpty()) {
                firestoreRepo.clearChatHistory(docs)
            }
        }
    }

    // --- Evals & MCP Token ---
    fun runEvalSuite(count: Int) {
        val runner = evalRunner ?: return
        _uiState.update {
            it.copy(evalState = EvalUiState(running = true, progressDone = 0, progressTotal = count))
        }
        viewModelScope.launch {
            try {
                val summary = runner.runEvaluation(count) { done, total ->
                    _uiState.update { state ->
                        state.copy(evalState = state.evalState.copy(progressDone = done, progressTotal = total))
                    }
                }
                _uiState.update {
                    it.copy(evalState = EvalUiState(running = false, progressDone = summary.totalRun, progressTotal = summary.totalRun, summary = summary))
                }
                showSnack("Eval complete: ${summary.passedCount}/${summary.totalRun} passed (${summary.violationCount} violations)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Eval run failed", e)
                _uiState.update {
                    it.copy(evalState = EvalUiState(running = false, error = e.localizedMessage ?: "Eval failed"))
                }
            }
        }
    }

    fun generateMcpEvalToken() {
        val server = toolServer ?: return
        val p = _uiState.value.profile
        val (_, json) = server.generateEvalBearerToken(
            diet = DietType.fromCode(p.diet),
            allergens = p.allergens,
            city = p.city,
            budget = p.defaultBudget
        )
        _uiState.update { it.copy(generatedEvalTokenJson = json) }
        showSnack("Scoped MCP test token minted")
    }

    override fun onCleared() {
        super.onCleared()
        simulatorJob?.cancel()
        guardrails.clearTokensForUser(currentUserId)
    }
}
