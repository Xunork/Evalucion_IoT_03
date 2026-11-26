package com.example.temporaptor.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.temporaptor.BuildConfig
import com.example.temporaptor.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object WelcomeEmailService {
    private const val CHANNEL_ID = "temporaptor_welcome_email_channel"
    private const val NOTIFICATION_ID = 1001

    enum class EmailResult { SENT, ALREADY_SENT, NOT_CONFIGURED, FAILED }

    val isConfigured: Boolean
        get() = BuildConfig.WELCOME_EMAIL_SCRIPT_URL.isNotBlank()

    suspend fun sendWelcomeEmail(idToken: String): EmailResult = withContext(Dispatchers.IO) {
        val scriptUrl = BuildConfig.WELCOME_EMAIL_SCRIPT_URL
        if (scriptUrl.isBlank()) return@withContext EmailResult.NOT_CONFIGURED
        if (!scriptUrl.startsWith("https://")) return@withContext EmailResult.FAILED
        try {
            val conn = (URL(scriptUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            conn.outputStream.use {
                it.write(JSONObject().put("idToken", idToken).toString().toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val body = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else ""
            conn.disconnect()
            val json = try { JSONObject(body) } catch (_: Exception) { null }
            when {
                json?.optBoolean("ok") != true -> EmailResult.FAILED
                json.optBoolean("alreadySent") -> EmailResult.ALREADY_SENT
                else -> EmailResult.SENT
            }
        } catch (_: Exception) {
            EmailResult.FAILED
        }
    }

    fun buildWelcomeSubject(userName: String): String {
        return "🐢 ¡Bienvenido a TempoRaptor, $userName! Tu terrario inteligente está listo"
    }

    fun buildWelcomeBodyPlain(userName: String, email: String, viaGoogle: Boolean): String {
        val accountLine = if (viaGoogle) {
            "Tu cuenta de Google ($email) ha sido vinculada exitosamente."
        } else {
            "Tu cuenta ($email) fue creada exitosamente."
        }
        return """
            ¡Hola, $userName! 👋

            Te damos la más cordial bienvenida a TempoRaptor, tu plataforma de monitoreo y cuidado inteligente para terrarios y reptiles.

            $accountLine

            ¿Qué puedes hacer ahora en TempoRaptor?
            • 🌡️ Monitorear en tiempo real la Temperatura del Aire, Humedad Ambiental y Humedad de Tierra (Sustrato).
            • 🦎 Configurar a tu reptil desde cero eligiendo sus límites mínimos y máximos ideales.
            • 📖 Consultar la Guía de Especies con parámetros recomendados para reptiles comunes.
            • 🔔 Recibir alertas sonoras en el Buzzer de tu placa WeMos D1 y notificaciones en el móvil si algún parámetro sale de rango.

            ¡Gracias por confiar en TempoRaptor para el bienestar de tu mascota!

            Atentamente,
            El Equipo de TempoRaptor IoT 🌿🐢
        """.trimIndent()
    }

    fun showWelcomeNotification(context: Context, email: String, userName: String, viaGoogle: Boolean): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        showWelcomeEmailNotification(context, email, userName, viaGoogle)
        return true
    }

    private fun showWelcomeEmailNotification(context: Context, email: String, userName: String, viaGoogle: Boolean) {
        try {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Correos y Bienvenida TempoRaptor",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notificaciones de bienvenida y correos de cuenta"
                }
                notificationManager.createNotificationChannel(channel)
            }

            val subject = buildWelcomeSubject(userName)
            val body = buildWelcomeBodyPlain(userName, email, viaGoogle)

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(subject)
                .setContentText("$email — ¡Bienvenido a la comunidad de TempoRaptor!")
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()

            notificationManager.notify(NOTIFICATION_ID, notification)
        } catch (_: Exception) {
        }
    }

    fun openInEmailClient(context: Context, email: String, userName: String, viaGoogle: Boolean) {
        try {
            val subject = buildWelcomeSubject(userName)
            val body = buildWelcomeBodyPlain(userName, email, viaGoogle)
            val uri = (
                "mailto:${Uri.encode(email)}" +
                        "?subject=${Uri.encode(subject)}" +
                        "&body=${Uri.encode(body)}"
            ).toUri()
            val intent = Intent(Intent.ACTION_SENDTO, uri)
            context.startActivity(Intent.createChooser(intent, "Ver correo de bienvenida en..."))
        } catch (_: Exception) {
        }
    }
}
