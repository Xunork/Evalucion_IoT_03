package com.example.temporaptor.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class IotDiagnostics(
    val transport: String = "—",
    val lastContactAt: Long = 0L,
    val disconnectedSince: Long = 0L,
    val verifiedMessages: Long = 0L,
    val rejectedMessages: Long = 0L,
    val keyConfigured: Boolean = false,
    val boardWifi: String = "—",
    val boardRssi: Int = 0,
    val boardEnergy: String = "—",
    val boardSampleMs: Long = 0L,
    val boardTxDbm: Float = 0f,
    val boardBufferCount: Int = 0,
    val boardSensorOk: Boolean = true,
    val boardReason: String = "",
    val localTotal: Int = 0,
    val localUnsynced: Int = 0,
    val pendingCommands: Int = 0,
    val cloudConfigured: Boolean = false,
    val lastCloudSyncAt: Long = 0L,
    val lastCloudResult: String = "Aún no se sincroniza",
    val phoneEnergy: EnergyPolicy.Mode = EnergyPolicy.Mode.NORMAL,
    val phoneBattery: Int = -1,
    val pollIntervalMs: Long = 2000L,
    val usbState: String = UsbSerialLink.State.NO_DEVICE.label
)

object IotStatus {
    private val _state = MutableStateFlow(IotDiagnostics())
    val state: StateFlow<IotDiagnostics> = _state.asStateFlow()

    fun update(block: (IotDiagnostics) -> IotDiagnostics) = _state.update(block)

    fun onVerified() = _state.update { it.copy(verifiedMessages = it.verifiedMessages + 1) }

    fun onRejected() = _state.update { it.copy(rejectedMessages = it.rejectedMessages + 1) }

    fun onContact(reading: Esp8266Reading) = _state.update {
        it.copy(
            transport = reading.transportLabel,
            lastContactAt = System.currentTimeMillis(),
            disconnectedSince = 0L,
            boardWifi = reading.wifiMode,
            boardRssi = reading.rssi,
            boardEnergy = reading.energyMode,
            boardSampleMs = reading.sampleMs,
            boardTxDbm = reading.txDbm,
            boardBufferCount = reading.historyCount,
            boardSensorOk = reading.sensorOk,
            boardReason = reading.reason
        )
    }

    fun onNoContact() = _state.update {
        if (it.disconnectedSince != 0L) it
        else it.copy(transport = "—", disconnectedSince = System.currentTimeMillis())
    }
}
