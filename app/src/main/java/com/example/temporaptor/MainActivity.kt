package com.example.temporaptor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.collectAsState
import com.example.temporaptor.data.CommandResult
import com.example.temporaptor.data.EnergyPolicy
import com.example.temporaptor.data.IotStatus
import com.example.temporaptor.data.IotSyncEngine
import com.example.temporaptor.data.UsbSerialLink
import com.example.temporaptor.data.AlertEvent
import com.example.temporaptor.data.AppPreferencesManager
import com.example.temporaptor.data.EnvironmentalHistoryPoint
import com.example.temporaptor.data.Esp8266Reading
import com.example.temporaptor.data.Esp8266SensorClient
import com.example.temporaptor.data.GoogleAuthManager
import com.example.temporaptor.data.ReptileCatalog
import com.example.temporaptor.data.Terrarium
import com.example.temporaptor.data.WelcomeEmailService
import com.example.temporaptor.ui.components.TurtleHeadIcon
import com.example.temporaptor.ui.screens.AnalyticsScreen
import com.example.temporaptor.ui.screens.AuthScreen
import com.example.temporaptor.ui.screens.AutomationScreen
import com.example.temporaptor.ui.screens.HomeScreen
import com.example.temporaptor.ui.screens.OnboardingScreen
import com.example.temporaptor.ui.screens.ProfileScreen
import com.example.temporaptor.ui.screens.SpeciesGuideScreen
import com.example.temporaptor.ui.screens.SplashScreen
import com.example.temporaptor.ui.theme.TemporaptorTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        UsbSerialLink.init(this)
        setContent {
            var isDarkTheme by rememberSaveable { mutableStateOf(true) }
            TemporaptorTheme(darkTheme = isDarkTheme) {
                MainAppController(
                    isDarkTheme = isDarkTheme,
                    onToggleDarkTheme = { isDarkTheme = it }
                )
            }
        }
    }
}

enum class RootAppScreen {
    SPLASH,
    ONBOARDING,
    AUTH,
    MAIN
}

