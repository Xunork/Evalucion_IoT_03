package com.example.temporaptor.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.temporaptor.data.AppPreferencesManager
import com.example.temporaptor.data.GoogleAuthManager
import com.example.temporaptor.ui.components.TurtleHeadIcon
import com.example.temporaptor.ui.theme.EmeraldAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AuthScreen(
    onLoginSuccess: (userName: String, isNewRegistration: Boolean, userEmail: String, googleIdToken: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var isConfirmPasswordVisible by remember { mutableStateOf(false) }
    var agreeToTerms by remember { mutableStateOf(false) }

    val isEmailFormatValid = email.isNotBlank() && email.contains("@") && email.substringAfter("@").contains(".")
    val emailHasAtSymbol = email.contains("@")

    val startGoogleSignIn: () -> Unit = {
        isBusy = true
        coroutineScope.launch {
            when (val result = GoogleAuthManager.signIn(context)) {
                is GoogleAuthManager.Result.Success -> {
                    val account = result.account
                    val isNew = AppPreferencesManager.registerOrLinkGoogleUser(context, account)
                    val finalName = AppPreferencesManager.getUserName(context, account.email) ?: account.displayName
                    Toast.makeText(context, "Sesión iniciada con Google (${account.email})", Toast.LENGTH_SHORT).show()
                    onLoginSuccess(finalName, isNew, account.email, account.idToken)
                }
                GoogleAuthManager.Result.Cancelled -> Unit
                GoogleAuthManager.Result.NoAccounts -> Toast.makeText(
                    context,
                    "No hay cuentas de Google en este dispositivo. Agrega una en Ajustes > Cuentas.",
                    Toast.LENGTH_LONG
                ).show()
                GoogleAuthManager.Result.NotConfigured -> Toast.makeText(
                    context,
                    "Falta configurar google.webClientId en local.properties",
                    Toast.LENGTH_LONG
                ).show()
                is GoogleAuthManager.Result.Error -> Toast.makeText(
                    context,
                    "Google: ${result.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
            isBusy = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .size(76.dp)
                    .border(2.dp, EmeraldAccent, CircleShape)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    TurtleHeadIcon(size = 46.dp)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "TempoRaptor",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = "Gestión inteligente de terrarios & reptiles en tiempo real",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(22.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    PrimaryTabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Iniciar Sesión", fontWeight = FontWeight.Bold) }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Registrarse", fontWeight = FontWeight.Bold) }
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    if (selectedTab == 0) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Correo Electrónico") },
                                placeholder = { Text("ejemplo@dominio.com") },
                                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                isError = email.isNotBlank() && !emailHasAtSymbol,
                                supportingText = {
                                    if (email.isNotBlank() && !emailHasAtSymbol) {
                                        Text(
                                            text = "⚠️ El correo debe contener el símbolo '@'",
                                            color = MaterialTheme.colorScheme.error,
                                            fontSize = 11.sp
                                        )
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Contraseña") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                        Icon(
                                            imageVector = if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = null
                                        )
                                    }
                                },
                                singleLine = true,
                                visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { showForgotPasswordDialog = true }) {
                                    Text(
                                        text = "¿Olvidaste tu contraseña?",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Button(
                                onClick = {
                                    when {
                                        email.isBlank() || password.isBlank() -> {
                                            Toast.makeText(context, "Por favor completa todos los campos", Toast.LENGTH_SHORT).show()
                                        }
                                        !emailHasAtSymbol || !isEmailFormatValid -> {
                                            Toast.makeText(
                                                context,
                                                "⚠️ Ingresa un correo válido con '@' y dominio",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                        password.length < 6 -> {
                                            Toast.makeText(context, "La contraseña debe tener al menos 6 caracteres", Toast.LENGTH_SHORT).show()
                                        }
                                        else -> {
                                            val loginEmail = email.trim().lowercase()
                                            val loginPassword = password
                                            isBusy = true
                                            coroutineScope.launch {
                                                val result = withContext(Dispatchers.Default) {
                                                    AppPreferencesManager.verifyUserCredentials(context, loginEmail, loginPassword)
                                                }
                                                isBusy = false
                                                when (result) {
                                                    is AppPreferencesManager.LoginResult.Success -> {
                                                        Toast.makeText(context, "¡Autenticación verificada en TempoRaptor!", Toast.LENGTH_SHORT).show()
                                                        onLoginSuccess(result.name, false, loginEmail, null)
                                                    }
                                                    is AppPreferencesManager.LoginResult.WrongPassword -> Toast.makeText(
                                                        context,
                                                        "⚠️ Correo o contraseña incorrectos (${result.attemptsLeft} intentos restantes)",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                    is AppPreferencesManager.LoginResult.Locked -> Toast.makeText(
                                                        context,
                                                        "Demasiados intentos. Espera ${result.secondsLeft} s e inténtalo de nuevo.",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                    AppPreferencesManager.LoginResult.NoAccount -> Toast.makeText(
                                                        context,
                                                        "No existe una cuenta con ese correo. Regístrate primero.",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                    AppPreferencesManager.LoginResult.GoogleOnly -> Toast.makeText(
                                                        context,
                                                        "Esta cuenta usa Google. Pulsa \"Continuar con Google\".",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            }
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Text(
                                    text = "Iniciar Sesión en Terrario",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text("Nombre Completo") },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Correo Electrónico") },
                                placeholder = { Text("usuario@dominio.com") },
                                leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                isError = email.isNotBlank() && !emailHasAtSymbol,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Contraseña (mínimo 6 caracteres)") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                        Icon(
                                            imageVector = if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = null
                                        )
                                    }
                                },
                                singleLine = true,
                                visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                label = { Text("Confirmar Contraseña") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { isConfirmPasswordVisible = !isConfirmPasswordVisible }) {
                                        Icon(
                                            imageVector = if (isConfirmPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = null
                                        )
                                    }
                                },
                                singleLine = true,
                                visualTransformation = if (isConfirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = agreeToTerms,
                                    onCheckedChange = { agreeToTerms = it }
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Acepto los Términos y Cuidado de Reptiles",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Button(
                                onClick = {
                                    when {
                                        email.isBlank() || password.isBlank() || name.isBlank() -> {
                                            Toast.makeText(context, "Completa todos los campos obligatorios", Toast.LENGTH_SHORT).show()
                                        }
                                        !emailHasAtSymbol || !isEmailFormatValid -> {
                                            Toast.makeText(context, "Ingresa un correo válido con '@' y dominio", Toast.LENGTH_SHORT).show()
                                        }
                                        password.length < 6 -> {
                                            Toast.makeText(context, "La contraseña debe tener al menos 6 caracteres", Toast.LENGTH_SHORT).show()
                                        }
                                        password != confirmPassword -> {
                                            Toast.makeText(context, "Las contraseñas no coinciden", Toast.LENGTH_SHORT).show()
                                        }
                                        !agreeToTerms -> {
                                            Toast.makeText(context, "Debes aceptar los términos de servicio", Toast.LENGTH_SHORT).show()
                                        }
                                        AppPreferencesManager.isEmailRegistered(context, email) -> {
                                            Toast.makeText(context, "Este correo ya está registrado. Inicia sesión.", Toast.LENGTH_LONG).show()
                                            selectedTab = 0
                                        }
                                        else -> {
                                            val newEmail = email.trim().lowercase()
                                            val newName = name.trim()
                                            val newPassword = password
                                            isBusy = true
                                            coroutineScope.launch {
                                                val created = withContext(Dispatchers.Default) {
                                                    AppPreferencesManager.registerUser(context, newEmail, newName, newPassword)
                                                }
                                                isBusy = false
                                                if (created) {
                                                    Toast.makeText(context, "¡Cuenta creada!", Toast.LENGTH_SHORT).show()
                                                    onLoginSuccess(newName, true, newEmail, null)
                                                } else {
                                                    Toast.makeText(context, "Este correo ya está registrado. Inicia sesión.", Toast.LENGTH_LONG).show()
                                                    selectedTab = 0
                                                }
                                            }
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Text(
                                    text = "Crear Cuenta desde Cero",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "  o continúa con  ",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedButton(
                        onClick = startGoogleSignIn,
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        GoogleLogoIcon(modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Continuar con Google",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }

        if (showForgotPasswordDialog) {
            ForgotPasswordDialog(
                onDismiss = { showForgotPasswordDialog = false }
            )
        }
    }
}

@Composable
private fun GoogleLogoIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.22f
        val diameter = size.minDimension - strokeWidth
        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
        val arcSize = Size(diameter, diameter)
        val style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)

        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 215f,
            sweepAngle = 95f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = style
        )
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 140f,
            sweepAngle = 75f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = style
        )
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 45f,
            sweepAngle = 95f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = style
        )
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -10f,
            sweepAngle = 55f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = style
        )
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.5f, size.height * 0.5f),
            end = Offset(size.width * 0.92f, size.height * 0.5f),
            strokeWidth = strokeWidth
        )
    }
}

@Composable
private fun ForgotPasswordDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var recoveryEmail by remember { mutableStateOf("") }
    var verifiedEmail by remember { mutableStateOf<String?>(null) }
    var newPassword by remember { mutableStateOf("") }
    var confirmNewPassword by remember { mutableStateOf("") }
    var isUpdated by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            when {
                isUpdated -> Button(onClick = onDismiss) { Text("Cerrar") }
                verifiedEmail == null -> Button(
                    enabled = !isBusy,
                    onClick = {
                        val target = recoveryEmail.trim().lowercase()
                        if (target.isBlank() || !target.contains("@")) {
                            Toast.makeText(context, "Ingresa un correo válido con '@'", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        if (!AppPreferencesManager.isEmailRegistered(context, target)) {
                            Toast.makeText(context, "No se encontró una cuenta registrada con ese correo", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        isBusy = true
                        coroutineScope.launch {
                            when (val result = GoogleAuthManager.signIn(context)) {
                                is GoogleAuthManager.Result.Success -> {
                                    if (result.account.email == target) {
                                        verifiedEmail = target
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "La cuenta de Google elegida (${result.account.email}) no coincide con $target",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                                GoogleAuthManager.Result.Cancelled -> Unit
                                GoogleAuthManager.Result.NotConfigured -> Toast.makeText(
                                    context, "Falta configurar google.webClientId en local.properties", Toast.LENGTH_LONG
                                ).show()
                                GoogleAuthManager.Result.NoAccounts -> Toast.makeText(
                                    context, "No hay cuentas de Google en este dispositivo", Toast.LENGTH_LONG
                                ).show()
                                is GoogleAuthManager.Result.Error -> Toast.makeText(
                                    context, "Google: ${result.message}", Toast.LENGTH_LONG
                                ).show()
                            }
                            isBusy = false
                        }
                    }
                ) {
                    Text("Verificar con Google")
                }
                else -> Button(
                    enabled = !isBusy,
                    onClick = {
                        val email = verifiedEmail ?: return@Button
                        if (newPassword.length < 6) {
                            Toast.makeText(context, "La nueva contraseña debe tener al menos 6 caracteres", Toast.LENGTH_SHORT).show()
                        } else if (newPassword != confirmNewPassword) {
                            Toast.makeText(context, "Las contraseñas no coinciden", Toast.LENGTH_SHORT).show()
                        } else {
                            val pwd = newPassword
                            isBusy = true
                            coroutineScope.launch {
                                val ok = withContext(Dispatchers.Default) {
                                    AppPreferencesManager.resetUserPassword(context, email, pwd)
                                }
                                isBusy = false
                                if (ok) isUpdated = true
                            }
                        }
                    }
                ) {
                    Text("Actualizar Contraseña")
                }
            }
        },
        dismissButton = {
            if (!isUpdated) {
                TextButton(onClick = onDismiss) {
                    Text("Cancelar")
                }
            }
        },
        icon = {
            Icon(
                imageVector = if (isUpdated) Icons.Default.CheckCircle else Icons.Default.Email,
                contentDescription = null,
                tint = if (isUpdated) EmeraldAccent else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = if (isUpdated) "¡Contraseña Actualizada!" else "Restablecer Contraseña",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            when {
                isUpdated -> Text("La contraseña de $verifiedEmail fue actualizada. Ya puedes iniciar sesión.")
                verifiedEmail == null -> Column {
                    Text(
                        "Ingresa tu correo registrado. Para confirmar que es tuyo, inicia sesión con la cuenta " +
                                "de Google de ese mismo correo. Si tu correo no es de Google, no se puede recuperar " +
                                "desde la app."
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = recoveryEmail,
                        onValueChange = { recoveryEmail = it },
                        label = { Text("Correo Electrónico") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                else -> Column {
                    Text("Correo verificado: $verifiedEmail\nElige tu nueva contraseña:")
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text("Nueva Contraseña (mín. 6 caracteres)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirmNewPassword,
                        onValueChange = { confirmNewPassword = it },
                        label = { Text("Confirmar Nueva Contraseña") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    )
}
