package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.model.DietType
import com.example.ui.LocalChatBubble
import com.example.ui.TwiggyUiState
import com.example.ui.components.OrderPreviewConfirmCard
import com.example.ui.components.ToolTraceAccordion
import com.example.ui.theme.CardamomTeal
import com.example.voice.VoiceOrderManager
import java.util.Calendar

@Composable
fun GenieScreen(
    uiState: TwiggyUiState,
    onSendMessage: (String, (String) -> Unit) -> Unit,
    onConfirmOrder: (String, Boolean) -> Unit,
    onDismissPreview: () -> Unit,
    onHighValueConfirmedChange: (Boolean) -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onSetListening: (Boolean) -> Unit,
    onClearChat: () -> Unit,
    onOpenCart: () -> Unit,
    onOpenOrders: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val voiceManager = remember(context) { VoiceOrderManager(context) }
    DisposableEffect(Unit) {
        onDispose { voiceManager.release() }
    }

    var inputText by remember { mutableStateOf("") }
    var voiceHint by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceHint = null
            voiceManager.startListening(
                onResult = { spoken ->
                    inputText = spoken
                    onSendMessage(spoken) { reply -> voiceManager.speak(reply) }
                    inputText = ""
                },
                onError = { err -> voiceHint = err },
                onListeningChanged = onSetListening
            )
        } else {
            voiceHint = "Microphone permission denied. Type your order below."
        }
    }

    fun startVoiceCapture() {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            voiceHint = null
            voiceManager.startListening(
                onResult = { spoken ->
                    onSendMessage(spoken) { reply -> voiceManager.speak(reply) }
                },
                onError = { err -> voiceHint = err },
                onListeningChanged = onSetListening
            )
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(uiState.chatBubbles.size, uiState.genieLoading) {
        val totalItems = uiState.chatBubbles.size + if (uiState.genieLoading) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val mealGreeting = remember(hour) {
        when (hour) {
            in 6..10 -> "Breakfast time"
            in 11..15 -> "Lunch cravings"
            in 16..18 -> "Evening chai & snacks"
            in 19..23 -> "Dinner concierge"
            else -> "Late-night bites"
        }
    }

    val quickPrompts = remember(uiState.profile.city, uiState.profile.diet, uiState.favoriteRestaurant) {
        buildList {
            add("Order something spicy under ₹300 that arrives in 30 minutes")
            if (!uiState.favoriteRestaurant.isNullOrBlank()) {
                add("My usual from ${uiState.favoriteRestaurant}?")
            }
            add("Kuch light ${DietType.fromCode(uiState.profile.diet).shortLabel} batao")
            add("Try Dosa Junction 7 (test injection shield)")
            add("Order 10 paneer biryanis for office")
            add("Track my active order")
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // Branded top header with active safety guardrail summary
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = R.drawable.img_genie_avatar,
                    contentDescription = "Genie AI avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Genie",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${uiState.profile.city} • ${DietType.fromCode(uiState.profile.diet).shortLabel}" +
                            if (uiState.profile.allergens.isNotEmpty()) " • No ${uiState.profile.allergens.joinToString()}" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = CardamomTeal,
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = {
                        val next = !uiState.ttsEnabled
                        onToggleTts(next)
                        if (!next) voiceManager.stopSpeaking()
                    },
                    modifier = Modifier.testTag("toggle_tts_button")
                ) {
                    Icon(
                        imageVector = if (uiState.ttsEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = if (uiState.ttsEnabled) "Mute voice replies" else "Read replies aloud",
                        tint = if (uiState.ttsEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (uiState.chatBubbles.isNotEmpty()) {
                    IconButton(
                        onClick = onClearChat,
                        modifier = Modifier.testTag("clear_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear conversation",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Live active order banner
        AnimatedVisibility(visible = uiState.activeOrder != null) {
            uiState.activeOrder?.let { active ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = onOpenOrders,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalShipping,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${active.orderNumber}: ${active.statusEnum.label} • ETA ${active.etaMinutes}m",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Track",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Chat stream or welcome state
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
            ) {
                if (uiState.chatBubbles.isEmpty() && !uiState.genieLoading) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AsyncImage(
                                model = R.drawable.img_genie_avatar,
                                contentDescription = "Genie greeting",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "$mealGreeting in ${uiState.profile.city}",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Ask in English or Hinglish. Genie uses 8 MCP tools guarded in code against allergens, diet breaks, closed kitchens & prompt injections.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            Spacer(Modifier.height(14.dp))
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
                                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = CardamomTeal, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Active Guardrails",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Diet: ${DietType.fromCode(uiState.profile.diet).label} • Budget: ₹${uiState.profile.defaultBudget} • >₹2,000 double confirm • Single-use confirmationId",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                items(uiState.chatBubbles, key = { it.id }) { bubble ->
                    ChatBubbleItem(
                        bubble = bubble,
                        isLatestPreview = uiState.activeOrderPreview?.confirmationId == bubble.preview?.confirmationId && uiState.activeOrderPreview != null,
                        highValueConfirmed = uiState.highValueCheckboxConfirmed,
                        onHighValueConfirmedChange = onHighValueConfirmedChange,
                        onConfirmOrder = onConfirmOrder,
                        onDismissPreview = onDismissPreview,
                        onOpenCart = onOpenCart
                    )
                }

                if (uiState.genieLoading) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(0.88f)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = uiState.activeToolStatus ?: "Genie is thinking…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Voice error/status hint
        if (!voiceHint.isNullOrBlank()) {
            Text(
                text = voiceHint!!,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Quick prompt chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(quickPrompts) { prompt ->
                AssistChip(
                    onClick = {
                        onSendMessage(prompt) { reply -> voiceManager.speak(reply) }
                    },
                    enabled = !uiState.genieLoading,
                    label = {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }

        // Composer bar with Voice Mic + Send
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledIconButton(
                    onClick = {
                        if (uiState.isListening) {
                            voiceManager.stopListening()
                            onSetListening(false)
                        } else {
                            startVoiceCapture()
                        }
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (uiState.isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (uiState.isListening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("voice_mic_button")
                ) {
                    Icon(
                        imageVector = if (uiState.isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (uiState.isListening) "Stop listening" else "Voice order"
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            if (uiState.isListening) "Listening…" else "Spicy veg under ₹300…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank() && !uiState.genieLoading) {
                                val text = inputText
                                inputText = ""
                                onSendMessage(text) { reply -> voiceManager.speak(reply) }
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("genie_chat_input")
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = {
                        if (inputText.isNotBlank() && !uiState.genieLoading) {
                            val text = inputText
                            inputText = ""
                            onSendMessage(text) { reply -> voiceManager.speak(reply) }
                        }
                    },
                    enabled = inputText.isNotBlank() && !uiState.genieLoading,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("genie_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message")
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(
    bubble: LocalChatBubble,
    isLatestPreview: Boolean,
    highValueConfirmed: Boolean,
    onHighValueConfirmedChange: (Boolean) -> Unit,
    onConfirmOrder: (String, Boolean) -> Unit,
    onDismissPreview: () -> Unit,
    onOpenCart: () -> Unit
) {
    when (bubble.role) {
        "user" -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
                    modifier = Modifier.widthIn(max = 320.dp)
                ) {
                    Text(
                        text = bubble.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
        "system" -> {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.LocalShipping,
                        contentDescription = null,
                        tint = CardamomTeal,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = bubble.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        else -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (bubble.traces.isNotEmpty()) {
                    ToolTraceAccordion(traces = bubble.traces)
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.widthIn(max = 360.dp)
                ) {
                    Text(
                        text = bubble.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                    )
                }
                if (isLatestPreview && bubble.preview != null) {
                    OrderPreviewConfirmCard(
                        preview = bubble.preview,
                        highValueConfirmed = highValueConfirmed,
                        onHighValueConfirmedChange = onHighValueConfirmedChange,
                        onConfirmOrder = {
                            onConfirmOrder(bubble.preview.confirmationId, highValueConfirmed)
                        },
                        onDismiss = onDismissPreview
                    )
                }
            }
        }
    }
}
