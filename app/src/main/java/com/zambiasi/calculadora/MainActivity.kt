package com.zambiasi.calculadora

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {

    private lateinit var tvExpression: TextView
    private lateinit var tvPreview: TextView

    private val expression = StringBuilder()
    private var result: Double = 0.0
    private var lastOperator: String = ""
    private var lastOperand: Double = 0.0
    private var justEvaluated = false

    private val history = mutableListOf<String>()
    private lateinit var historyFile: File

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvExpression = findViewById(R.id.expression)
        tvPreview = findViewById(R.id.preview)
        historyFile = File(filesDir, "history.json")
        loadHistory()

        val digitMap = mapOf(
            R.id.btn0 to "0", R.id.btn1 to "1", R.id.btn2 to "2", R.id.btn3 to "3",
            R.id.btn4 to "4", R.id.btn5 to "5", R.id.btn6 to "6", R.id.btn7 to "7",
            R.id.btn8 to "8", R.id.btn9 to "9"
        )
        for ((id, digit) in digitMap) {
            findViewById<Button>(id).setOnClickListener { onDigit(digit) }
        }

        findViewById<Button>(R.id.btnDot).setOnClickListener { onDigit(".") }
        findViewById<Button>(R.id.btnAdd).setOnClickListener { onOperator("+") }
        findViewById<Button>(R.id.btnSub).setOnClickListener { onOperator("−") }
        findViewById<Button>(R.id.btnMul).setOnClickListener { onOperator("×") }
        findViewById<Button>(R.id.btnDiv).setOnClickListener { onOperator("÷") }
        findViewById<Button>(R.id.btnEq).setOnClickListener  { onEquals() }
        findViewById<Button>(R.id.btnC).setOnClickListener   { onClear() }
        findViewById<Button>(R.id.btnBack).setOnClickListener { onBackspace() }
        findViewById<Button>(R.id.btnSqrt).setOnClickListener { onSqrt() }
        findViewById<Button>(R.id.btnPercent).setOnClickListener { onPercent() }

        findViewById<TextView>(R.id.btnHistory).setOnClickListener { showHistory() }
        findViewById<TextView>(R.id.btnUpdate).setOnClickListener  { checkForUpdates() }

        updateDisplay()
    }

    private fun onDigit(d: String) {
        if (justEvaluated) {
            expression.clear()
            lastOperator = ""
            lastOperand = 0.0
            justEvaluated = false
        }
        if (d == "." && expression.isNotEmpty() && isOperatorChar(expression.last())) {
            expression.append("0.")
            updateDisplay()
            return
        }
        if (d == "." && currentNumber().contains(".")) return
        if (expression.isNotEmpty() && expression.last() == '0') {
            val lastOp = lastOperatorIndex()
            val cur = expression.substring(lastOp + 1)
            if (cur == "0" && d != ".") expression.setLength(expression.length - 1)
        }
        expression.append(d)
        updateDisplay()
    }

    private fun onOperator(op: String) {
        if (justEvaluated) {
            justEvaluated = false
            expression.clear()
            expression.append(formatResult(result))
        }
        if (expression.isEmpty()) return
        if (isOperatorChar(expression.last())) {
            expression.setLength(expression.length - 1)
            expression.append(op)
            updateDisplay()
            return
        }
        if (expression.last() == '.') expression.append('0')
        expression.append(op)
        updateDisplay()
    }

    private fun onEquals() {
        if (expression.isEmpty()) return
        if (isOperatorChar(expression.last())) expression.setLength(expression.length - 1)

        if (justEvaluated && lastOperator.isNotEmpty()) {
            val prev = result
            result = applyOp(prev, lastOperand, lastOperator)
            val saved = "${formatResult(prev)}$lastOperator${formatNumber(lastOperand)}"
            tvExpression.text = "$saved ="
            tvPreview.text = formatResult(result)
            addToHistory("$saved = ${formatResult(result)}")
        } else {
            val exprText = expression.toString()
            val value = evaluate(exprText) ?: return
            result = value
            val idx = lastOperatorIndex()
            if (idx >= 0) {
                lastOperator = expression.substring(idx, idx + 1)
                lastOperand = expression.substring(idx + 1).toDoubleOrNull() ?: 0.0
            }
            tvExpression.text = "$exprText ="
            tvPreview.text = formatResult(result)
            addToHistory("$exprText = ${formatResult(result)}")
        }
        justEvaluated = true
    }

    private fun onClear() {
        expression.clear()
        result = 0.0
        lastOperator = ""
        lastOperand = 0.0
        justEvaluated = false
        updateDisplay()
    }

    private fun onBackspace() {
        if (justEvaluated) { onClear(); return }
        if (expression.isNotEmpty()) {
            expression.setLength(expression.length - 1)
            updateDisplay()
        }
    }

    private fun onSqrt() {
        if (justEvaluated) {
            val prev = result
            if (prev < 0) {
                Toast.makeText(this, "Raiz de negativo", Toast.LENGTH_SHORT).show()
                return
            }
            result = Math.sqrt(prev)
            expression.clear()
            expression.append(formatResult(result))
            lastOperator = ""
            lastOperand = 0.0
            tvExpression.text = "√(${formatResult(prev)}) ="
            tvPreview.text = formatResult(result)
            addToHistory("√(${formatResult(prev)}) = ${formatResult(result)}")
            return
        }
        val numStr = currentNumber()
        if (numStr.isEmpty()) return
        val num = numStr.toDoubleOrNull() ?: return
        if (num < 0) {
            Toast.makeText(this, "Raiz de negativo", Toast.LENGTH_SHORT).show()
            return
        }
        val sqrtVal = Math.sqrt(num)
        val prefix = expression.substring(0, expression.length - numStr.length)
        expression.clear()
        expression.append(prefix)
        expression.append(formatNumber(sqrtVal))
        updateDisplay()
    }

    private fun onPercent() {
        if (justEvaluated) {
            val prev = result
            result = prev / 100.0
            expression.clear()
            expression.append(formatResult(result))
            lastOperator = ""
            lastOperand = 0.0
            tvExpression.text = "${formatResult(prev)}% ="
            tvPreview.text = formatResult(result)
            addToHistory("${formatResult(prev)}% = ${formatResult(result)}")
            return
        }
        val numStr = currentNumber()
        if (numStr.isEmpty()) return
        val num = numStr.toDoubleOrNull() ?: return
        val idx = lastOperatorIndex()
        if (idx >= 0) {
            val op = expression[idx]
            val beforeOp = expression.substring(0, idx)
            if (op == '+' || op == '\u2212') {
                val first = evaluate(beforeOp)
                if (first != null) {
                    val computed = first * num / 100.0
                    expression.clear()
                    expression.append(beforeOp)
                    expression.append(op)
                    expression.append(formatNumber(computed))
                    updateDisplay()
                    return
                }
            }
        }
        val pct = num / 100.0
        val prefix = expression.substring(0, expression.length - numStr.length)
        expression.clear()
        expression.append(prefix)
        expression.append(formatNumber(pct))
        updateDisplay()
    }

    private fun currentNumber(): String {
        val idx = lastOperatorIndex()
        return expression.substring(idx + 1)
    }

    private fun lastOperatorIndex(): Int {
        for (i in expression.length - 1 downTo 0) {
            if (isOperatorChar(expression[i])) return i
        }
        return -1
    }

    private fun isOperatorChar(c: Char): Boolean =
        c == '+' || c == '−' || c == '×' || c == '÷'

    private fun evaluate(expr: String): Double? {
        if (expr.isEmpty()) return null
        val tokens = tokenize(expr)
        if (tokens.isEmpty()) return null
        var acc = tokens[0].toDoubleOrNull() ?: return null
        var i = 1
        while (i + 1 < tokens.size) {
            val op = tokens[i]
            val n = tokens[i + 1].toDoubleOrNull() ?: return null
            acc = applyOp(acc, n, op)
            i += 2
        }
        return acc
    }

    private fun tokenize(expr: String): List<String> {
        val tokens = mutableListOf<String>()
        val cur = StringBuilder()
        for (c in expr) {
            if (isOperatorChar(c)) {
                if (cur.isNotEmpty()) { tokens.add(cur.toString()); cur.clear() }
                tokens.add(c.toString())
            } else cur.append(c)
        }
        if (cur.isNotEmpty()) tokens.add(cur.toString())
        return tokens
    }

    private fun applyOp(a: Double, b: Double, op: String): Double = when (op) {
        "+" -> a + b
        "−" -> a - b
        "×" -> a * b
        "÷" -> if (b == 0.0) Double.NaN else a / b
        else -> b
    }

    private fun formatNumber(v: Double): String {
        if (v.isNaN()) return "erro"
        if (v.isInfinite()) return "∞"
        val asLong = v.toLong().toDouble()
        return if (v == asLong) v.toLong().toString() else v.toString()
    }

    private fun formatResult(v: Double): String = formatNumber(v)

    private fun updateDisplay() {
        if (justEvaluated) return
        tvExpression.text = expression.toString()
        if (expression.isNotEmpty() && expression.any { isOperatorChar(it) }) {
            var e = expression.toString()
            if (isOperatorChar(e.last())) e = e.dropLast(1)
            val v = evaluate(e)
            if (v != null && !v.isNaN()) tvPreview.text = "= ${formatResult(v)}"
            else tvPreview.text = ""
        } else {
            tvPreview.text = ""
        }
    }

    private fun addToHistory(entry: String) {
        history.add(0, entry)
        if (history.size > 50) history.removeAt(history.size - 1)
        saveHistory()
    }

    private fun saveHistory() {
        try {
            val arr = JSONArray()
            for (h in history) arr.put(h)
            historyFile.writeText(arr.toString())
        } catch (_: Exception) {}
    }

    private fun loadHistory() {
        try {
            if (historyFile.exists()) {
                val t = historyFile.readText()
                if (t.isNotEmpty()) {
                    val arr = JSONArray(t)
                    history.clear()
                    for (i in 0 until arr.length()) history.add(arr.getString(i))
                }
            }
        } catch (_: Exception) {}
    }

    private fun showHistory() {
        if (history.isEmpty()) {
            Toast.makeText(this, "Sem histórico ainda.", Toast.LENGTH_SHORT).show()
            return
        }
        val items: Array<CharSequence> = history.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Histórico")
            .setItems(items) { _, _ -> }
            .setPositiveButton("Limpar") { _, _ ->
                history.clear()
                saveHistory()
                Toast.makeText(this, "Histórico limpo.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Fechar", null)
            .show()
    }

    private fun checkForUpdates() {
        Thread {
            try {
                val apiUrl = "https://api.github.com/repos/Zambiasi1377/CalculadoraApp/releases/latest"
                val conn = URL(apiUrl).openConnection() as HttpURLConnection
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "CalculadoraApp/1.0")
                conn.connectTimeout = 15000
                conn.readTimeout = 15000

                if (conn.responseCode != 200) {
                    runOnUiThread {
                        Toast.makeText(this, "Sem releases publicadas ainda.", Toast.LENGTH_SHORT).show()
                    }
                    return@Thread
                }

                val json = conn.inputStream.bufferedReader().readText()
                val release = JSONObject(json)
                val tagName = release.getString("tag_name").removePrefix("v").removePrefix("V")
                val assets = release.getJSONArray("assets")

                var apkUrl: String? = null
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.getString("name").endsWith(".apk")) {
                        apkUrl = a.getString("browser_download_url")
                        break
                    }
                }

                val currentVersion = packageManager.getPackageInfo(packageName, 0).versionName ?: "0"
                if (apkUrl != null && isNewerVersion(tagName, currentVersion)) {
                    runOnUiThread { showUpdateDialog(apkUrl) }
                } else {
                    runOnUiThread {
                        Toast.makeText(this, "Você já está na versão mais recente.", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Erro: ${e.javaClass.simpleName}: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        val r = remote.split(".").mapNotNull { it.toIntOrNull() }
        val l = local.split(".").mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(r.size, l.size)) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv > lv) return true
            if (rv < lv) return false
        }
        return false
    }

    private fun showUpdateDialog(apkUrl: String) {
        AlertDialog.Builder(this)
            .setTitle("Atualização disponível")
            .setMessage("Deseja baixar e instalar a nova versão?")
            .setPositiveButton("Atualizar") { _, _ -> downloadAndInstall(apkUrl) }
            .setNegativeButton("Agora não", null)
            .show()
    }

    private fun downloadAndInstall(apkUrl: String) {
        Thread {
            try {
                var currentUrl = apkUrl
                var redirects = 0
                var conn: HttpURLConnection
                while (true) {
                    conn = URL(currentUrl).openConnection() as HttpURLConnection
                    conn.setRequestProperty("User-Agent", "CalculadoraApp/1.0")
                    conn.setRequestProperty("Accept", "application/octet-stream")
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = 15000
                    conn.readTimeout = 30000
                    val code = conn.responseCode
                    if (code in 300..399 && redirects < 5) {
                        val loc = conn.getHeaderField("Location") ?: break
                        currentUrl = if (loc.startsWith("http")) loc else URL(URL(currentUrl), loc).toString()
                        conn.disconnect()
                        redirects++
                    } else {
                        if (code != 200) throw Exception("HTTP $code em $currentUrl")
                        break
                    }
                }
                val apkFile = File(cacheDir, "update.apk")
                conn.inputStream.use { input ->
                    apkFile.outputStream().use { output -> input.copyTo(output) }
                }
                conn.disconnect()
                runOnUiThread { installApk(apkFile) }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Falha no download: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun installApk(apkFile: File) {
        if (!packageManager.canRequestPackageInstalls()) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
            Toast.makeText(this, "Ative 'Instalar apps desconhecidos' e tente de novo.", Toast.LENGTH_LONG).show()
            return
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }
}