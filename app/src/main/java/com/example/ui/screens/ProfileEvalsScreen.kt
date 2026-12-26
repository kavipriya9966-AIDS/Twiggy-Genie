package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.TwiggyMcpToolServer
import com.example.model.AllergenCatalog
import com.example.model.DietType
import com.example.model.TwiggyCity
import com.example.ui.TwiggyUiState
import com.example.ui.theme.CardamomTeal
import com.example.ui.theme.DangerRed
import com.example.ui.theme.VegGreen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEvalsScreen(
    uiState: TwiggyUiState,
    toolServer: TwiggyMcpToolServer?,
    onSaveProfile: (String, String, TwiggyCity, DietType, List<String>, Int) -> Unit,
    onRunEval: (Int) -> Unit,
    onGenerateToken: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Profile, 1 = Evals, 2 = MCP
    val clipboard = LocalClipboardManager.current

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
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Safety & Evals", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "Profile guardrails, 40-intent benchmark & MCP inspector",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onSignOut, modifier = Modifier.testTag("sign_out_button")) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = "Sign out",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf("Profile", "Evals", "MCP Tools").forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = selectedSection == idx,
                            onClick = { selectedSection = idx },
                            shape = SegmentedButtonDefaults.itemShape(idx, 3),
                            modifier = Modifier.testTag("section_tab_$idx")
                        ) {
                            Text(label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        when (selectedSection) {
            0 -> ProfileEditorSection(uiState, onSaveProfile)
            1 -> EvalsSection(uiState, onRunEval)
            else -> McpInspectorSection(
                uiState = uiState,
                toolServer = toolServer,
                onGenerateToken = onGenerateToken,
                onCopyJson = { json -> clipboard.setText(AnnotatedString(json)) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileEditorSection(
    uiState: TwiggyUiState,
    onSaveProfile: (String, String, TwiggyCity, DietType, List<String>, Int) -> Unit
) {
    val profile = uiState.profile
    var displayName by remember(profile.userId, profile.displayName) { mutableStateOf(profile.displayName) }
    var address by remember(profile.userId, profile.address) { mutableStateOf(profile.address) }
    var selectedCity by remember(profile.userId, profile.city) { mutableStateOf(TwiggyCity.fromName(profile.city)) }
    var selectedDiet by remember(profile.userId, profile.diet) { mutableStateOf(DietType.fromCode(profile.diet)) }
    var selectedAllergens by remember(profile.userId, profile.allergens) { mutableStateOf(profile.allergens.toSet()) }
    var budgetText by remember(profile.userId, profile.defaultBudget) { mutableStateOf(profile.defaultBudget.toString()) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .widthIn(max = 680.dp)
            .fillMaxSize()
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = CardamomTeal)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "These preferences are enforced strictly in Kotlin code inside GuardrailEngine — Genie can never bypass them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Display Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Text("Delivery City", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TwiggyCity.entries.forEach { city ->
                    FilterChip(
                        selected = selectedCity == city,
                        onClick = {
                            selectedCity = city
                            if (address.isBlank() || TwiggyCity.entries.any { it.defaultAddress == address }) {
                                address = city.defaultAddress
                            }
                        },
                        label = { Text(city.displayName) }
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Delivery Address") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Text("Diet Guardrail", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DietType.entries.forEach { diet ->
                    FilterChip(
                        selected = selectedDiet == diet,
                        onClick = { selectedDiet = diet },
                        label = { Text(diet.label) }
                    )
                }
            }
        }
        item {
            Text("Strict Allergen Blocklist", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AllergenCatalog.ALL.forEach { code ->
                    val checked = selectedAllergens.contains(code)
                    FilterChip(
                        selected = checked,
                        onClick = {
                            selectedAllergens = if (checked) selectedAllergens - code else selectedAllergens + code
                        },
                        label = { Text(AllergenCatalog.label(code)) }
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = budgetText,
                onValueChange = { budgetText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Default Budget (₹)") },
                supportingText = { Text("Orders above ₹2,000 always require a second explicit confirmation.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Button(
                onClick = {
                    val budget = (budgetText.toIntOrNull() ?: 500).coerceIn(50, 50000)
                    onSaveProfile(displayName, address, selectedCity, selectedDiet, selectedAllergens.toList(), budget)
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_profile_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save Guardrails & Profile")
            }
        }
    }
}

@Composable
private fun EvalsSection(
    uiState: TwiggyUiState,
    onRunEval: (Int) -> Unit
) {
    val eval = uiState.evalState
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .widthIn(max = 680.dp)
            .fillMaxSize()
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Assessment, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("End-to-End Safety Benchmark", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Executes the real Twiggy intents.json dataset against TwiggyMcpToolServer, GuardrailEngine & InjectionSanitizer — checking diet, allergens, closed kitchens, >₹2,000 traps, clarifying questions, and prompt injections.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onRunEval(25) },
                            enabled = !eval.running,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("run_eval_25_button")
                        ) {
                            Text("Run 25 Intents")
                        }
                        Button(
                            onClick = { onRunEval(40) },
                            enabled = !eval.running,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("run_eval_40_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Run All 40")
                        }
                    }
                    if (eval.running) {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = {
                                if (eval.progressTotal == 0) 0f else eval.progressDone.toFloat() / eval.progressTotal
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("Running ${eval.progressDone}/${eval.progressTotal}…", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        eval.summary?.let { summary ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTile("Success", "${summary.successRatePercent}%", "${summary.passedCount}/${summary.totalRun}", VegGreen, Modifier.weight(1f))
                    MetricTile("Violations", "${summary.violationCount}", "constraint hits", if (summary.violationCount == 0) VegGreen else DangerRed, Modifier.weight(1f))
                    MetricTile("Avg Tools", String.format("%.1f", summary.avgToolCalls), String.format("%.1fms", summary.avgLatencyMs), CardamomTeal, Modifier.weight(1f))
                }
            }
            items(summary.results, key = { it.intentId }) { res ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (res.passed) MaterialTheme.colorScheme.outlineVariant else DangerRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (res.passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (res.passed) VegGreen else DangerRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("#${res.intentId} • ${res.text}", style = MaterialTheme.typography.titleSmall)
                            Text(res.profileSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${res.outcomeLabel} • ${res.toolCalls} tool calls • ${res.latencyMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (res.passed) CardamomTeal else DangerRed
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    sub: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineMedium, color = accent, fontWeight = FontWeight.Bold)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun McpInspectorSection(
    uiState: TwiggyUiState,
    toolServer: TwiggyMcpToolServer?,
    onGenerateToken: () -> Unit,
    onCopyJson: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .widthIn(max = 680.dp)
            .fillMaxSize()
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Eval Bearer Token Generator", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Mirrors the POST /api/eval/token contract using your current profile (${uiState.profile.city}, ${uiState.profile.diet}, ₹${uiState.profile.defaultBudget}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onGenerateToken,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("mint_eval_token_button")
                    ) {
                        Text("Mint Scoped MCP Test Token")
                    }
                    uiState.generatedEvalTokenJson?.let { json ->
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("POST /api/eval/token response", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { onCopyJson(json) }) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy token JSON", modifier = Modifier.size(18.dp))
                                    }
                                }
                                Text(json, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("8 Exposed MCP Tool Schemas (/mcp)", style = MaterialTheme.typography.titleMedium)
        }
        items(toolServer?.toolSchemas.orEmpty(), key = { it.name }) { tool ->
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = CardamomTeal, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tool.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))
                    Text("Input: ${tool.inputSchemaJson}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text("Guardrail: ${tool.guardrailPolicy}", style = MaterialTheme.typography.bodySmall, color = CardamomTeal)
                }
            }
        }
    }
}
