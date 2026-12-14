package com.example.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.app.BridgeUiState
import com.example.ui.theme.LocalArchiveColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BridgeSettingsSheet(
    settings: BridgeSettings,
    bridgeUiState: BridgeUiState,
    onDismiss: () -> Unit,
    onSave: (
        endpointUrl: String,
        protocol: BridgeProtocol,
        authToken: String,
        selectedModel: String,
        timeoutSeconds: Int,
        enableStreaming: Boolean,
        useMockProvider: Boolean
    ) -> Unit,
    onTestConnection: (BridgeSettings) -> Unit,
    onFetchModels: (BridgeSettings) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit
) {
    var endpointUrl by remember(settings.endpointUrl) { mutableStateOf(settings.endpointUrl) }
    var protocol by remember(settings.protocol) { mutableStateOf(settings.protocol) }
    var authToken by remember(settings.authToken) { mutableStateOf(settings.authToken) }
    var showToken by remember { mutableStateOf(false) }
    var selectedModel by remember(settings.selectedModel) { mutableStateOf(settings.selectedModel) }
    var timeoutSeconds by remember(settings.timeoutSeconds) { mutableFloatStateOf(settings.timeoutSeconds.toFloat()) }
    var enableStreaming by remember(settings.enableStreaming) { mutableStateOf(settings.enableStreaming) }
    var useMockProvider by remember(settings.useMockProvider) { mutableStateOf(settings.useMockProvider) }

    fun draftSettings() = settings.copy(
        endpointUrl = endpointUrl.trim(),
        protocol = protocol,
        authToken = authToken.trim(),
        selectedModel = selectedModel.trim(),
        timeoutSeconds = timeoutSeconds.toInt(),
        enableStreaming = enableStreaming,
        useMockProvider = useMockProvider
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        val archiveColors = LocalArchiveColors.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SmartToy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text("C-3PO Archive Bridge", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Pure C-3PO MCP Queue for deep 3-page reading comprehension & 3D Page Space",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1-Tap C-3PO Preset Button
            FilledTonalButton(
                onClick = {
                    endpointUrl = "http://127.0.0.1:8787"
                    protocol = BridgeProtocol.C3PO_QUEUE
                    selectedModel = "c3po-deep-vision"
                    enableStreaming = false
                    useMockProvider = false
                    onTestConnection(
                        settings.copy(
                            endpointUrl = "http://127.0.0.1:8787",
                            protocol = BridgeProtocol.C3PO_QUEUE,
                            selectedModel = "c3po-deep-vision",
                            enableStreaming = false,
                            useMockProvider = false
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("1-Tap Preset: C-3PO Local Queue (127.0.0.1:8787)")
            }

            // Protocol Mode Selector
            Text(
                text = "BACKEND MODE",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BridgeProtocol.entries.forEach { option ->
                    FilterChip(
                        selected = protocol == option,
                        onClick = { protocol = option },
                        label = { Text(option.label) },
                        modifier = Modifier.testTag("protocol_${option.name.lowercase()}")
                    )
                }
            }
            Text(
                text = protocol.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Endpoint URL
            OutlinedTextField(
                value = endpointUrl,
                onValueChange = { endpointUrl = it },
                label = { Text("Bridge Endpoint URL") },
                placeholder = { Text("http://127.0.0.1:8787") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bridge_endpoint_input")
            )

            // Auth Token (Optional)
            OutlinedTextField(
                value = authToken,
                onValueChange = { authToken = it },
                label = { Text("Bearer Auth Token (Optional, Keystore Encrypted)") },
                leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showToken = !showToken }) {
                        Icon(
                            imageVector = if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Toggle token visibility"
                        )
                    }
                },
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bridge_token_input")
            )

            // Timeout Slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Request Timeout", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "${timeoutSeconds.toInt()}s",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = timeoutSeconds,
                    onValueChange = { timeoutSeconds = it },
                    valueRange = 15f..300f,
                    steps = 18
                )
            }

            // Test Connection & Fetch Models Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onTestConnection(draftSettings()) },
                    enabled = !bridgeUiState.isTesting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("test_connection_button")
                ) {
                    if (bridgeUiState.isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Test Bridge")
                    }
                }
                OutlinedButton(
                    onClick = { onFetchModels(draftSettings()) },
                    enabled = !bridgeUiState.isFetchingModels,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("fetch_models_button")
                ) {
                    if (bridgeUiState.isFetchingModels) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Fetch Models")
                    }
                }
            }

            // Connection Status Feedback
            bridgeUiState.healthStatus?.let { status ->
                val accent = if (status.reachable) archiveColors.connectedBadge else MaterialTheme.colorScheme.error
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (status.reachable) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = accent
                        )
                        Text(status.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            bridgeUiState.lastError?.takeIf { bridgeUiState.healthStatus == null || bridgeUiState.healthStatus.reachable }?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            if (bridgeUiState.availableModels.isNotEmpty()) {
                Text(
                    text = "AVAILABLE ENGINE PROFILES",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    bridgeUiState.availableModels.forEach { model ->
                        FilterChip(
                            selected = selectedModel == model.id,
                            onClick = { selectedModel = model.id },
                            label = { Text(model.displayName) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = selectedModel,
                onValueChange = { selectedModel = it },
                label = { Text("Active Engine ID") },
                placeholder = { Text("c3po-deep-vision") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("selected_model_input")
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Mock AI Provider Toggle (Dev / Testing)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Science,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("Offline Mock Extractor (Dev Mode)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Local instant heuristic preview when C-3PO bridge is offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = useMockProvider,
                        onCheckedChange = { useMockProvider = it },
                        modifier = Modifier.testTag("mock_provider_switch")
                    )
                }
            }

            // Theme Mode Switch
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DarkMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("Dark Archival Charcoal Theme", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Toggle between Dark Charcoal and Academic Parchment light mode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.darkTheme,
                        onCheckedChange = onToggleDarkTheme,
                        modifier = Modifier.testTag("dark_theme_switch")
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    onSave(
                        endpointUrl,
                        protocol,
                        authToken,
                        selectedModel,
                        timeoutSeconds.toInt(),
                        enableStreaming,
                        useMockProvider
                    )
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_bridge_settings_button")
            ) {
                Text("Save C-3PO Bridge Settings")
            }
        }
    }
}
