package com.nodex.gameportstudio

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.text.InputType
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPOutputStream
import android.util.Base64
import android.text.util.Linkify

class MainActivity : Activity() {
    private lateinit var result: TextView
    private lateinit var selected: TextView
    private lateinit var tokenInput: EditText
    private var selectedUri: Uri? = null
    private var selectedName = "game.gb"
    private var romBytes: ByteArray? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(10, 8, 18)
        window.navigationBarColor = Color.rgb(10, 8, 18)
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 28, 24, 24); setBackgroundColor(Color.rgb(10, 8, 18)) }
        val scroll = ScrollView(this).apply { addView(page) }
        page.addView(label("GAMEPORT STUDIO", 27f, Color.WHITE, true))
        page.addView(label("Creador de ports nativos • Game Boy", 14f, Color.rgb(184, 160, 220), false))
        page.addView(space(18))
        page.addView(label("1. Selecciona una ROM GB o GBC", 17f, Color.WHITE, true))
        page.addView(Button(this).apply { text = "SELECCIONAR ROM"; setOnClickListener { openRomPicker() } }, matchWrap())
        selected = label("Ningún archivo seleccionado", 14f, Color.LTGRAY, false)
        page.addView(selected)
        page.addView(space(14))
        page.addView(label("2. Token de GitHub", 17f, Color.WHITE, true))
        page.addView(label("Token fine-grained para nodexezzz-spec/PortGB con permiso Issues: Read and write. Solo se usa para enviar la solicitud y no se guarda.", 13f, Color.LTGRAY, false))
        tokenInput = EditText(this).apply {
            hint = "ghp_… / github_pat_…"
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
        page.addView(space(18))
        page.addView(label("Cómo funciona", 17f, Color.WHITE, true))
        page.addView(label("La app comprueba la cabecera GB/GBC, comprime la ROM y envía una solicitud al repositorio privado. GitHub Actions ejecuta el recompilador nativo y, si la compilación pasa las verificaciones, publica el APK en Releases. No es un emulador. La compatibilidad depende del juego y del hardware que use.", 14f, Color.LTGRAY, false))
        page.addView(space(14))
        page.addView(Button(this).apply {
            text = "VER COMPILACIONES DE PORTGB"
            setOnClickListener { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/nodexezzz-spec/PortGB/actions"))) }
        }, matchWrap())
        setContentView(scroll)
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
                val info = validateGb(bytes)
                selected.text = "$selectedName • ${bytes.size} bytes • $info"
                result.text = "ROM válida. Introduce tu token de GitHub y pulsa CREAR APK DEL JUEGO."
            } catch (e: Exception) {
                romBytes = null
                selected.text = selectedName
                result.text = "ROM no válida: ${e.message ?: "error"}"
            }
        }
    }

    private fun validateGb(data: ByteArray): String {
        require(data.size >= 0x150) { "archivo demasiado pequeño" }
        require(data[0x104] == 0xCE.toByte() && data[0x105] == 0xED.toByte() && data[0x106] == 0x66.toByte()) { "no parece una ROM GB/GBC sin comprimir" }
        var checksum = 0
        for (i in 0x134 until 0x14D) checksum = (checksum - (data[i].toInt() and 0xFF) - 1) and 0xFF
        require(checksum == (data[0x14D].toInt() and 0xFF)) { "checksum de cabecera incorrecto" }
        val cgb = data[0x143].toInt() and 0xFF
        return if (cgb == 0x80 || cgb == 0xC0) "Game Boy Color" else "Game Boy"
    }

    private fun submitPortBuild() {
        val rom = romBytes ?: run { result.text = "Primero selecciona una ROM GB/GBC válida."; return }
        val token = tokenInput.text.toString().trim()
        if (token.isBlank()) { result.text = "Introduce un token fine-grained con permiso Issues: Read and write para nodexezzz-spec/PortGB."; return }
        result.text = "Comprimiendo ROM y enviando solicitud a GitHub…"
        tokenInput.isEnabled = false
        Thread {
            try {
                val compressed = ByteArrayOutputStream().use { out ->
                    GZIPOutputStream(out).use { it.write(rom) }
                    out.toByteArray()
                }
                val payload = Base64.encodeToString(compressed, Base64.NO_WRAP)
                require(payload.length <= 58000) { "ROM demasiado grande para el canal de solicitud actual (límite comprimido: 58.000 caracteres)." }
                val title = "PORT-BUILD: " + selectedName.take(70)
                val body = "<!-- GAMEPORT_ROM_START -->\n" + payload + "\n<!-- GAMEPORT_ROM_END -->"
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
                if (code !in 200..299) throw IllegalStateException("GitHub respondió HTTP $code: " + JSONObject(response).optString("message", "comprueba el token y sus permisos"))
                val issue = JSONObject(response)
                val issueNumber = issue.optInt("number")
                runOnUiThread {
                    result.text = "Solicitud enviada (#$issueNumber). GitHub está compilando el APK. La app comprobará el resultado automáticamente."
                    tokenInput.setText("")
                    tokenInput.isEnabled = true
                }
                pollBuildResult(issueNumber, token)
            } catch (e: Exception) {
                runOnUiThread { result.text = "No se pudo iniciar la compilación: ${e.message ?: "error de conexión"}"; tokenInput.isEnabled = true }
            }
        }.start()
    }

    private fun pollBuildResult(issueNumber: Int, token: String) {
        Thread {
            try {
                repeat(180) {
                    Thread.sleep(10000)
                    val conn = (URL("https://api.github.com/repos/nodexezzz-spec/PortGB/issues/$issueNumber/comments").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"; connectTimeout = 15000; readTimeout = 20000
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("Authorization", "Bearer $token")
                        setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    }
                    val code = conn.responseCode
                    val response = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                    conn.disconnect()
                    if (code !in 200..299) throw IllegalStateException("No se pudo consultar el estado (HTTP $code).")
                    val comments = org.json.JSONArray(response)
                    for (i in 0 until comments.length()) {
                        val body = comments.getJSONObject(i).optString("body")
                        if (body.contains("GAMEPORT_BUILD_READY")) {
                            val releaseUrl = Regex("https://github\\.com/[^\\s]+/releases/tag/[^\\s]+").find(body)?.value ?: "https://github.com/nodexezzz-spec/PortGB/releases"
                            runOnUiThread {
                                result.text = "¡APK terminado! Pulsa el enlace para abrir la descarga:\\n$releaseUrl"
                                Linkify.addLinks(result, Linkify.WEB_URLS)
                                result.movementMethod = android.text.method.LinkMovementMethod.getInstance()
                            }
                            return@Thread
                        }
                    }
                    runOnUiThread { result.text = "GitHub sigue compilando el APK…\\nSolicitud #$issueNumber\\nComprobando cada 10 segundos." }
                }
                runOnUiThread { result.text = "La compilación sigue en curso. Puedes consultar el estado en VER COMPILACIONES DE PORTGB." }
            } catch (e: Exception) {
                runOnUiThread { result.text = "No se pudo consultar el resultado: ${e.message ?: "error de conexión"}." }
            }
        }.start()
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply { text = value; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD); setPadding(0, 7, 0, 7) }
    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, height) }
    private fun matchWrap() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    companion object { private const val REQUEST_ROM = 41 }
}
