package com.example.temporaptor

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.temporaptor.data.AppPreferencesManager
import com.example.temporaptor.data.CloudSync
import com.example.temporaptor.data.EnergyPolicy
import com.example.temporaptor.data.Esp8266SensorClient
import com.example.temporaptor.data.IotStatus
import com.example.temporaptor.data.IotSyncEngine
import com.example.temporaptor.data.ReadingStore
import com.example.temporaptor.data.UsbSerialLink
import com.example.temporaptor.ui.components.TurtleHeadIcon
import com.example.temporaptor.ui.theme.EmeraldAccent
import com.example.temporaptor.ui.theme.TemporaptorTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SensorScanActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        UsbSerialLink.init(this)
        setContent {
            TemporaptorTheme {
                SensorScanScreen(
                    onBackClick = { finish() }
                )
            }
        }
    }
}

data class DiscoveredIoTSensor(
    val name: String,
    val macAddress: String,
    val type: String,
    val signalDbm: Int,
    val isConnected: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SensorScanScreen(
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val scope = rememberCoroutineScope()
    val diag by IotStatus.state.collectAsState()

    var isScanning by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    var discoveredSensors by remember { mutableStateOf<List<DiscoveredIoTSensor>>(emptyList()) }

    suspend fun refreshSensors(): Boolean {
        val reading = Esp8266SensorClient.fetchReading(AppPreferencesManager.getEspIp(context))
        discoveredSensors = if (reading != null) {
            IotStatus.onContact(reading)
            val liveSummary = String.format(
                Locale.getDefault(),
                "%.1f°C | Aire %.1f%% | Tierra %d%% (ADC %d)",
                reading.temperatura,
                reading.humedadAire,
                reading.humedadTierra.toInt(),
                reading.adc
            )
            listOf(
                DiscoveredIoTSensor(
                    name = "WeMos D1 (${reading.transportLabel})",
                    macAddress = liveSummary,
                    type = "Clima & Sustrato (DHT11 + A0)",
                    signalDbm = reading.rssi,
                    isConnected = true
                )
            )
        } else {
            emptyList()
        }
        IotSyncEngine.refreshCounters(context)
        return reading != null
    }

    LaunchedEffect(Unit) {
        activity?.lifecycle?.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                if (!isScanning) refreshSensors()
                delay(EnergyPolicy.current(context).pollIntervalMs.coerceAtLeast(2000))
            }
        }
    }

    LaunchedEffect(isScanning) {
        if (isScanning) {
            val found = refreshSensors()
            isScanning = false
            val msg = if (found) "Placa WeMos D1 encontrada" else "No se encontró ninguna placa (USB ni Wi-Fi)"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TurtleHeadIcon(size = 28.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Sensores IoT Terrario", fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Regresar")
                    }
                },
                actions = {
                    IconButton(onClick = { isScanning = true }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Escanear")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Placa conectada",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Button(
                        onClick = { isScanning = true },
                        enabled = !isScanning,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Buscando...")
                        } else {
                            Icon(Icons.Default.Sensors, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buscar")
                        }
                    }
                }
            }

            if (discoveredSensors.isEmpty() && !isScanning) {
                item {
                    Text(
                        text = "No hay placa conectada. Enchúfala con un cable USB-OTG o conecta el teléfono " +
                                "a la misma red Wi-Fi (o a la red de respaldo TempoRaptor_IoT).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(discoveredSensors) { sensor -> SensorRow(sensor) }

            item {
                DiagCard(title = "Canales de comunicación", icon = Icons.Default.Usb) {
                    DiagLine("Canal activo", diag.transport)
                    DiagLine("Cable USB-OTG (serie 115200)", diag.usbState)
                    DiagLine("Wi-Fi de la placa", if (diag.boardWifi.isBlank()) "—" else diag.boardWifi +
                            if (diag.boardRssi != 0) " · ${diag.boardRssi} dBm" else "")
                    DiagLine(
                        "Último contacto",
                        if (diag.lastContactAt == 0L) "—" else timeFmt.format(Date(diag.lastContactAt))
                    )
                    Text(
                        text = "Orden de búsqueda: USB → última IP → descubrimiento UDP → barrido de la red → red de respaldo 192.168.4.1.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                DiagCard(title = "Seguridad e integridad", icon = Icons.Default.Shield) {
                    DiagLine("Clave HMAC-SHA256", if (diag.keyConfigured) "Configurada (256 bits)" else "FALTA iot.hmacKey", ok = diag.keyConfigured)
                    DiagLine("Mensajes con firma válida", diag.verifiedMessages.toString(), ok = true)
                    DiagLine("Mensajes rechazados", diag.rejectedMessages.toString(), ok = diag.rejectedMessages == 0L)
                    DiagLine("Sensor DHT11", if (diag.boardSensorOk) "Respondiendo" else "FALLA (alarma activa)", ok = diag.boardSensorOk)
                    Text(
                        text = "Cada lectura viene firmada por la placa y se descarta si fue alterada o es una respuesta vieja repetida. " +
                                "Las órdenes se firman con un nonce de un solo uso.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                DiagCard(title = "Almacenamiento y sincronización", icon = Icons.Default.Storage) {
                    DiagLine("Búfer en la placa", "${diag.boardBufferCount} / 360 muestras (1 cada 30 s)")
                    DiagLine("Lecturas guardadas en el teléfono", diag.localTotal.toString())
                    DiagLine("Pendientes de subir a la nube", diag.localUnsynced.toString(), ok = diag.localUnsynced == 0)
                    DiagLine("Órdenes en espera para la placa", diag.pendingCommands.toString(), ok = diag.pendingCommands == 0)
                    DiagLine(
                        "Nube (Google Sheets)",
                        if (!diag.cloudConfigured) "Sin configurar" else diag.lastCloudResult +
                                if (diag.lastCloudSyncAt != 0L) " · ${timeFmt.format(Date(diag.lastCloudSyncAt))}" else "",
                        ok = diag.cloudConfigured
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                isSyncing = true
                                scope.launch {
                                    val r = CloudSync.syncNow(context)
                                    isSyncing = false
                                    val msg = when (r) {
                                        CloudSync.Result.OK -> "Lecturas subidas a la nube"
                                        CloudSync.Result.NOTHING_TO_SEND -> "No hay lecturas pendientes"
                                        CloudSync.Result.NOT_CONFIGURED -> "Configura sync.scriptUrl para subir a la nube. Los datos siguen guardados en el teléfono."
                                        CloudSync.Result.NO_INTERNET -> "Sin Internet: se subirán al volver la conexión"
                                        CloudSync.Result.FAILED -> "Error al subir: se reintentará automáticamente"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            },
                            enabled = !isSyncing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isSyncing) "Subiendo…" else "Sincronizar", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val where = withContext(Dispatchers.IO) { ReadingStore.get(context).exportCsv(context) }
                                    Toast.makeText(
                                        context,
                                        where?.let { "CSV guardado en $it" } ?: "No se pudo exportar el CSV",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Exportar CSV", fontSize = 12.sp)
                        }
                    }
                }
            }

            item {
                DiagCard(title = "Consumo de energía", icon = Icons.Default.BatteryChargingFull) {
                    DiagLine(
                        "Teléfono",
                        diag.phoneEnergy.label + if (diag.phoneBattery >= 0) " · ${diag.phoneBattery} %" else ""
                    )
                    DiagLine("Consulta a la placa cada", "${diag.pollIntervalMs / 1000} s (solo con la app abierta)")
                    DiagLine(
                        "Placa",
                        if (diag.boardEnergy.isBlank() || diag.boardEnergy == "—") "—"
                        else "Modo ${diag.boardEnergy} · muestreo ${diag.boardSampleMs / 1000} s"
                    )
                    DiagLine(
                        "Radio de la placa",
                        if (diag.boardTxDbm > 0f) "modem-sleep · TX ${diag.boardTxDbm} dBm · AP solo de respaldo" else "—"
                    )
                    Text(
                        text = "Con batería baja la app consulta con menos frecuencia, deja de barrer la red y junta más lecturas antes de subirlas.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SensorRow(sensor: DiscoveredIoTSensor) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (sensor.isConnected) EmeraldAccent else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(16.dp)
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Sensors,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = sensor.name,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${sensor.type} • ${sensor.macAddress}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (sensor.isConnected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Conectado",
                    tint = EmeraldAccent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun DiagCard(title: String, icon: ImageVector, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            content()
        }
    }
}

@Composable
private fun DiagLine(label: String, value: String, ok: Boolean? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            color = when (ok) {
                true -> EmeraldAccent
                false -> MaterialTheme.colorScheme.error
                null -> MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.weight(1f)
        )
    }
}
