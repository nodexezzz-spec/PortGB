package com.nodex.gameportstudio

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.ProgressBar
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.text.InputType
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPOutputStream
import java.time.Instant
import android.util.Base64

class MainActivity : Activity() {
    private lateinit var result: TextView
    private lateinit var selected: TextView
    private lateinit var tokenInput: EditText
    private lateinit var buildProgress: ProgressBar
    private lateinit var progressLabel: TextView
    private var selectedUri: Uri? = null
    private var selectedName = "game.gb"
    private var selectedPlatform = "GB/GBC"
    private var romBytes: ByteArray? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 8, 18)
        window.navigationBarColor = Color.rgb(10, 8, 18)
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 28, 24, 24); setBackgroundColor(Color.rgb(10, 8, 18)) }
        val scroll = ScrollView(this).apply { addView(page) }
        page.addView(label("GAMEPORT STUDIO", 27f, Color.WHITE, true))
        page.addView(label("Creador de ports nativos • GB / GBC / GBA", 14f, Color.rgb(184, 160, 220), false))
        page.addView(space(18))
        page.addView(label("1. Selecciona una ROM GB, GBC o GBA", 17f, Color.WHITE, true))
        page.addView(Button(this).apply { text = "SELECCIONAR ROM"; setOnClickListener { openRomPicker() } }, matchWrap())
        selected = label("Ningún archivo seleccionado", 14f, Color.LTGRAY, false)
        page.addView(selected)
        page.addView(space(14))
        page.addView(label("2. Token de GitHub", 17f, Color.WHITE, true))
        page.addView(label("Pega el token una sola vez. Se valida y se guarda cifrado en Android para las próximas compilaciones. Permisos: Contents Read/Write, Issues Read/Write y Actions Read.", 13f, Color.LTGRAY, false))
        tokenInput = EditText(this).apply {
            hint = if (loadToken() != null) "Token guardado • déjalo vacío" else "ghp_… / github_pat_…"
            setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        page.addView(tokenInput, matchWrap())
        page.addView(space(12))
        page.addView(Button(this).apply {
            text = "CREAR APK DEL JUEGO"
            setOnClickListener { submitPortBuild() }
        }, matchWrap())
        page.addView(space(12))
        result = label("Selecciona una ROM y envía la solicitud. GitHub compilará un APK nativo específico para ese juego.", 14f, Color.WHITE, false).apply { setPadding(16, 16, 16, 16); setBackgroundColor(Color.rgb(27, 21, 39)) }
        page.addView(result, matchWrap())
        page.addView(space(12))
        progressLabel = label("Compilación: esperando una ROM", 13f, Color.rgb(190, 180, 210), false)
        page.addView(progressLabel, matchWrap())
        buildProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; progress = 0 }
        page.addView(buildProgress, matchWrap())
        page.addView(space(18))
        page.addView(label("Cómo funciona", 17f, Color.WHITE, true))
        page.addView(label("La app detecta GB/GBC/GBA. GitHub Actions genera el port nativo y descarga el APK en el teléfono. En GBA, la ROM se sube temporalmente al repositorio privado y se elimina al terminar. No es un emulador; la compatibilidad depende del juego.", 14f, Color.LTGRAY, false))
        page.addView(space(14))
        page.addView(Button(this).apply {
            text = "VER COMPILACIONES DE PORTGB"
            setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/nodexezzz-spec/PortGB/actions"))) }
        }, matchWrap())
        setContentView(scroll)
        restorePreviousBuild()
    }

    private fun buildPrefs() = getSharedPreferences("build_history", MODE_PRIVATE)
    private fun saveBuildState(platform: String, requestId: String, startedAt: Long, status: String) {
        buildPrefs().edit().putString("platform", platform).putString("request_id", requestId)
            .putLong("started_at", startedAt).putString("status", status).putBoolean("pending", true).apply()
    }
    private fun updateBuildStatus(status: String) { buildPrefs().edit().putString("status", status).apply() }
    private fun finishBuildState(status: String) { buildPrefs().edit().putString("status", status).putBoolean("pending", false).apply() }

    private fun restorePreviousBuild() {
        val prefs = buildPrefs()
        val platform = prefs.getString("platform", null) ?: return
        val requestId = prefs.getString("request_id", null) ?: return
        val startedAt = prefs.getLong("started_at", 0L)
        val status = prefs.getString("status", "Compilación guardada") ?: "Compilación guardada"
        progressLabel.text = "Último port: $platform • $status"
        buildProgress.progress = if (prefs.getBoolean("pending", false)) 5 else if (status.contains("listo", true)) 100 else 0
        result.text = "Estado del último port recuperado. El progreso se consulta de nuevo en GitHub."
        if (!prefs.getBoolean("pending", false)) return
        val token = loadToken()
        if (token.isNullOrBlank()) {
            progressLabel.text = "Último port: $platform • falta el token para actualizar"
            return
        }
        startWorkflowMonitor(platform, token, startedAt)
        if (platform == "GBA") pollGbaBuildResult(requestId, token) else requestId.toIntOrNull()?.let { pollBuildResult(it, token) }
    }

    private fun openRomPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }
        startActivityForResult(intent, REQUEST_ROM)
    }

    @Deprecated("Legacy result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_ROM && resultCode == Activity.RESULT_OK) {
            selectedUri = data?.data
            selectedName = selectedUri?.lastPathSegment?.substringAfterLast('/') ?: "game.gb"
            try {
                romBytes = selectedUri?.let { contentResolver.openInputStream(it)?.use { stream -> stream.readBytes() } }
                val bytes = romBytes ?: error("No se pudo leer el archivo")
                val info = validateRom(bytes)
                selectedPlatform = if (info.startsWith("GBA")) "GBA" else "GB/GBC"
                selected.text = "$selectedName • ${bytes.size} bytes • $info"
                result.text = if (selectedPlatform == "GBA") "ROM GBA detectada. Introduce tu token y pulsa CREAR APK DEL JUEGO." else "ROM GB/GBC válida. Introduce tu token y pulsa CREAR APK DEL JUEGO."
            } catch (e: Exception) {
                romBytes = null
                selected.text = selectedName
                result.text = "ROM no válida: ${e.message ?: "error"}"
            }
        }
    }

    private fun validateRom(data: ByteArray): String {
        if (data.size >= 0xC0) {
            val code = data.copyOfRange(0xAC, 0xB0)
            val validCode = code.all { (it.toInt() and 0xFF) in 48..57 || (it.toInt() and 0xFF) in 65..90 } && code.any { (it.toInt() and 0xFF) in 65..90 }
            var sum = 0
            for (i in 0xA0 until 0xBD) sum = (sum + (data[i].toInt() and 0xFF)) and 0xFF
            if (validCode && (data[0xBD].toInt() and 0xFF) == ((-sum - 0x19) and 0xFF)) {
                val title = String(data, 0xA0, 12, Charsets.US_ASCII).trim()
                return "GBA • " + title + " • código " + String(code, Charsets.US_ASCII)
            }
        }
        require(data.size >= 0x150) { "archivo demasiado pequeño" }
        require(data[0x104] == 0xCE.toByte() && data[0x105] == 0xED.toByte() && data[0x106] == 0x66.toByte()) { "no parece una ROM GB/GBC/GBA válida" }
        var checksum = 0
        for (i in 0x134 until 0x14D) checksum = (checksum - (data[i].toInt() and 0xFF) - 1) and 0xFF
        require(checksum == (data[0x14D].toInt() and 0xFF)) { "checksum de cabecera incorrecto" }
        val cgb = data[0x143].toInt() and 0xFF
        return if (cgb == 0x80 || cgb == 0xC0) "Game Boy Color" else "Game Boy"
    }
    private fun submitPortBuild() {
        val rom = romBytes ?: run { result.text = "Primero selecciona una ROM GB/GBC válida."; return }
        val entered = tokenInput.text.toString().trim()
        val token = entered.ifBlank { loadToken().orEmpty() }
        if (token.isBlank()) { result.text = "Introduce tu token de GitHub la primera vez."; return }
        tokenInput.isEnabled = false
        result.text = "Validando token de GitHub…"
        Thread {
            try {
                validateToken(token)
                if (entered.isNotBlank()) saveToken(token)
                runOnUiThread {
                    tokenInput.setText("")
                    tokenInput.hint = "Token guardado • déjalo vacío"
                    if (selectedPlatform == "GBA") submitGbaBuild(rom, token) else startGbBuild(rom, token)
                }
            } catch (e: Exception) {
                runOnUiThread { result.text = "Token no válido o permisos insuficientes: " + e.message; tokenInput.isEnabled = true }
            }
        }.start()
    }

    private fun startGbBuild(rom: ByteArray, token: String) {
        result.text = "Comprimiendo ROM y enviando solicitud a GitHub…"
        tokenInput.isEnabled = false
        val monitorStart = System.currentTimeMillis()
        Thread {
            try {
                val compressed = ByteArrayOutputStream().use { out ->
                    GZIPOutputStream(out).use { it.write(rom) }
                    out.toByteArray()
                }
                val requestId = "gb-" + System.currentTimeMillis().toString()
                val path = "build-inputs/" + requestId + ".gz"
                val uploadJson = JSONObject().put("message", "Temporary compressed GB build input " + requestId)
                    .put("content", Base64.encodeToString(compressed, Base64.NO_WRAP)).toString()
                val uploadConn = (URL("https://api.github.com/repos/nodexezzz-spec/PortGB/contents/" + path).openConnection() as HttpURLConnection).apply {
                    requestMethod = "PUT"; connectTimeout = 30000; readTimeout = 120000; doOutput = true
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                uploadConn.outputStream.use { it.write(uploadJson.toByteArray(Charsets.UTF_8)) }
                val uploadCode = uploadConn.responseCode
                val uploadResponse = (if (uploadCode in 200..299) uploadConn.inputStream else uploadConn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                uploadConn.disconnect()
                if (uploadCode !in 200..299) throw IllegalStateException(explainWriteFailure("contents", uploadCode, uploadResponse))
                val title = "PORT-BUILD: " + selectedName.take(70)
                val body = "GAMEPORT_ROM_PATH: " + path
                val json = JSONObject().put("title", title).put("body", body).toString()
                val conn = (URL("https://api.github.com/repos/nodexezzz-spec/PortGB/issues").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; connectTimeout = 20000; readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val response = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                conn.disconnect()
                if (code !in 200..299) throw IllegalStateException(explainWriteFailure("issues", code, response))
                val issue = JSONObject(response)
                val issueNumber = issue.optInt("number")
                saveBuildState("GB/GBC", issueNumber.toString(), monitorStart, "Solicitud enviada; esperando compilación")
                runOnUiThread {
                    result.text = "Solicitud enviada (#$issueNumber). GitHub está compilando el APK. La app comprobará el resultado automáticamente."
                    tokenInput.setText("")
                    tokenInput.isEnabled = true
                }
                startWorkflowMonitor("GB/GBC", token, monitorStart)
                pollBuildResult(issueNumber, token)
            } catch (e: Exception) {
                runOnUiThread { result.text = "No se pudo iniciar la compilación: ${e.message ?: "error de conexión"}"; tokenInput.isEnabled = true }
            }
        }.start()
    }

    private fun submitGbaBuild(rom: ByteArray, token: String) {
        val requestId = "gba-" + System.currentTimeMillis().toString()
        result.text = "Subiendo ROM GBA al repositorio privado para iniciar GitHub Actions…"
        tokenInput.isEnabled = false
        val monitorStart = System.currentTimeMillis()
        Thread {
            try {
                val path = "build-inputs/" + requestId + ".gba"
                val payload = JSONObject().put("message", "Temporary GBA build input " + requestId)
                    .put("content", Base64.encodeToString(rom, Base64.NO_WRAP)).toString()
                var uploaded = false
                var lastDnsError: java.net.UnknownHostException? = null
                for (attempt in 1..8) {
                    try {
                        runOnUiThread {
                            result.text = if (attempt == 1) "Subiendo ROM GBA a GitHub…" else
                                "GitHub no resuelve DNS. Reintentando subida automáticamente ($attempt/8)…"
                        }
                        val conn = (URL("https://api.github.com/repos/nodexezzz-spec/PortGB/contents/" + path).openConnection() as HttpURLConnection).apply {
                            requestMethod = "PUT"; connectTimeout = 30000; readTimeout = 120000; doOutput = true
                            setRequestProperty("Accept", "application/vnd.github+json")
                            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                            setRequestProperty("Authorization", "Bearer " + token)
                            setRequestProperty("Content-Type", "application/json; charset=utf-8")
                        }
                        conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                        val code = conn.responseCode
                        val response = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                        conn.disconnect()
                        if (code !in 200..299) throw IllegalStateException(explainWriteFailure("contents", code, response))
                        uploaded = true
                        break
                    } catch (e: java.net.UnknownHostException) {
                        lastDnsError = e
                        if (attempt == 8) throw e
                        Thread.sleep((attempt * 5000L).coerceAtMost(30000L))
                    }
                }
                if (!uploaded) throw lastDnsError ?: java.io.IOException("No se pudo conectar con api.github.com")
                saveBuildState("GBA", requestId, monitorStart, "ROM subida; esperando GitHub Actions")
                runOnUiThread { result.text = "ROM subida. GitHub Actions está creando el port GBA…"; tokenInput.setText("") }
                startWorkflowMonitor("GBA", token, monitorStart)
                pollGbaBuildResult(requestId, token)
            } catch (e: Exception) {
                runOnUiThread {
                    result.text = if (e is java.net.UnknownHostException)
                        "No se puede resolver api.github.com después de 8 intentos. Comprueba la conexión o el DNS privado del teléfono y vuelve a intentarlo."
                    else "No se pudo iniciar el port GBA: " + (e.message ?: "error")
                    tokenInput.isEnabled = true
                }
            }
        }.start()
    }

    private fun pollGbaBuildResult(requestId: String, token: String) {
        Thread {
            var networkErrors = 0
            repeat(360) { attempt ->
                try {
                    Thread.sleep(30000)
                    if (!buildPrefs().getBoolean("pending", false)) return@Thread
                    val url = URL("https://api.github.com/repos/nodexezzz-spec/PortGB/releases/tags/game-port-gba-" + requestId)
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"; connectTimeout = 20000; readTimeout = 30000
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("Authorization", "Bearer " + token)
                        setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    }
                    val code = conn.responseCode
                    val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                    conn.disconnect()
                    networkErrors = 0
                    if (code == 200) {
                        val assets = JSONObject(body).optJSONArray("assets") ?: org.json.JSONArray()
                        var ready = false
                        for (i in 0 until assets.length()) {
                            if (assets.getJSONObject(i).optString("name") == "Game-Port-GBA-debug.apk") ready = true
                        }
                        if (ready) {
                            val fileName = "Game-Port-GBA-" + requestId + ".apk"
                            val saved = downloadReleaseApk(
                                "game-port-gba-" + requestId,
                                "Game-Port-GBA-debug.apk",
                                fileName,
                                token
                            ) ?: throw IllegalStateException("Android no devolvió una ubicación para el APK descargado.")
                            runOnUiThread {
                                setProgress(100, "APK GBA descargado")
                                finishBuildState("APK GBA descargado")
                                result.text = "¡APK GBA descargado! Guardado en la carpeta de descargas de GamePort Studio."
                                result.setTextColor(Color.rgb(150, 255, 170))
                                tokenInput.isEnabled = true
                            }
                            return@Thread
                        }
                    } else if (code != 404) {
                        throw IllegalStateException("GitHub API HTTP " + code + ": " + JSONObject(body).optString("message"))
                    }
                    updateBuildStatus("GitHub está compilando • solicitud " + requestId)
                    runOnUiThread { result.text = "GitHub está compilando el juego GBA… Solicitud: " + requestId; progressLabel.text = "Último port GBA • compilación en curso" }
                } catch (e: java.io.IOException) {
                    networkErrors++
                    val wait = (networkErrors * 30).coerceAtMost(180)
                    runOnUiThread {
                        result.text = "Conexión con GitHub interrumpida (DNS/red). Reintentando automáticamente en el siguiente ciclo. Intentos: $networkErrors. Comprueba tu conexión si continúa."
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        result.text = "Error consultando la publicación GBA: " + (e.message ?: "error")
                        tokenInput.isEnabled = true
                    }
                    return@Thread
                }
            }
            runOnUiThread {
                result.text = "No se pudo confirmar la publicación tras varios intentos. La compilación puede seguir en GitHub Actions; vuelve a consultar cuando haya conexión."
                tokenInput.isEnabled = true
            }
        }.start()
    }

    private fun pollBuildResult(issueNumber: Int, token: String) {
        Thread {
            try {
                repeat(180) {
                    Thread.sleep(10000)
                    if (!buildPrefs().getBoolean("pending", false)) return@Thread
                    val commentsUrl = URL("https://api.github.com/repos/nodexezzz-spec/PortGB/issues/$issueNumber/comments")
                    val commentsConn = (commentsUrl.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"; connectTimeout = 15000; readTimeout = 20000
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("Authorization", "Bearer $token")
                        setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    }
                    val commentsCode = commentsConn.responseCode
                    val commentsBody = (if (commentsCode in 200..299) commentsConn.inputStream else commentsConn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                    commentsConn.disconnect()
                    if (commentsCode !in 200..299) throw IllegalStateException("No se pudo consultar el estado (HTTP $commentsCode).")
                    val comments = org.json.JSONArray(commentsBody)
                    var ready = false
                    for (i in 0 until comments.length()) {
                        if (comments.getJSONObject(i).optString("body").contains("GAMEPORT_BUILD_READY")) {
                            ready = true
                            break
                        }
                    }
                    if (ready) {
                        val fileName = "Game-Port-GB-" + issueNumber + ".apk"
                        val saved = downloadReleaseApk(
                            "game-port-" + issueNumber,
                            "Game-Port-GB-debug.apk",
                            fileName,
                            token
                        ) ?: throw IllegalStateException("Android no devolvió una ubicación para el APK descargado.")
                        runOnUiThread {
                            setProgress(100, "APK GB/GBC descargado")
                            finishBuildState("APK GB/GBC descargado")
                            result.text = "¡APK GB/GBC descargado! Guardado en la carpeta de descargas de GamePort Studio."
                            result.setTextColor(Color.rgb(150, 255, 170))
                            tokenInput.isEnabled = true
                        }
                        return@Thread
                    }
                    updateBuildStatus("GitHub sigue compilando")
                    runOnUiThread { result.text = "GitHub sigue compilando el APK…\\nSolicitud #$issueNumber\\nComprobando cada 10 segundos."; progressLabel.text = "Último port GB/GBC • compilación en curso" }
                }
                runOnUiThread { result.text = "La compilación sigue en curso. Abre la app más tarde para volver a consultar el resultado." }
            } catch (e: Exception) {
                val dnsFailure = generateSequence(e as Throwable?) { it.cause }.any { it is java.net.UnknownHostException }
                val detail = if (dnsFailure) {
                    "El teléfono no puede resolver api.github.com por DNS. El token no se ha podido comprobar. Cambia entre Wi‑Fi y datos móviles, revisa DNS privado/VPN y vuelve a intentarlo."
                } else {
                    "No se pudo descargar el APK: ${e.message ?: "error de conexión"}. Si aparece HTTP 401/403, revisa el token y sus permisos."
                }
                runOnUiThread {
                    result.text = detail
                    result.setTextColor(Color.WHITE)
                    tokenInput.isEnabled = true
                }
            }
        }.start()
    }

    private fun githubGet(token: String, endpoint: String): Pair<Int, String> {
        val c = (URL("https://api.github.com" + endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 15000; readTimeout = 20000
            setRequestProperty("Authorization", "Bearer " + token)
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        val code = c.responseCode
        val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        c.disconnect()
        return Pair(code, body)
    }

    private fun validateToken(token: String) {
        if (token.any { it.isWhitespace() } || token.length < 20) {
            throw IllegalStateException("El token está incompleto o contiene espacios. Vuelve a copiarlo desde GitHub.")
        }
        val repoCheck = githubGet(token, "/repos/nodexezzz-spec/PortGB")
        if (repoCheck.first == 401) throw IllegalStateException("GitHub rechaza el token (401): está mal copiado, caducado o revocado.")
        if (repoCheck.first == 404) throw IllegalStateException("El token no puede ver nodexezzz-spec/PortGB. En Repository access selecciona ese repositorio.")
        if (repoCheck.first !in 200..299) throw IllegalStateException("Error comprobando el repositorio (HTTP ${repoCheck.first}): ${JSONObject(repoCheck.second).optString("message")}")
        if (!JSONObject(repoCheck.second).optBoolean("private", false)) {
            throw IllegalStateException("El repositorio PortGB debe ser privado antes de subir una ROM. Hazlo privado en GitHub y vuelve a intentarlo.")
        }

        val contentsCheck = githubGet(token, "/repos/nodexezzz-spec/PortGB/contents/README.md")
        if (contentsCheck.first == 401 || contentsCheck.first == 403) {
            throw IllegalStateException("El token no puede leer los archivos del repositorio. En Fine-grained permissions configura Contents → Read and write.")
        }
        if (contentsCheck.first !in 200..299) throw IllegalStateException("No se pudo leer README (HTTP ${contentsCheck.first}).")

        val actionsCheck = githubGet(token, "/repos/nodexezzz-spec/PortGB/actions/runs?per_page=1")
        if (actionsCheck.first == 401 || actionsCheck.first == 403) {
            throw IllegalStateException("Token reconocido y acceso al código correcto, pero falta Actions: Read. Configura Actions → Read-only.")
        }
        if (actionsCheck.first !in 200..299) throw IllegalStateException("Error consultando Actions (HTTP ${actionsCheck.first}): ${JSONObject(actionsCheck.second).optString("message")}")
    }

    private fun explainWriteFailure(operation: String, code: Int, body: String): String {
        val message = try { JSONObject(body).optString("message", "") } catch (_: Exception) { "" }
        if (code == 401) return "Token caducado, revocado o incorrecto (HTTP 401)."
        if (code == 403 || code == 404) return when (operation) {
            "issues" -> "Token válido, pero falta Issues: Read and write para crear la solicitud."
            "contents" -> "Token válido, pero falta Contents: Read and write para subir la ROM GBA."
            else -> "Permiso denegado (HTTP $code): $message"
        }
        return "GitHub respondió HTTP $code: ${if (message.isBlank()) "sin detalles" else message}"
    }

    private fun saveToken(token: String) {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        var key = ks.getKey("gameport_token_key", null) as? SecretKey
        if (key == null) {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            gen.init(KeyGenParameterSpec.Builder("gameport_token_key", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            key = gen.generateKey()
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        getSharedPreferences("secure_settings", MODE_PRIVATE).edit()
            .putString("token_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("token_data", Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply()
    }

    private fun loadToken(): String? {
        return try {
            val prefs = getSharedPreferences("secure_settings", MODE_PRIVATE)
            val iv = Base64.decode(prefs.getString("token_iv", null) ?: return null, Base64.NO_WRAP)
            val encrypted = Base64.decode(prefs.getString("token_data", null) ?: return null, Base64.NO_WRAP)
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = ks.getKey("gameport_token_key", null) as? SecretKey ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) { null }
    }

    private fun resetProgress(message: String) {
        runOnUiThread { buildProgress.progress = 2; progressLabel.text = message }
    }

    private fun setProgress(value: Int, message: String) {
        runOnUiThread {
            buildProgress.progress = value.coerceIn(0, 100)
            progressLabel.text = message + " • " + value.coerceIn(0, 100) + "%"
        }
    }

    private fun startWorkflowMonitor(platform: String, token: String, startedAt: Long) {
        Thread {
            for (attempt in 0 until 360) {
                try {
                    Thread.sleep(10000)
                    val runsConn = (URL("https://api.github.com/repos/nodexezzz-spec/PortGB/actions/runs?per_page=20").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"; connectTimeout = 15000; readTimeout = 20000
                        setRequestProperty("Authorization", "Bearer " + token)
                        setRequestProperty("Accept", "application/vnd.github+json")
                    }
                    val runsCode = runsConn.responseCode
                    val runsBody = (if (runsCode in 200..299) runsConn.inputStream else runsConn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                    runsConn.disconnect()
                    if (runsCode !in 200..299) throw IllegalStateException("Actions HTTP " + runsCode)
                    val runs = JSONObject(runsBody).optJSONArray("workflow_runs") ?: org.json.JSONArray()
                    var selectedRun: JSONObject? = null
                    for (i in 0 until runs.length()) {
                        val candidate = runs.getJSONObject(i)
                        val path = candidate.optString("path")
                        val createdAt = try { Instant.parse(candidate.optString("created_at")).toEpochMilli() } catch (_: Exception) { 0L }
                        if (createdAt >= startedAt - 5000 && ((platform == "GBA" && path.endsWith("build-gba-port.yml")) ||
                            (platform != "GBA" && path.endsWith("build-gb-port.yml")))) {
                            selectedRun = candidate
                            break
                        }
                    }
                    val run = selectedRun
                    if (run == null) { setProgress(3, "Esperando inicio de GitHub Actions"); continue }
                    val runId = run.optLong("id")
                    val jobsConn = (URL("https://api.github.com/repos/nodexezzz-spec/PortGB/actions/runs/" + runId + "/jobs?per_page=50").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"; connectTimeout = 15000; readTimeout = 20000
                        setRequestProperty("Authorization", "Bearer " + token)
                        setRequestProperty("Accept", "application/vnd.github+json")
                    }
                    val jobsCode = jobsConn.responseCode
                    val jobsBody = (if (jobsCode in 200..299) jobsConn.inputStream else jobsConn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                    jobsConn.disconnect()
                    if (jobsCode !in 200..299) throw IllegalStateException("Jobs HTTP " + jobsCode)
                    val jobs = JSONObject(jobsBody).optJSONArray("jobs") ?: org.json.JSONArray()
                    var total = 0
                    var completed = 0
                    var active = "Preparando compilación"
                    var failed = false
                    for (j in 0 until jobs.length()) {
                        val steps = jobs.getJSONObject(j).optJSONArray("steps") ?: org.json.JSONArray()
                        for (k in 0 until steps.length()) {
                            val step = steps.getJSONObject(k)
                            total++
                            if (step.optString("status") == "completed") completed++
                            if (step.optString("status") == "in_progress") active = step.optString("name", active)
                            if (step.optString("conclusion") == "failure") failed = true
                        }
                    }
                    val percent = if (total > 0) (completed * 95 / total).coerceIn(4, 95) else 5
                    val conclusion = run.optString("conclusion")
                    if (failed || (run.optString("status") == "completed" && conclusion != "success")) {
                        val detail = if (failed) active else conclusion.ifBlank { "sin resultado" }
                        finishBuildState("Error de compilación • " + detail)
                        setProgress(percent, "Error de compilación • " + detail)
                        return@Thread
                    }
                    if (run.optString("status") == "completed" && conclusion == "success") {
                        setProgress(97, "Compilación terminada • esperando publicación del APK")
                        return@Thread
                    }
                    setProgress(percent, active)
                } catch (_: Exception) {
                    setProgress(2, "Consultando GitHub Actions…")
                }
            }
        }.start()
    }

    private fun downloadReleaseApk(tag: String, assetName: String, fileName: String, token: String): Uri? {
        val releaseUrl = URL("https://api.github.com/repos/nodexezzz-spec/PortGB/releases/tags/" + tag)
        val releaseConn = (releaseUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 20000; readTimeout = 30000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        val releaseCode = releaseConn.responseCode
        val releaseBody = (if (releaseCode in 200..299) releaseConn.inputStream else releaseConn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        releaseConn.disconnect()
        if (releaseCode !in 200..299) throw IllegalStateException("No se pudo obtener la publicación (HTTP $releaseCode): ${JSONObject(releaseBody).optString("message")}")
        val assets = JSONObject(releaseBody).optJSONArray("assets") ?: throw IllegalStateException("La publicación no contiene archivos.")
        var assetId = -1L
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            if (asset.optString("name") == assetName) { assetId = asset.optLong("id", -1L); break }
        }
        if (assetId <= 0L) throw IllegalStateException("GitHub todavía no ha publicado el archivo APK.")
        var downloadUrl = URL("https://api.github.com/repos/nodexezzz-spec/PortGB/releases/assets/" + assetId)
        var downloadConn: HttpURLConnection? = null
        var redirects = 0
        while (true) {
            val conn = (downloadUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"; connectTimeout = 30000; readTimeout = 180000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                if (downloadUrl.host.equals("api.github.com", true)) setRequestProperty("Authorization", "Bearer $token")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank() || ++redirects > 5) throw IllegalStateException("Redirección de descarga inválida.")
                downloadUrl = URL(downloadUrl, location)
                continue
            }
            if (code !in 200..299) {
                val error = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                conn.disconnect()
                throw IllegalStateException("Error descargando el APK (HTTP $code): $error")
            }
            downloadConn = conn
            break
        }
        val assetConn = downloadConn ?: throw IllegalStateException("No se pudo abrir la descarga del APK.")
        val tempFile = java.io.File(cacheDir, "download-${System.currentTimeMillis()}.apk")
        try {
            assetConn.inputStream.use { input -> tempFile.outputStream().use { output -> input.copyTo(output) } }
            if (!tempFile.isFile || tempFile.length() < 100_000L) throw IllegalStateException("Descarga vacía o incompleta (${tempFile.length()} bytes).")
            tempFile.inputStream().use { input ->
                if (input.read() != 0x50 || input.read() != 0x4B) throw IllegalStateException("GitHub no devolvió un APK válido.")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/GamePortStudio")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Android no permitió crear el archivo en Descargas.")
                try {
                    contentResolver.openOutputStream(uri)?.use { output ->
                        tempFile.inputStream().use { input -> input.copyTo(output) }
                    } ?: throw IllegalStateException("No se pudo guardar el archivo APK.")
                    contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                    return uri
                } catch (e: Exception) {
                    contentResolver.delete(uri, null, null)
                    throw e
                }
            } else {
                val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: throw IllegalStateException("No hay carpeta de descargas disponible.")
                if (!dir.exists()) dir.mkdirs()
                val file = java.io.File(dir, fileName)
                tempFile.copyTo(file, overwrite = true)
                return Uri.fromFile(file)
            }
        } finally {
            tempFile.delete()
            assetConn.disconnect()
        }
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply { text = value; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD); setPadding(0, 7, 0, 7) }
    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, height) }
    private fun matchWrap() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    companion object { private const val REQUEST_ROM = 41 }
}
