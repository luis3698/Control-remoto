package com.remotemedia.app.ui.pairing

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.remotemedia.app.network.ConnectionState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingScreen(viewModel: PairingViewModel) {
    val connectionState by viewModel.connectionState.collectAsState()
    val discovered by viewModel.discovered.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()

    var manualIp by remember { mutableStateOf("") }
    var manualPort by remember { mutableStateOf("8787") }
    var pin by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { viewModel.scan() }

    Scaffold(topBar = { TopAppBar(title = { Text("Vincular con tu PC") }) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PCs encontradas en tu red", style = MaterialTheme.typography.titleMedium)
                if (isScanning) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            }

            if (discovered.isEmpty() && !isScanning) {
                Text("Ninguna PC encontrada todavia.", style = MaterialTheme.typography.bodyMedium)
            }

            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                items(discovered) { pc ->
                    ListItem(
                        headlineContent = { Text(pc.hostname) },
                        supportingContent = { Text("${pc.ip}:${pc.wsPort}") },
                        modifier = Modifier.clickable { viewModel.connectTo(pc.ip, pc.wsPort) },
                    )
                }
            }

            OutlinedButton(onClick = { viewModel.scan() }, enabled = !isScanning) {
                Text("Buscar de nuevo")
            }

            HorizontalDivider()

            Text("O ingresa la IP manualmente", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = manualIp,
                onValueChange = { manualIp = it },
                label = { Text("IP de la PC") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = manualPort,
                onValueChange = { manualPort = it },
                label = { Text("Puerto") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { manualPort.toIntOrNull()?.let { port -> viewModel.connectTo(manualIp, port) } },
                enabled = manualIp.isNotBlank() && manualPort.toIntOrNull() != null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Conectar")
            }

            if (connectionState is ConnectionState.AwaitingPairing) {
                HorizontalDivider()
                Text("Ingresa el codigo PIN mostrado en la bandeja de la PC", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text("PIN") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { viewModel.submitPin(pin) },
                    enabled = pin.length == 6,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Emparejar")
                }
            }

            if (connectionState is ConnectionState.Connecting) {
                Text("Conectando...", style = MaterialTheme.typography.bodyMedium)
            }
            if (connectionState is ConnectionState.Failed) {
                Text(
                    "Error: ${(connectionState as ConnectionState.Failed).message}",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
