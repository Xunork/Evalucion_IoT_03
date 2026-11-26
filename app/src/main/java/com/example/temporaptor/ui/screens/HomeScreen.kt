package com.example.temporaptor.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.temporaptor.SensorScanActivity
import com.example.temporaptor.data.AppPreferencesManager
import com.example.temporaptor.data.Esp8266Reading
import com.example.temporaptor.data.IotDiagnostics
import java.text.SimpleDateFormat
import java.util.Date
import com.example.temporaptor.data.SensorStatus
import com.example.temporaptor.data.Terrarium
import com.example.temporaptor.ui.components.AddEditTerrariumDialog
import com.example.temporaptor.ui.components.AppNotificationPermissionDialog
import com.example.temporaptor.ui.components.QuickControlCard
import com.example.temporaptor.ui.components.SensorCard
import com.example.temporaptor.ui.components.TerrariumNotificationDialog
import com.example.temporaptor.ui.components.TerrariumNotificationItem
import com.example.temporaptor.ui.components.TurtleHeadIcon
import com.example.temporaptor.ui.theme.AirHumidityBlue
import com.example.temporaptor.ui.theme.EmeraldAccent
import com.example.temporaptor.ui.theme.JungleGreenPrimary
import com.example.temporaptor.ui.theme.SoilMoistureCyan
import com.example.temporaptor.ui.theme.TempOrange
import com.example.temporaptor.ui.theme.WarmTerracotta
import java.util.Locale