enum class TempoRaptorDestinations(
    val label: String,
    val icon: ImageVector?
) {
    HOME("Terrario", null),
    SPECIES("Especies", Icons.AutoMirrored.Filled.MenuBook),
    AUTOMATION("Rangos", Icons.Default.Tune),
    ANALYTICS("Historial", Icons.Default.BarChart),
    PROFILE("Perfil", Icons.Default.Person)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppController(
    isDarkTheme: Boolean = true,
    onToggleDarkTheme: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val coroutineScope = rememberCoroutineScope()
    val linkStatus by IotStatus.state.collectAsState()

    var rootScreen by rememberSaveable { mutableStateOf(RootAppScreen.SPLASH) }
    var currentDestination by rememberSaveable { mutableStateOf(TempoRaptorDestinations.HOME) }
    var loggedInUser by rememberSaveable { mutableStateOf("Cuidador") }
    var welcomeEmailAddress by rememberSaveable { mutableStateOf<String?>(null) }
    var welcomeViaGoogle by rememberSaveable { mutableStateOf(false) }
    var welcomeEmailStatus by rememberSaveable { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            welcomeEmailAddress?.let { email ->
                WelcomeEmailService.showWelcomeNotification(context, email, loggedInUser, welcomeViaGoogle)
            }
        }
    }

    var myTerrarium by remember {
        mutableStateOf(AppPreferencesManager.loadSingleTerrarium(context))
    }

    var espIp by remember { mutableStateOf(AppPreferencesManager.getEspIp(context)) }
    var liveEspReading by remember { mutableStateOf<Esp8266Reading?>(null) }
    var liveHistory by remember { mutableStateOf<List<EnvironmentalHistoryPoint>>(emptyList()) }
    var liveAlerts by remember { mutableStateOf<List<AlertEvent>>(emptyList()) }
    var outOfRangeSensors by remember { mutableStateOf(emptySet<String>()) }

    val saveTerrarium: (Terrarium?) -> Unit = { updated ->
        myTerrarium = updated
        AppPreferencesManager.saveSingleTerrarium(context, updated)
    }

    val sendOrQueue: (String, String, String) -> Unit = { type, payload, okMessage ->
        coroutineScope.launch {
            val msg = when (Esp8266SensorClient.sendCommand(espIp, payload)) {
                CommandResult.OK -> {
                    IotSyncEngine.clearQueuedCommand(context, type)
                    okMessage
                }
                CommandResult.UNREACHABLE -> {
                    IotSyncEngine.queueCommand(context, type, payload)
                    "Placa sin conexión: la orden quedó guardada y se enviará al reconectar"
                }
                CommandResult.REJECTED -> "La placa rechazó la orden (firma o valores inválidos)"
                CommandResult.NOT_CONFIGURED -> "Falta la clave de seguridad (iot.hmacKey) en la app"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val syncActuator: (Terrarium, String) -> Unit = { t, okMessage ->
        val anyActive = t.heatLampActive || t.mistingActive || t.soilIrrigationActive
        sendOrQueue("control", Esp8266SensorClient.controlPayload(anyActive), okMessage)
    }

    val resetSessionState: () -> Unit = {
        myTerrarium = null
        liveAlerts = emptyList()
        liveHistory = emptyList()
        outOfRangeSensors = emptySet()
        welcomeEmailAddress = null
    }

    val logout: () -> Unit = {
        Toast.makeText(context, "Sesión cerrada", Toast.LENGTH_SHORT).show()
        AppPreferencesManager.endSession(context)
        resetSessionState()
        coroutineScope.launch { GoogleAuthManager.signOut(context) }
        rootScreen = RootAppScreen.AUTH
    }

    LaunchedEffect(rootScreen) {
        if (rootScreen == RootAppScreen.MAIN &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(espIp, rootScreen) {
        if (rootScreen != RootAppScreen.MAIN) return@LaunchedEffect
        IotSyncEngine.refreshCounters(context)
        activity?.lifecycle?.repeatOnLifecycle(Lifecycle.State.STARTED) {
        var lastThresholdSync = 0L
        var sensorFailureNotified = false
        while (true) {
            val plan = EnergyPolicy.current(context)
            Esp8266SensorClient.subnetScanIntervalMs = plan.subnetScanIntervalMs
            IotStatus.update {
                it.copy(phoneEnergy = plan.mode, phoneBattery = plan.batteryPercent, pollIntervalMs = plan.pollIntervalMs)
            }
            val currentIp = AppPreferencesManager.getEspIp(context).ifBlank { espIp }
            val reading = Esp8266SensorClient.fetchReading(currentIp)
            if (reading != null) {
                liveEspReading = reading
                IotSyncEngine.onReading(context, currentIp, reading, plan)

                if (!reading.sensorOk && !sensorFailureNotified) {
                    sensorFailureNotified = true
                    liveAlerts = (listOf(
                        AlertEvent(
                            id = "f_${UUID.randomUUID()}",
                            timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()),
                            title = "Falla del sensor DHT11",
                            description = "La placa no recibe lecturas de temperatura/humedad. Activó la alarma de contingencia; revisa el cable del sensor.",
                            isCritical = true
                        )
                    ) + liveAlerts).take(10)
                } else if (reading.sensorOk) {
                    sensorFailureNotified = false
                }

                val terrariumNow = myTerrarium
                val now = System.currentTimeMillis()
                if (terrariumNow != null &&
                    !reading.thresholdsMatch(terrariumNow) && now - lastThresholdSync > 5000
                ) {
                    lastThresholdSync = now
                    Esp8266SensorClient.sendThresholds(currentIp, terrariumNow)
                }

                myTerrarium?.let { current ->
                    myTerrarium = current.copy(
                        currentTemp = reading.temperatura,
                        currentAirHumidity = reading.humedadAire,
                        currentSoilHumidity = reading.humedadTierra
                    )

                    val nowStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                    val detected = mutableListOf<AlertEvent>()
                    val nowOut = mutableSetOf<String>()
                    if (reading.temperatura < current.minTemp || reading.temperatura > current.maxTemp) nowOut.add("t")
                    if (reading.humedadAire < current.minAirHumidity || reading.humedadAire > current.maxAirHumidity) nowOut.add("a")
                    if (reading.humedadTierra < current.minSoilHumidity || reading.humedadTierra > current.maxSoilHumidity) nowOut.add("s")
                    val newlyOut = nowOut - outOfRangeSensors
                    outOfRangeSensors = nowOut
                    if ("t" in newlyOut) {
                        detected.add(
                            AlertEvent(
                                id = "t_${UUID.randomUUID()}",
                                timestamp = nowStr,
                                title = "Temperatura fuera de rango (${String.format(Locale.getDefault(), "%.1f°C", reading.temperatura)})",
                                description = "El rango configurado para ${current.reptileName} es ${current.minTemp}°C - ${current.maxTemp}°C.",
                                isCritical = true
                            )
                        )
                    }
                    if ("a" in newlyOut) {
                        detected.add(
                            AlertEvent(
                                id = "a_${UUID.randomUUID()}",
                                timestamp = nowStr,
                                title = "Humedad de aire fuera de rango (${String.format(Locale.getDefault(), "%.1f%%", reading.humedadAire)})",
                                description = "El rango configurado para ${current.reptileName} es ${current.minAirHumidity.toInt()}% - ${current.maxAirHumidity.toInt()}%.",
                                isCritical = false
                            )
                        )
                    }
                    if ("s" in newlyOut) {
                        detected.add(
                            AlertEvent(
                                id = "s_${UUID.randomUUID()}",
                                timestamp = nowStr,
                                title = "Humedad de tierra fuera de rango (${reading.humedadTierra.toInt()}%)",
                                description = "El rango configurado para el sustrato es ${current.minSoilHumidity.toInt()}% - ${current.maxSoilHumidity.toInt()}%.",
                                isCritical = true
                            )
                        )
                    }
                    if (detected.isNotEmpty()) {
                        liveAlerts = (detected + liveAlerts).take(10)
                    }
                }

                val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                val newPoint = EnvironmentalHistoryPoint(
                    timeLabel = timeLabel,
                    temp = reading.temperatura,
                    airHumidity = reading.humedadAire,
                    soilHumidity = reading.humedadTierra
                )
                liveHistory = (liveHistory + newPoint).takeLast(6)
            } else {
                liveEspReading = null
                IotSyncEngine.onNoReading(context, plan)
            }
            delay(plan.pollIntervalMs)
        }
        }
    }

    when (rootScreen) {
        RootAppScreen.SPLASH -> {
            SplashScreen(
                onSplashFinished = {
                    val onboardingDone = AppPreferencesManager.isOnboardingDone(context)
                    val loggedIn = AppPreferencesManager.isLoggedIn(context)

                    if (!onboardingDone) {
                        rootScreen = RootAppScreen.ONBOARDING
                    } else if (loggedIn) {
                        loggedInUser = AppPreferencesManager.getLoggedUser(context)
                        myTerrarium = AppPreferencesManager.loadSingleTerrarium(context)
                        rootScreen = RootAppScreen.MAIN
                    } else {
                        rootScreen = RootAppScreen.AUTH
                    }
                }
            )
        }

        RootAppScreen.ONBOARDING -> {
            OnboardingScreen(
                onOnboardingFinished = {
                    AppPreferencesManager.setOnboardingDone(context, true)
                    rootScreen = if (AppPreferencesManager.isLoggedIn(context)) RootAppScreen.MAIN else RootAppScreen.AUTH
                }
            )
        }

        RootAppScreen.AUTH -> {
            AuthScreen(
                onLoginSuccess = { name, isNewRegistration, userEmail, googleIdToken ->
                    val viaGoogle = googleIdToken != null
                    resetSessionState()
                    loggedInUser = name
                    AppPreferencesManager.startSession(context, userEmail, name)
                    myTerrarium = if (isNewRegistration) null else AppPreferencesManager.loadSingleTerrarium(context)

                    if (isNewRegistration) {
                        welcomeEmailAddress = userEmail
                        welcomeViaGoogle = viaGoogle
                        WelcomeEmailService.showWelcomeNotification(context, userEmail, name, viaGoogle)
                        if (googleIdToken != null && WelcomeEmailService.isConfigured) {
                            welcomeEmailStatus = "📨 Enviando correo de bienvenida a $userEmail…"
                            coroutineScope.launch {
                                welcomeEmailStatus = when (WelcomeEmailService.sendWelcomeEmail(googleIdToken)) {
                                    WelcomeEmailService.EmailResult.SENT -> "✅ Te enviamos un correo de bienvenida a $userEmail"
                                    WelcomeEmailService.EmailResult.ALREADY_SENT -> "✅ El correo de bienvenida ya se había enviado a $userEmail"
                                    WelcomeEmailService.EmailResult.NOT_CONFIGURED -> null
                                    WelcomeEmailService.EmailResult.FAILED -> "⚠️ No se pudo enviar el correo de bienvenida. Revisa tu conexión."
                                }
                            }
                        } else {
                            welcomeEmailStatus = null
                        }
                    }
                    currentDestination = TempoRaptorDestinations.HOME
                    rootScreen = RootAppScreen.MAIN
                }
            )
        }

        RootAppScreen.MAIN -> {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TurtleHeadIcon(size = 24.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Hola, $loggedInUser",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { currentDestination = TempoRaptorDestinations.PROFILE }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = "Mi Perfil"
                                )
                            }

                            IconButton(
                                onClick = logout
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "Cerrar Sesión"
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                },
                bottomBar = {
                    NavigationBar {
                        TempoRaptorDestinations.entries.forEach { destination ->
                            NavigationBarItem(
                                selected = currentDestination == destination,
                                onClick = { currentDestination = destination },
                                icon = {
                                    if (destination == TempoRaptorDestinations.HOME) {
                                        TurtleHeadIcon(size = 22.dp)
                                    } else {
                                        destination.icon?.let { iconVector ->
                                            Icon(
                                                imageVector = iconVector,
                                                contentDescription = destination.label
                                            )
                                        }
                                    }
                                },
                                label = { Text(destination.label) }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding)) {
                    when (currentDestination) {
                        TempoRaptorDestinations.HOME -> {
                            HomeScreen(
                                terrarium = myTerrarium,
                                onSaveTerrarium = { saveTerrarium(it) },
                                onDeleteTerrarium = { saveTerrarium(null) },
                                onOpenSpeciesGuide = { currentDestination = TempoRaptorDestinations.SPECIES },
                                onToggleHeatLamp = { active ->
                                    myTerrarium?.let { current ->
                                        val updated = current.copy(heatLampActive = active)
                                        saveTerrarium(updated)
                                        syncActuator(updated, if (active) "Calefacción activada" else "Calefacción apagada")
                                    }
                                },
                                onToggleMisting = { active ->
                                    myTerrarium?.let { current ->
                                        val updated = current.copy(mistingActive = active)
                                        saveTerrarium(updated)
                                        syncActuator(updated, if (active) "Nebulizador activado" else "Nebulizador detenido")
                                    }
                                },
                                onToggleSoilIrrigation = { active ->
                                    myTerrarium?.let { current ->
                                        val updated = current.copy(soilIrrigationActive = active)
                                        saveTerrarium(updated)
                                        syncActuator(updated, if (active) "Servo / Riego activado" else "Servo / Riego cerrado")
                                    }
                                },
                                liveEspReading = liveEspReading,
                                linkStatus = linkStatus,
                                espIp = espIp,
                                onUpdateEspConfig = { newIp ->
                                    espIp = newIp.trim()
                                    AppPreferencesManager.setEspIp(context, espIp)
                                }
                            )
                        }

                        TempoRaptorDestinations.SPECIES -> {
                            SpeciesGuideScreen(
                                speciesList = ReptileCatalog.speciesCatalog,
                                onApplySpeciesToTerrarium = { species ->
                                    val current = myTerrarium
                                    val updated = if (current != null) {
                                        current.copy(
                                            species = "${species.commonName} (${species.scientificName})",
                                            minTemp = species.recommendedTempMin,
                                            maxTemp = species.recommendedTempMax,
                                            minAirHumidity = species.recommendedAirHumMin,
                                            maxAirHumidity = species.recommendedAirHumMax,
                                            minSoilHumidity = species.recommendedSoilHumMin,
                                            maxSoilHumidity = species.recommendedSoilHumMax
                                        )
                                    } else {
                                        Terrarium(
                                            id = UUID.randomUUID().toString(),
                                            name = "Terrario Principal",
                                            reptileName = species.commonName,
                                            species = "${species.commonName} (${species.scientificName})",
                                            currentTemp = liveEspReading?.temperatura ?: species.recommendedTempMin,
                                            minTemp = species.recommendedTempMin,
                                            maxTemp = species.recommendedTempMax,
                                            currentAirHumidity = liveEspReading?.humedadAire ?: species.recommendedAirHumMin,
                                            minAirHumidity = species.recommendedAirHumMin,
                                            maxAirHumidity = species.recommendedAirHumMax,
                                            currentSoilHumidity = liveEspReading?.humedadTierra ?: species.recommendedSoilHumMin,
                                            minSoilHumidity = species.recommendedSoilHumMin,
                                            maxSoilHumidity = species.recommendedSoilHumMax,
                                            heatLampActive = false,
                                            mistingActive = false,
                                            soilIrrigationActive = false,
                                            uvLightActive = false
                                        )
                                    }
                                    saveTerrarium(updated)
                                    Toast.makeText(
                                        context,
                                        "Parámetros de ${species.commonName} aplicados a tu terrario",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    currentDestination = TempoRaptorDestinations.HOME
                                }
                            )
                        }

                        TempoRaptorDestinations.AUTOMATION -> {
                            val current = myTerrarium
                            if (current != null) {
                                AutomationScreen(
                                    terrarium = current,
                                    onSaveThresholds = { minTemp, maxTemp, minAir, maxAir, minSoil, maxSoil ->
                                        val updated = current.copy(
                                            minTemp = minTemp,
                                            maxTemp = maxTemp,
                                            minAirHumidity = minAir,
                                            maxAirHumidity = maxAir,
                                            minSoilHumidity = minSoil,
                                            maxSoilHumidity = maxSoil
                                        )
                                        saveTerrarium(updated)
                                        sendOrQueue(
                                            "umbrales",
                                            Esp8266SensorClient.thresholdsPayload(updated),
                                            "Rangos guardados y enviados a la placa (orden firmada)"
                                        )
                                    }
                                )
                            } else {
                                EmptyTerrariumSectionCard(onAddReptile = { currentDestination = TempoRaptorDestinations.HOME })
                            }
                        }

                        TempoRaptorDestinations.ANALYTICS -> {
                            val current = myTerrarium
                            if (current != null) {
                                AnalyticsScreen(
                                    selectedTerrarium = current,
                                    historyData = liveHistory.ifEmpty {
                                        listOf(
                                            EnvironmentalHistoryPoint(
                                                timeLabel = "Actual",
                                                temp = liveEspReading?.temperatura ?: current.currentTemp,
                                                airHumidity = liveEspReading?.humedadAire ?: current.currentAirHumidity,
                                                soilHumidity = liveEspReading?.humedadTierra ?: current.currentSoilHumidity
                                            )
                                        )
                                    },
                                    recentAlerts = liveAlerts
                                )
                            } else {
                                EmptyTerrariumSectionCard(onAddReptile = { currentDestination = TempoRaptorDestinations.HOME })
                            }
                        }

                        TempoRaptorDestinations.PROFILE -> {
                            ProfileScreen(
                                userName = loggedInUser,
                                isDarkTheme = isDarkTheme,
                                onToggleDarkTheme = onToggleDarkTheme,
                                onUpdateUserName = { newName ->
                                    loggedInUser = newName
                                    AppPreferencesManager.updateLoggedUserName(context, newName)
                                },
                                onViewOnboarding = {
                                    rootScreen = RootAppScreen.ONBOARDING
                                },
                                onLogout = logout
                            )
                        }
                    }

                    welcomeEmailAddress?.let { recipientEmail ->
                        WelcomeEmailDialog(
                            userName = loggedInUser,
                            userEmail = recipientEmail,
                            viaGoogle = welcomeViaGoogle,
                            emailStatus = welcomeEmailStatus,
                            onOpenEmailClient = {
                                WelcomeEmailService.openInEmailClient(context, recipientEmail, loggedInUser, welcomeViaGoogle)
                            },
                            onDismiss = {
                                welcomeEmailAddress = null
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeEmailDialog(
    userName: String,
    userEmail: String,
    viaGoogle: Boolean,
    emailStatus: String?,
    onOpenEmailClient: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.MarkEmailRead,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp)
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "🐢 ¡Bienvenido a TempoRaptor!",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Cuenta: $userEmail",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    emailStatus?.let { status ->
                        Text(
                            text = status,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    }
                    Text(
                        text = "¡Hola, $userName! Nos alegra darte la bienvenida a TempoRaptor" +
                                (if (viaGoogle) ", tu cuenta de Google ya quedó vinculada. " else ", tu cuenta ya fue creada. ") +
                                "Desde aquí podrás registrar a tu reptil con sus rangos ideales, seguir en tiempo real " +
                                "la temperatura y la humedad de su terrario, y recibir una alerta en el buzzer cuando algo " +
                                "se salga de rango. ¡Gracias por cuidar a tu mascota con nosotros! 🦎",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Comenzar en mi Terrario", color = Color.White)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onOpenEmailClient) {
                Text("Abrir en Correo", fontSize = 12.sp)
            }
        }
    )
}

@Composable
private fun EmptyTerrariumSectionCard(onAddReptile: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TurtleHeadIcon(size = 52.dp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Primero configura tu Terrario",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Agrega tu animal en la pestaña Terrario (o elige uno en Especies) para ajustar sus rangos y ver su historial en tiempo real.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onAddReptile) {
                    Text("Ir a Configurar mi Terrario")
                }
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun MainAppPreview() {
    TemporaptorTheme {
        MainAppController()
    }
}
