package com.example.temporaptor.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.temporaptor.data.ReptileCatalog
import com.example.temporaptor.data.Terrarium
import java.util.UUID

@Composable
fun AddEditTerrariumDialog(
    initialTerrarium: Terrarium? = null,
    liveTemp: Float? = null,
    liveAirHum: Float? = null,
    liveSoilHum: Float? = null,
    onDismiss: () -> Unit,
    onSaveTerrarium: (Terrarium) -> Unit
) {
    val context = LocalContext.current
    val isEditing = initialTerrarium != null

    var reptileName by remember { mutableStateOf(initialTerrarium?.reptileName ?: "") }
    var species by remember { mutableStateOf(initialTerrarium?.species ?: "") }
    var terrariumName by remember { mutableStateOf(initialTerrarium?.name ?: "Terrario Principal") }

    var minTemp by remember { mutableStateOf(initialTerrarium?.minTemp?.toString() ?: "22.0") }
    var maxTemp by remember { mutableStateOf(initialTerrarium?.maxTemp?.toString() ?: "28.0") }

    var minAirHumidity by remember { mutableStateOf(initialTerrarium?.minAirHumidity?.toString() ?: "50.0") }
    var maxAirHumidity by remember { mutableStateOf(initialTerrarium?.maxAirHumidity?.toString() ?: "75.0") }

    var minSoilHumidity by remember { mutableStateOf(initialTerrarium?.minSoilHumidity?.toString() ?: "40.0") }
    var maxSoilHumidity by remember { mutableStateOf(initialTerrarium?.maxSoilHumidity?.toString() ?: "70.0") }

    val scrollState = rememberScrollState()
    val focusManager = LocalFocusManager.current

    val nextField = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) })

    val save: () -> Unit = save@{
        if (reptileName.isBlank() || species.isBlank()) {
            Toast.makeText(context, "Ingresa el nombre de tu reptil y su especie", Toast.LENGTH_SHORT).show()
            return@save
        }

        val parsedMinTemp = minTemp.replace(",", ".").toFloatOrNull() ?: 22.0f
        val parsedMaxTemp = maxTemp.replace(",", ".").toFloatOrNull() ?: 28.0f
        val parsedMinAir = minAirHumidity.replace(",", ".").toFloatOrNull() ?: 50.0f
        val parsedMaxAir = maxAirHumidity.replace(",", ".").toFloatOrNull() ?: 75.0f
        val parsedMinSoil = minSoilHumidity.replace(",", ".").toFloatOrNull() ?: 40.0f
        val parsedMaxSoil = maxSoilHumidity.replace(",", ".").toFloatOrNull() ?: 70.0f

        if (parsedMinTemp >= parsedMaxTemp) {
            Toast.makeText(context, "La temperatura mínima debe ser menor que la máxima", Toast.LENGTH_SHORT).show()
            return@save
        }
        if (parsedMinTemp < -10f || parsedMaxTemp > 60f) {
            Toast.makeText(context, "La temperatura debe estar entre -10 °C y 60 °C", Toast.LENGTH_SHORT).show()
            return@save
        }
        if (parsedMinAir >= parsedMaxAir || parsedMinSoil >= parsedMaxSoil) {
            Toast.makeText(context, "La humedad mínima debe ser menor que la máxima", Toast.LENGTH_SHORT).show()
            return@save
        }
        if (parsedMinAir < 0f || parsedMaxAir > 100f || parsedMinSoil < 0f || parsedMaxSoil > 100f) {
            Toast.makeText(context, "La humedad debe estar entre 0 % y 100 %", Toast.LENGTH_SHORT).show()
            return@save
        }

        val savedTerrarium = Terrarium(
            id = initialTerrarium?.id ?: UUID.randomUUID().toString(),
            name = terrariumName.ifBlank { "Terrario Principal" },
            reptileName = reptileName.trim(),
            species = species.trim(),
            currentTemp = liveTemp ?: initialTerrarium?.currentTemp ?: ((parsedMinTemp + parsedMaxTemp) / 2f),
            minTemp = parsedMinTemp,
            maxTemp = parsedMaxTemp,
            currentAirHumidity = liveAirHum ?: initialTerrarium?.currentAirHumidity ?: ((parsedMinAir + parsedMaxAir) / 2f),
            minAirHumidity = parsedMinAir,
            maxAirHumidity = parsedMaxAir,
            currentSoilHumidity = liveSoilHum ?: initialTerrarium?.currentSoilHumidity ?: ((parsedMinSoil + parsedMaxSoil) / 2f),
            minSoilHumidity = parsedMinSoil,
            maxSoilHumidity = parsedMaxSoil,
            heatLampActive = initialTerrarium?.heatLampActive ?: false,
            mistingActive = initialTerrarium?.mistingActive ?: false,
            soilIrrigationActive = initialTerrarium?.soilIrrigationActive ?: false,
            uvLightActive = initialTerrarium?.uvLightActive ?: false
        )

        onSaveTerrarium(savedTerrarium)
        Toast.makeText(
            context,
            if (isEditing) "Parámetros de $reptileName actualizados" else "¡$reptileName registrado en tu terrario!",
            Toast.LENGTH_SHORT
        ).show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .imePadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    TurtleHeadIcon(size = 26.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isEditing) "Configurar Terrario" else "Agregar Animal desde Cero",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                HorizontalDivider()

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                        Text(
                            text = "1. Datos de tu Reptil",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = reptileName,
                            onValueChange = { reptileName = it },
                            label = { Text("Nombre del Animal") },
                            placeholder = { Text("Ej. Rango, Draco, Coco") },
                            leadingIcon = { Icon(Icons.Default.Pets, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = species,
                            onValueChange = { species = it },
                            label = { Text("Especie") },
                            placeholder = { Text("Escribe la especie o elige una abajo") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "Autocompletar rangos con especie común (opcional):",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(ReptileCatalog.speciesCatalog) { sp ->
                                AssistChip(
                                    onClick = {
                                        species = sp.commonName
                                        minTemp = sp.recommendedTempMin.toString()
                                        maxTemp = sp.recommendedTempMax.toString()
                                        minAirHumidity = sp.recommendedAirHumMin.toInt().toString()
                                        maxAirHumidity = sp.recommendedAirHumMax.toInt().toString()
                                        minSoilHumidity = sp.recommendedSoilHumMin.toInt().toString()
                                        maxSoilHumidity = sp.recommendedSoilHumMax.toInt().toString()
                                    },
                                    label = { Text(sp.commonName, fontSize = 11.sp) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        OutlinedTextField(
                            value = terrariumName,
                            onValueChange = { terrariumName = it },
                            label = { Text("Nombre del Terrario") },
                            placeholder = { Text("Terrario Principal") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = "2. Temperatura Ideal (°C)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = minTemp,
                                onValueChange = { minTemp = it },
                                label = { Text("Mínima (°C)") },
                                leadingIcon = { Icon(Icons.Default.Thermostat, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                keyboardActions = nextField,
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )

                            OutlinedTextField(
                                value = maxTemp,
                                onValueChange = { maxTemp = it },
                                label = { Text("Máxima (°C)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                keyboardActions = nextField,
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "3. Humedad del Aire (%)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = minAirHumidity,
                                onValueChange = { minAirHumidity = it },
                                label = { Text("Mínima (%)") },
                                leadingIcon = { Icon(Icons.Default.WaterDrop, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                                keyboardActions = nextField,
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )

                            OutlinedTextField(
                                value = maxAirHumidity,
                                onValueChange = { maxAirHumidity = it },
                                label = { Text("Máxima (%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                                keyboardActions = nextField,
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "4. Humedad de Tierra / Sustrato (%)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = minSoilHumidity,
                                onValueChange = { minSoilHumidity = it },
                                label = { Text("Mínima (%)") },
                                leadingIcon = { Icon(Icons.Default.Grass, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                                keyboardActions = nextField,
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )

                            OutlinedTextField(
                                value = maxSoilHumidity,
                                onValueChange = { maxSoilHumidity = it },
                                label = { Text("Máxima (%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = save,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text(
                            text = if (isEditing) "Guardar Cambios" else "Crear Terrario",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
