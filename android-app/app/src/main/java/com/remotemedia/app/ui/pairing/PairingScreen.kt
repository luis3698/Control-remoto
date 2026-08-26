package com.remotemedia.app.ui.pairing

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.remotemedia.app.R
import com.remotemedia.app.network.ConnectionState
import com.remotemedia.app.ui.components.Brand
import kotlinx.serialization.json.Json

private val QR_JSON = Json { ignoreUnknownKeys = true }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingScreen(viewModel: PairingViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val connectingToName by viewModel.connectingToName.collectAsState()
    val discovered by viewModel.discovered.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()

    var manualIp by remember { mutableStateOf("") }
    var manualPort by remember { mutableStateOf("8787") }
    var pin by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) }

    // Only scans the network when the user actually opens "advanced" --
    // QR is now the primary path, no need for a UDP broadcast on every
    // screen visit if the user never touches that section.
    LaunchedEffect(showAdvanced) { if (showAdvanced) viewModel.scan() }

    Scaffold { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 24.dp),
        ) {
            item { BrandHeader() }

            item { QrPairingCard(viewModel) }

            item {
                TextButton(onClick = { showAdvanced = !showAdvanced }) {
                    Text(if (showAdvanced) "Ocultar opciones avanzadas" else "Opciones avanzadas (buscar PC / IP manual)")
                }
            }

            if (showAdvanced) {
                item {
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("PCs encontradas en tu red", style = MaterialTheme.typography.titleMedium)
                            if (isScanning) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                        if (discovered.isEmpty() && !isScanning) {
                            Text(
                                "Ninguna PC encontrada todavia.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        discovered.forEach { pc ->
                            ListItem(
                                headlineContent = { Text(pc.hostname) },
                                supportingContent = { Text("${pc.ip}:${pc.wsPort}") },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.connectTo(pc.ip, pc.wsPort, pc.hostname, pc.machineId) },
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.scan() },
                            enabled = !isScanning,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Text("Buscar de nuevo")
                        }
                    }
                }

                item {
                    SectionCard {
                        Text("O ingresa la IP manualmente", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = manualIp,
                            onValueChange = { manualIp = it },
                            label = { Text("IP de la PC") },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        OutlinedTextField(
                            value = manualPort,
                            onValueChange = { manualPort = it },
                            label = { Text("Puerto") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        Button(
                            onClick = { manualPort.toIntOrNull()?.let { port -> viewModel.connectTo(manualIp, port) } },
                            enabled = manualIp.isNotBlank() && manualPort.toIntOrNull() != null,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Text("Conectar")
                        }
                    }
                }
            }

            if (connectionState is ConnectionState.AwaitingPairing) {
                item {
                    SectionCard {
                        Text("Ingresa el codigo PIN mostrado en la bandeja de la PC", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = pin,
                            onValueChange = { pin = it },
                            label = { Text("PIN") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        Button(
                            onClick = { viewModel.submitPin(pin) },
                            enabled = pin.length == 6,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Text("Emparejar")
                        }
                    }
                }
            }

            if (connectionState is ConnectionState.Connecting) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Conectando a $connectingToName...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (connectionState is ConnectionState.Failed) {
                item {
                    Text(
                        "Error: ${(connectionState as ConnectionState.Failed).message}",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun QrPairingCard(viewModel: PairingViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var qrError by remember { mutableStateOf<String?>(null) }

    SectionCard {
        Text("Vincular con codigo QR", style = MaterialTheme.typography.titleMedium)
        Text(
            "La forma mas rapida: escanea el codigo que muestra la bandeja de la PC (clic derecho en su icono → \"Vincular nuevo dispositivo\")",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )
        Button(
            onClick = {
                qrError = null
                val options = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder()
                    .setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE)
                    .build()
                val scanner = com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(context, options)
                scanner.startScan()
                    .addOnSuccessListener { barcode ->
                        val raw = barcode.rawValue
                        if (raw == null) {
                            qrError = "Codigo QR vacio"
                            return@addOnSuccessListener
                        }
                        try {
                            val payload = QR_JSON.decodeFromString<com.remotemedia.app.pairing.QrPairingPayload>(raw)
                            viewModel.pairViaQr(payload.ip, payload.port, payload.pin, payload.machine_id)
                        } catch (e: Exception) {
                            qrError = "Ese codigo QR no es de Control Remoto"
                        }
                    }
                    .addOnFailureListener { qrError = "No se pudo escanear: ${it.message}" }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Escanear codigo QR")
        }
        qrError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun BrandHeader() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(
            painter = painterResource(R.drawable.brand_logo),
            contentDescription = null,
            modifier = Modifier.size(88.dp),
        )
        Text(
            "Control Remoto",
            style = TextStyle(
                fontSize = 26.sp,
                brush = Brush.linearGradient(listOf(Brand.Blue, Brand.Purple)),
            ),
        )
        Text("Vincula tu PC para empezar", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}
