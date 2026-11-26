package com.example.temporaptor.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object AppPreferencesManager {
    private const val PREFS_NAME = "temporaptor_app_prefs"
    private const val KEY_ONBOARDING_DONE = "onboarding_done"
    private const val KEY_IS_LOGGED_IN = "is_logged_in"
    private const val KEY_LOGGED_USER = "logged_user"
    private const val KEY_LOGGED_EMAIL = "logged_email"
    private const val KEY_NOTIF_ACCEPTED = "notif_accepted"
    private const val KEY_LEGACY_TERRARIUM_JSON = "single_terrarium_json"
    private const val KEY_TERRARIUM_PREFIX = "terrarium_json::"
    private const val KEY_ESP_IP = "esp8266_ip"
    private const val KEY_USERS_JSON = "registered_users_json"
    private const val KEY_FAILED_PREFIX = "login_failed::"
    private const val KEY_LOCKED_PREFIX = "login_locked_until::"

    private const val PROVIDER_PASSWORD = "password"
    private const val PROVIDER_GOOGLE = "google"
    private const val ALGO_PBKDF2 = "pbkdf2_sha256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val MAX_FAILED_ATTEMPTS = 5
    private const val LOCK_MILLIS = 60_000L

    private const val LEGACY_GOOGLE_PLACEHOLDER = "GOOGLE_OAUTH_TOKEN"

    sealed class LoginResult {
        data class Success(val name: String) : LoginResult()
        data class WrongPassword(val attemptsLeft: Int) : LoginResult()
        data class Locked(val secondsLeft: Long) : LoginResult()
        data object NoAccount : LoginResult()
        data object GoogleOnly : LoginResult()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun normalize(email: String) = email.trim().lowercase()

    private fun pbkdf2(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun legacySha256(password: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest("$salt:$password".toByteArray(Charsets.UTF_8)).toHex()
    }

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray =
        ByteArray(length / 2) { i -> substring(i * 2, i * 2 + 2).toInt(16).toByte() }

    private fun randomBytes(size: Int) = ByteArray(size).also { SecureRandom().nextBytes(it) }

    private fun constantTimeEquals(a: String, b: String) =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    private fun setPassword(entry: JSONObject, password: String) {
        val salt = randomBytes(16)
        entry.put("provider", entry.optString("provider", PROVIDER_PASSWORD).ifBlank { PROVIDER_PASSWORD })
        entry.put("algo", ALGO_PBKDF2)
        entry.put("iterations", PBKDF2_ITERATIONS)
        entry.put("salt", salt.toHex())
        entry.put("passwordHash", pbkdf2(password, salt, PBKDF2_ITERATIONS).toHex())
    }

    private fun clearPassword(entry: JSONObject) {
        entry.remove("algo")
        entry.remove("iterations")
        entry.remove("salt")
        entry.remove("passwordHash")
    }

    private fun hasPassword(entry: JSONObject) = entry.optString("passwordHash").isNotBlank()

    private fun checkPassword(entry: JSONObject, password: String): Boolean {
        val storedHash = entry.optString("passwordHash")
        val salt = entry.optString("salt")
        if (storedHash.isBlank()) return false
        return if (entry.optString("algo") == ALGO_PBKDF2) {
            val iterations = entry.optInt("iterations", PBKDF2_ITERATIONS)
            constantTimeEquals(pbkdf2(password, salt.hexToBytes(), iterations).toHex(), storedHash)
        } else {
            constantTimeEquals(legacySha256(password, salt), storedHash)
        }
    }

    private fun loadUsers(context: Context): JSONObject {
        val p = prefs(context)
        val users = try {
            JSONObject(p.getString(KEY_USERS_JSON, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
        var changed = false
        users.keys().forEach { email ->
            val entry = users.optJSONObject(email) ?: return@forEach
            if (!entry.has("provider")) {
                val salt = entry.optString("salt")
                val isPlaceholder = hasPassword(entry) &&
                        constantTimeEquals(legacySha256(LEGACY_GOOGLE_PLACEHOLDER, salt), entry.optString("passwordHash"))
                if (isPlaceholder) {
                    clearPassword(entry)
                    entry.put("provider", PROVIDER_GOOGLE)
                } else {
                    entry.put("provider", PROVIDER_PASSWORD)
                }
                changed = true
            }
        }
        if (changed) saveUsers(context, users)
        return users
    }

    private fun saveUsers(context: Context, users: JSONObject) {
        prefs(context).edit { putString(KEY_USERS_JSON, users.toString()) }
    }

    fun registerUser(context: Context, email: String, name: String, password: String): Boolean {
        val users = loadUsers(context)
        val key = normalize(email)
        if (users.has(key)) return false
        val entry = JSONObject().apply {
            put("name", name.trim())
            put("provider", PROVIDER_PASSWORD)
        }
        setPassword(entry, password)
        users.put(key, entry)
        saveUsers(context, users)
        return true
    }

    fun registerOrLinkGoogleUser(context: Context, account: GoogleAuthManager.GoogleAccount): Boolean {
        val users = loadUsers(context)
        val key = normalize(account.email)
        val existing = users.optJSONObject(key)
        if (existing == null) {
            users.put(key, JSONObject().apply {
                put("name", account.displayName.trim())
                put("provider", PROVIDER_GOOGLE)
                put("googleSub", account.googleUserId)
            })
        } else {
            existing.put("googleSub", account.googleUserId)
            if (existing.optString("name").isBlank()) existing.put("name", account.displayName.trim())
        }
        saveUsers(context, users)
        clearFailedAttempts(context, key)
        return existing == null
    }

    fun getUserName(context: Context, email: String): String? =
        loadUsers(context).optJSONObject(normalize(email))?.optString("name")?.ifBlank { null }

    fun verifyUserCredentials(context: Context, email: String, password: String): LoginResult {
        val key = normalize(email)
        val lockedFor = lockRemainingMillis(context, key)
        if (lockedFor > 0) return LoginResult.Locked((lockedFor + 999) / 1000)

        val users = loadUsers(context)
        val entry = users.optJSONObject(key) ?: return LoginResult.NoAccount
        if (!hasPassword(entry)) return LoginResult.GoogleOnly

        if (checkPassword(entry, password)) {
            clearFailedAttempts(context, key)
            if (entry.optString("algo") != ALGO_PBKDF2) {
                setPassword(entry, password)
                saveUsers(context, users)
            }
            return LoginResult.Success(entry.optString("name").ifBlank { key.substringBefore("@") })
        }

        val failed = registerFailedAttempt(context, key)
        return if (failed >= MAX_FAILED_ATTEMPTS) {
            LoginResult.Locked(LOCK_MILLIS / 1000)
        } else {
            LoginResult.WrongPassword(MAX_FAILED_ATTEMPTS - failed)
        }
    }

    fun isEmailRegistered(context: Context, email: String): Boolean =
        loadUsers(context).has(normalize(email))

    fun resetUserPassword(context: Context, verifiedEmail: String, newPassword: String): Boolean {
        val users = loadUsers(context)
        val key = normalize(verifiedEmail)
        val entry = users.optJSONObject(key) ?: return false
        setPassword(entry, newPassword)
        saveUsers(context, users)
        clearFailedAttempts(context, key)
        return true
    }

    private fun lockRemainingMillis(context: Context, key: String): Long {
        val until = prefs(context).getLong(KEY_LOCKED_PREFIX + key, 0L)
        return (until - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    private fun registerFailedAttempt(context: Context, key: String): Int {
        val p = prefs(context)
        val failed = p.getInt(KEY_FAILED_PREFIX + key, 0) + 1
        p.edit {
            if (failed >= MAX_FAILED_ATTEMPTS) {
                putLong(KEY_LOCKED_PREFIX + key, System.currentTimeMillis() + LOCK_MILLIS)
                putInt(KEY_FAILED_PREFIX + key, 0)
            } else {
                putInt(KEY_FAILED_PREFIX + key, failed)
            }
        }
        return failed
    }

    private fun clearFailedAttempts(context: Context, key: String) {
        prefs(context).edit {
            remove(KEY_FAILED_PREFIX + key)
            remove(KEY_LOCKED_PREFIX + key)
        }
    }

    fun getEspIp(context: Context): String =
        prefs(context).getString(KEY_ESP_IP, "") ?: ""

    fun setEspIp(context: Context, ip: String) {
        prefs(context).edit { putString(KEY_ESP_IP, ip.trim()) }
    }

    fun isOnboardingDone(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ONBOARDING_DONE, false)

    fun setOnboardingDone(context: Context, done: Boolean) {
        prefs(context).edit { putBoolean(KEY_ONBOARDING_DONE, done) }
    }

    fun isLoggedIn(context: Context): Boolean {
        val p = prefs(context)
        return p.getBoolean(KEY_IS_LOGGED_IN, false) && !p.getString(KEY_LOGGED_EMAIL, null).isNullOrBlank()
    }

    fun startSession(context: Context, email: String, userName: String) {
        prefs(context).edit {
            putBoolean(KEY_IS_LOGGED_IN, true)
            putString(KEY_LOGGED_EMAIL, normalize(email))
            putString(KEY_LOGGED_USER, userName)
        }
    }

    fun endSession(context: Context) {
        prefs(context).edit {
            putBoolean(KEY_IS_LOGGED_IN, false)
            remove(KEY_LOGGED_EMAIL)
            remove(KEY_LOGGED_USER)
        }
    }

    fun getLoggedEmail(context: Context): String =
        prefs(context).getString(KEY_LOGGED_EMAIL, "") ?: ""

    fun getLoggedUser(context: Context): String =
        prefs(context).getString(KEY_LOGGED_USER, "Cuidador") ?: "Cuidador"

    fun updateLoggedUserName(context: Context, newName: String) {
        val email = getLoggedEmail(context)
        prefs(context).edit { putString(KEY_LOGGED_USER, newName) }
        if (email.isBlank()) return
        val users = loadUsers(context)
        users.optJSONObject(email)?.let {
            it.put("name", newName.trim())
            saveUsers(context, users)
        }
    }

    fun isNotifAccepted(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NOTIF_ACCEPTED, false)

    fun setNotifAccepted(context: Context, accepted: Boolean) {
        prefs(context).edit { putBoolean(KEY_NOTIF_ACCEPTED, accepted) }
    }

    private fun terrariumKey(context: Context): String? =
        getLoggedEmail(context).takeIf { it.isNotBlank() }?.let { KEY_TERRARIUM_PREFIX + it }

    fun saveSingleTerrarium(context: Context, terrarium: Terrarium?) {
        val key = terrariumKey(context) ?: return
        prefs(context).edit {
            if (terrarium == null) {
                remove(key)
            } else {
                val obj = JSONObject().apply {
                    put("id", terrarium.id)
                    put("name", terrarium.name)
                    put("reptileName", terrarium.reptileName)
                    put("species", terrarium.species)
                    put("currentTemp", terrarium.currentTemp)
                    put("minTemp", terrarium.minTemp)
                    put("maxTemp", terrarium.maxTemp)
                    put("currentAirHumidity", terrarium.currentAirHumidity)
                    put("minAirHumidity", terrarium.minAirHumidity)
                    put("maxAirHumidity", terrarium.maxAirHumidity)
                    put("currentSoilHumidity", terrarium.currentSoilHumidity)
                    put("minSoilHumidity", terrarium.minSoilHumidity)
                    put("maxSoilHumidity", terrarium.maxSoilHumidity)
                    put("heatLampActive", terrarium.heatLampActive)
                    put("mistingActive", terrarium.mistingActive)
                    put("soilIrrigationActive", terrarium.soilIrrigationActive)
                    put("uvLightActive", terrarium.uvLightActive)
                }
                putString(key, obj.toString())
            }
        }
    }

    fun loadSingleTerrarium(context: Context): Terrarium? {
        val key = terrariumKey(context) ?: return null
        val p = prefs(context)
        var jsonString = p.getString(key, null)
        if (jsonString == null) {
            jsonString = p.getString(KEY_LEGACY_TERRARIUM_JSON, null) ?: return null
            p.edit {
                putString(key, jsonString)
                remove(KEY_LEGACY_TERRARIUM_JSON)
            }
        }

        return try {
            val obj = JSONObject(jsonString)
            Terrarium(
                id = obj.optString("id", UUID.randomUUID().toString()),
                name = obj.optString("name", "Terrario Principal"),
                reptileName = obj.optString("reptileName", "Mi Reptil"),
                species = obj.optString("species", "Especie"),
                currentTemp = obj.optDouble("currentTemp", 25.0).toFloat(),
                minTemp = obj.optDouble("minTemp", 22.0).toFloat(),
                maxTemp = obj.optDouble("maxTemp", 28.0).toFloat(),
                currentAirHumidity = obj.optDouble("currentAirHumidity", 60.0).toFloat(),
                minAirHumidity = obj.optDouble("minAirHumidity", 50.0).toFloat(),
                maxAirHumidity = obj.optDouble("maxAirHumidity", 80.0).toFloat(),
                currentSoilHumidity = obj.optDouble("currentSoilHumidity", 60.0).toFloat(),
                minSoilHumidity = obj.optDouble("minSoilHumidity", 40.0).toFloat(),
                maxSoilHumidity = obj.optDouble("maxSoilHumidity", 75.0).toFloat(),
                heatLampActive = obj.optBoolean("heatLampActive", false),
                mistingActive = obj.optBoolean("mistingActive", false),
                soilIrrigationActive = obj.optBoolean("soilIrrigationActive", false),
                uvLightActive = obj.optBoolean("uvLightActive", false)
            )
        } catch (_: Exception) {
            null
        }
    }
}