@Composable
fun HomeScreen(
    terrarium: Terrarium?,
    onSaveTerrarium: (Terrarium) -> Unit,
    onDeleteTerrarium: () -> Unit,
    onOpenSpeciesGuide: () -> Unit,
    onToggleHeatLamp: (Boolean) -> Unit,
    onToggleMisting: (Boolean) -> Unit,
    onToggleSoilIrrigation: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    liveEspReading: Esp8266Reading? = null,
    linkStatus: IotDiagnostics = IotDiagnostics(),
    espIp: String = "",
    onUpdateEspConfig: (ip: String) -> Unit = { }
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showAddOrEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showEspIpDialog by remember { mutableStateOf(false) }
    var ipInputText by remember(espIp) { mutableStateOf(espIp) }

    var isNotifAccepted by remember { mutableStateOf(AppPreferencesManager.isNotifAccepted(context)) }

    val displayTemp = liveEspReading?.temperatura ?: terrarium?.currentTemp ?: 0f
    val displayAirHum = liveEspReading?.humedadAire ?: terrarium?.currentAirHumidity ?: 0f
    val displaySoilHum = liveEspReading?.humedadTierra ?: terrarium?.currentSoilHumidity ?: 0f

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .size(44.dp)
                            .border(1.dp, EmeraldAccent, RoundedCornerShape(12.dp))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            TurtleHeadIcon(size = 28.dp)
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "TempoRaptor",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Monitoreo de Terrario en Tiempo Real",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .size(40.dp)
                        .clickable { showNotificationsDialog = true }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "Notificaciones",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = if (liveEspReading != null) EmeraldAccent else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(16.dp)
                    ),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (liveEspReading != null) EmeraldAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Wifi,
                                    contentDescription = null,
                                    tint = if (liveEspReading != null) EmeraldAccent else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (liveEspReading != null) {
                                    "🟢 Placa WeMos D1 En Vivo (${liveEspReading.transportLabel})"
                                } else {
                                    "⚪ Esperando conexión con placa WeMos D1..."
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (liveEspReading != null) EmeraldAccent else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (liveEspReading != null) {
                                    String.format(
                                        Locale.getDefault(),
                                        "Temp: %.2f °C  |  Aire: %.1f %%  |  Tierra: %d %% (ADC: %d)",
                                        liveEspReading.temperatura,
                                        liveEspReading.humedadAire,
                                        liveEspReading.humedadTierra.toInt(),
                                        liveEspReading.adc
                                    )
                                } else {
                                    "Conecta el teléfono a la misma red Wi-Fi que la placa o por cable USB-OTG"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                ipInputText = espIp
                                showEspIpDialog = true
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("IP WeMos D1", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                val intent = Intent(context, SensorScanActivity::class.java)
                                context.startActivity(intent)
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Sensors, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sensores IoT", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (liveEspReading != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "🔒 Datos verificados con firma HMAC-SHA256" +
                                    (if (liveEspReading.energyMode.isNotBlank()) " · placa en modo ${liveEspReading.energyMode}" else "") +
                                    (if (linkStatus.localUnsynced > 0) " · ${linkStatus.localUnsynced} lecturas por sincronizar" else ""),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (linkStatus.disconnectedSince != 0L) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "⚠️ Sin conexión con la placa desde las " +
                                            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(linkStatus.disconnectedSince)),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "Plan de contingencia activo: la placa sigue controlando el terrario por sí sola " +
                                            "(alarma y servo) con los últimos rangos, guarda una lectura cada 30 s (hasta 3 h) " +
                                            "y la app la descargará al reconectar. " +
                                            (if (linkStatus.pendingCommands > 0) "Órdenes en espera: ${linkStatus.pendingCommands}. " else "") +
                                            "Reintentando por USB, Wi-Fi y la red de respaldo TempoRaptor_IoT…",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (terrarium == null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(76.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                TurtleHeadIcon(size = 44.dp)
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Configura tu Terrario desde Cero",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Agrega tu reptil eligiendo su temperatura mínima y máxima, humedad del aire y humedad de tierra para vincularlo a los sensores en tiempo real.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        Button(
                            onClick = { showAddOrEditDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Agregar Animal desde Cero", fontWeight = FontWeight.Bold, color = Color.White)
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = onOpenSpeciesGuide,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Elegir desde Guía de Especies", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                val activeTerrarium = terrarium.copy(
                    currentTemp = displayTemp,
                    currentAirHumidity = displayAirHum,
                    currentSoilHumidity = displaySoilHum
                )
                val isAllOptimal = activeTerrarium.tempStatus == SensorStatus.OPTIMAL &&
                        activeTerrarium.airHumidityStatus == SensorStatus.OPTIMAL &&
                        activeTerrarium.soilHumidityStatus == SensorStatus.OPTIMAL

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(JungleGreenPrimary, Color(0xFF0F3822))
                                )
                            )
                            .border(1.dp, EmeraldAccent.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                            .padding(20.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp)
                                ) {
                                    Text(
                                        text = activeTerrarium.name.uppercase(Locale.getDefault()),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldAccent
                                    )
                                    Text(
                                        text = activeTerrarium.reptileName,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = activeTerrarium.species,
                                        fontSize = 13.sp,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isAllOptimal) EmeraldAccent.copy(alpha = 0.25f) else WarmTerracotta.copy(alpha = 0.4f),
                                    modifier = Modifier.clickable { showNotificationsDialog = true }
                                ) {
                                    Text(
                                        text = if (isAllOptimal) "✓ Óptimo" else "⚠️ En Alerta",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TerrariumQuickStat(
                                    label = "Temperatura",
                                    value = String.format(Locale.getDefault(), "%.1f °C", displayTemp),
                                    icon = Icons.Default.Thermostat
                                )
                                TerrariumQuickStat(
                                    label = "Humedad Aire",
                                    value = String.format(Locale.getDefault(), "%.1f %%", displayAirHum),
                                    icon = Icons.Default.WaterDrop
                                )
                                TerrariumQuickStat(
                                    label = "Humedad Tierra",
                                    value = "${displaySoilHum.toInt()} %",
                                    icon = Icons.Default.Grass
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showAddOrEditDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Editar Rangos", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = { showDeleteConfirmDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Cambiar Animal", color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = "Lecturas del Terrario en Tiempo Real",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Comparación en vivo frente a los rangos ideales de ${activeTerrarium.reptileName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                SensorCard(
                    title = "Temperatura del Aire",
                    subtitle = "Sensor DHT11 (Pin D2)",
                    valueText = String.format(Locale.getDefault(), "%.1f", displayTemp),
                    unit = "°C",
                    currentValue = displayTemp,
                    minValue = activeTerrarium.minTemp,
                    maxValue = activeTerrarium.maxTemp,
                    maxGaugeRange = 45.0f,
                    status = activeTerrarium.tempStatus,
                    accentColor = TempOrange,
                    icon = Icons.Default.Thermostat,
                    actionButtonText = if (activeTerrarium.heatLampActive) "Apagar Calefacción" else "Activar Calefacción",
                    isDeviceActive = activeTerrarium.heatLampActive,
                    onToggleDevice = { onToggleHeatLamp(!activeTerrarium.heatLampActive) }
                )

                Spacer(modifier = Modifier.height(12.dp))

                SensorCard(
                    title = "Humedad del Aire",
                    subtitle = "Higrómetro DHT11 (Pin D2)",
                    valueText = String.format(Locale.getDefault(), "%.1f", displayAirHum),
                    unit = "%",
                    currentValue = displayAirHum,
                    minValue = activeTerrarium.minAirHumidity,
                    maxValue = activeTerrarium.maxAirHumidity,
                    maxGaugeRange = 100.0f,
                    status = activeTerrarium.airHumidityStatus,
                    accentColor = AirHumidityBlue,
                    icon = Icons.Default.WaterDrop,
                    actionButtonText = if (activeTerrarium.mistingActive) "Detener Nebulizador" else "Activar Nebulizador",
                    isDeviceActive = activeTerrarium.mistingActive,
                    onToggleDevice = { onToggleMisting(!activeTerrarium.mistingActive) }
                )

                Spacer(modifier = Modifier.height(12.dp))

                SensorCard(
                    title = "Humedad de Tierra (Sustrato)",
                    subtitle = if (liveEspReading != null && liveEspReading.adc > 0) {
                        "Sonda Analógica Pin A0 • Lectura ADC: ${liveEspReading.adc}"
                    } else {
                        "Sonda de Suelo Pin A0"
                    },
                    valueText = "${displaySoilHum.toInt()}",
                    unit = "%",
                    currentValue = displaySoilHum,
                    minValue = activeTerrarium.minSoilHumidity,
                    maxValue = activeTerrarium.maxSoilHumidity,
                    maxGaugeRange = 100.0f,
                    status = activeTerrarium.soilHumidityStatus,
                    accentColor = SoilMoistureCyan,
                    icon = Icons.Default.Grass,
                    actionButtonText = if (activeTerrarium.soilIrrigationActive) "Cerrar Servo / Riego" else "Abrir Servo / Riego (Pin D1)",
                    isDeviceActive = activeTerrarium.soilIrrigationActive,
                    onToggleDevice = { onToggleSoilIrrigation(!activeTerrarium.soilIrrigationActive) }
                )

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Actuadores del Terrario",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickControlCard(
                        title = "Calefacción",
                        subtitle = "Control Térmico",
                        icon = Icons.Default.ElectricBolt,
                        activeColor = TempOrange,
                        isActive = activeTerrarium.heatLampActive,
                        onToggle = onToggleHeatLamp,
                        modifier = Modifier.weight(1f)
                    )

                    QuickControlCard(
                        title = "Servo / Riego",
                        subtitle = "Pin D1 + Buzzer D6",
                        icon = Icons.Default.Opacity,
                        activeColor = AirHumidityBlue,
                        isActive = activeTerrarium.soilIrrigationActive,
                        onToggle = onToggleSoilIrrigation,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        if (showAddOrEditDialog) {
            AddEditTerrariumDialog(
                initialTerrarium = terrarium,
                liveTemp = liveEspReading?.temperatura,
                liveAirHum = liveEspReading?.humedadAire,
                liveSoilHum = liveEspReading?.humedadTierra,
                onDismiss = { showAddOrEditDialog = false },
                onSaveTerrarium = { saved ->
                    onSaveTerrarium(saved)
                    showAddOrEditDialog = false
                }
            )
        }

        if (showDeleteConfirmDialog && terrarium != null) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmDialog = false },
                title = { Text("¿Cambiar o eliminar a ${terrarium.reptileName}?", fontWeight = FontWeight.Bold) },
                text = { Text("Se borrará la configuración actual para que puedas registrar un nuevo animal desde cero o elegir otro de la guía de especies.") },
                confirmButton = {
                    Button(
                        onClick = {
                            onDeleteTerrarium()
                            showDeleteConfirmDialog = false
                            Toast.makeText(context, "Terrario reiniciado. Puedes agregar un nuevo animal.", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Reiniciar Terrario", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirmDialog = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        if (!isNotifAccepted) {
            AppNotificationPermissionDialog(
                onAllow = {
                    AppPreferencesManager.setNotifAccepted(context, true)
                    isNotifAccepted = true
                },
                onDeny = {
                    isNotifAccepted = true
                }
            )
        }

        if (showNotificationsDialog) {
            val liveNotifications = buildLiveNotifications(terrarium, displayTemp, displayAirHum, displaySoilHum, liveEspReading != null)
            TerrariumNotificationDialog(
                onDismiss = { showNotificationsDialog = false },
                notifications = liveNotifications
            )
        }

        if (showEspIpDialog) {
            AlertDialog(
                onDismissRequest = { showEspIpDialog = false },
                title = { Text("Conexión WeMos D1 (ESP8266)", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(
                            text = "Conecta el teléfono a la misma red Wi-Fi que la placa. Si dejas la IP vacía, la app busca la placa sola en la red:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = ipInputText,
                            onValueChange = { ipInputText = it },
                            label = { Text("IP de la placa (opcional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onUpdateEspConfig(ipInputText)
                            showEspIpDialog = false
                            Toast.makeText(context, "Configuración de conexión guardada", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("Guardar", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEspIpDialog = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }
    }
}

private fun buildLiveNotifications(
    terrarium: Terrarium?,
    temp: Float,
    airHum: Float,
    soilHum: Float,
    isBoardConnected: Boolean
): List<TerrariumNotificationItem> {
    val list = mutableListOf<TerrariumNotificationItem>()

    if (isBoardConnected) {
        list.add(
            TerrariumNotificationItem(
                id = "conn",
                title = "📡 Placa WeMos D1 Conectada",
                message = String.format(Locale.getDefault(), "Recibiendo datos en vivo: %.1f°C | Aire %.1f%% | Tierra %d%%.", temp, airHum, soilHum.toInt()),
                timeAgo = "Ahora mismo",
                isCritical = false
            )
        )
    } else {
        list.add(
            TerrariumNotificationItem(
                id = "noconn",
                title = "⚠️ Sin señal de sensores",
                message = "Aún no se detecta la placa WeMos D1 en la red Wi-Fi.",
                timeAgo = "Ahora mismo",
                isCritical = true
            )
        )
    }

    if (terrarium != null) {
        if (temp < terrarium.minTemp || temp > terrarium.maxTemp) {
            list.add(
                TerrariumNotificationItem(
                    id = "temp",
                    title = "🌡️ Temperatura fuera de rango (${String.format(Locale.getDefault(), "%.1f°C", temp)})",
                    message = "El rango ideal de ${terrarium.reptileName} es ${terrarium.minTemp}°C - ${terrarium.maxTemp}°C.",
                    timeAgo = "En vivo",
                    isCritical = true
                )
            )
        }
        if (airHum < terrarium.minAirHumidity || airHum > terrarium.maxAirHumidity) {
            list.add(
                TerrariumNotificationItem(
                    id = "air",
                    title = "💧 Humedad del aire fuera de rango (${String.format(Locale.getDefault(), "%.1f%%", airHum)})",
                    message = "El rango ideal para ${terrarium.reptileName} es ${terrarium.minAirHumidity.toInt()}% - ${terrarium.maxAirHumidity.toInt()}%.",
                    timeAgo = "En vivo",
                    isCritical = true
                )
            )
        }
        if (soilHum < terrarium.minSoilHumidity || soilHum > terrarium.maxSoilHumidity) {
            list.add(
                TerrariumNotificationItem(
                    id = "soil",
                    title = "🌱 Humedad de tierra fuera de rango (${soilHum.toInt()}%)",
                    message = "El rango ideal del sustrato es ${terrarium.minSoilHumidity.toInt()}% - ${terrarium.maxSoilHumidity.toInt()}%.",
                    timeAgo = "En vivo",
                    isCritical = true
                )
            )
        }
        if (list.size == 1 && isBoardConnected) {
            list.add(
                TerrariumNotificationItem(
                    id = "ok",
                    title = "✅ Parámetros Óptimos para ${terrarium.reptileName}",
                    message = "Temperatura, humedad del aire y sustrato están dentro del rango configurado.",
                    timeAgo = "En vivo",
                    isCritical = false
                )
            )
        }
    }
    return list
}

@Composable
private fun TerrariumQuickStat(
    label: String,
    value: String,
    icon: ImageVector
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(
                text = value,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.75f)
            )
        }
    }
}
