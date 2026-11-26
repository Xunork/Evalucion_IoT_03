package com.example.temporaptor.data

import android.content.Context
import android.util.Base64
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.temporaptor.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import org.json.JSONObject
import java.security.SecureRandom

object GoogleAuthManager {
    data class GoogleAccount(
        val email: String,
        val displayName: String,
        val googleUserId: String,
        val idToken: String
    )

    sealed class Result {
        data class Success(val account: GoogleAccount) : Result()
        data object Cancelled : Result()
        data object NotConfigured : Result()
        data object NoAccounts : Result()
        data class Error(val message: String) : Result()
    }

    val isConfigured: Boolean
        get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    suspend fun signIn(activityContext: Context): Result {
        val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
        if (clientId.isBlank()) return Result.NotConfigured

        val nonce = generateNonce()
        val option = GetSignInWithGoogleOption.Builder(clientId)
            .setNonce(nonce)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        return try {
            val response = CredentialManager.create(activityContext).getCredential(activityContext, request)
            val credential = response.credential
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                return Result.Error("Tipo de credencial no reconocido")
            }

            val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val claims = decodeTokenClaims(googleCredential.idToken)
                ?: return Result.Error("Token de Google inválido")

            val problem = validateClaims(claims, clientId, nonce)
            if (problem != null) return Result.Error(problem)

            val email = claims.optString("email", googleCredential.id).trim().lowercase()
            val name = googleCredential.displayName?.takeIf { it.isNotBlank() }
                ?: claims.optString("name", "").ifBlank { email.substringBefore("@") }

            Result.Success(
                GoogleAccount(
                    email = email,
                    displayName = name,
                    googleUserId = claims.optString("sub", ""),
                    idToken = googleCredential.idToken
                )
            )
        } catch (_: GetCredentialCancellationException) {
            Result.Cancelled
        } catch (_: NoCredentialException) {
            Result.NoAccounts
        } catch (e: GetCredentialException) {
            Result.Error(e.message ?: "No se pudo iniciar sesión con Google")
        } catch (_: GoogleIdTokenParsingException) {
            Result.Error("Respuesta de Google inválida")
        }
    }

    private fun validateClaims(claims: JSONObject, clientId: String, nonce: String): String? {
        val iss = claims.optString("iss")
        if (iss != "https://accounts.google.com" && iss != "accounts.google.com") {
            return "Emisor del token no válido"
        }
        if (claims.optString("aud") != clientId) return "El token no corresponde a esta app"
        val expSeconds = claims.optLong("exp", 0L)
        if (expSeconds * 1000 < System.currentTimeMillis()) return "El token de Google expiró"
        if (claims.optString("nonce") != nonce) return "Nonce del token no coincide"
        if (!claims.optBoolean("email_verified", false)) return "El correo de Google no está verificado"
        if (claims.optString("email").isBlank()) return "La cuenta de Google no tiene correo"
        return null
    }

    private fun decodeTokenClaims(idToken: String): JSONObject? {
        return try {
            val parts = idToken.split(".")
            if (parts.size != 3) return null
            val payload = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            JSONObject(String(payload, Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    private fun generateNonce(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    suspend fun signOut(context: Context) {
        try {
            CredentialManager.create(context).clearCredentialState(androidx.credentials.ClearCredentialStateRequest())
        } catch (_: Exception) {
        }
    }
}
