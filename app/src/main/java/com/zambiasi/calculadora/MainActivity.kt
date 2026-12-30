package com.zambiasi.calculadora

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.widget.Button
import android.widget.GridLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.random.Random

class MainActivity : Activity() {

    private lateinit var tvExpression: TextView
    private lateinit var tvPreview: TextView
    private lateinit var sciPanel: GridLayout

    private val expression = StringBuilder()
    private var result: Double = 0.0
    private var justEvaluated = false
    private var memory: Double = 0.0
    private var lastAnswer: Double = 0.0
    private var lastOperation: Pair<String, Double>? = null

    private val history = mutableListOf<String>()
    private lateinit var historyFile: File

    private var vibrator: Vibrator? = null

    private val numberFormat = DecimalFormat("#,##0.##########").apply {
        decimalFormatSymbols = DecimalFormatSymbols(Locale("pt", "BR"))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvExpression = findViewById(R.id.expression)
        tvPreview = findViewById(R.id.preview)
        sciPanel = findViewById(R.id.sciPanel)
        historyFile = File(filesDir, "history.json")
        loadHistory()

        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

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
        findViewById<Button>(R.id.btnEq).setOnClickListener { onEquals() }
        findViewById<Button>(R.id.btnC).setOnClickListener { onClear() }
        findViewById<Button>(R.id.btnBack).setOnClickListener { onBackspace() }
        findViewById<Button>(R.id.btnPercent).setOnClickListener { onPercent() }
        findViewById<Button>(R.id.btnAns).setOnClickListener { onAns() }

        findViewById<Button>(R.id.btnLParen).setOnClickListener { onInsert("(") }
        findViewById<Button>(R.id.btnRParen).setOnClickListener { onInsert(")") }
        findViewById<Button>(R.id.btnPi).setOnClickListener { onInsert("π") }
        findViewById<Button>(R.id.btnE).setOnClickListener { onInsert("e") }
        findViewById<Button>(R.id.btnSin).setOnClickListener { onInsert("sin(") }
        findViewById<Button>(R.id.btnCos).setOnClickListener { onInsert("cos(") }
        findViewById<Button>(R.id.btnTan).setOnClickListener { onInsert("tan(") }
        findViewById<Button>(R.id.btnSqrt).setOnClickListener { onInsert("√(") }
        findViewById<Button>(R.id.btnLog).setOnClickListener { onInsert("log(") }
        findViewById<Button>(R.id.btnLn).setOnClickListener { onInsert("ln(") }
        findViewById<Button>(R.id.btnSquare).setOnClickListener { onPostfix("²") }
        findViewById<Button>(R.id.btnPow).setOnClickListener { onOperator("^") }
        findViewById<Button>(R.id.btnFact).setOnClickListener { onPostfix("!") }
        findViewById<Button>(R.id.btnInv).setOnClickListener { onReciprocal() }
        findViewById<Button>(R.id.btnRand).setOnClickListener { onRand() }
        findViewById<Button>(R.id.btnToggleSign).setOnClickListener { onToggleSign() }

        findViewById<Button>(R.id.btnMC).setOnClickListener { memory = 0.0; toast("Memória limpa") }
        findViewById<Button>(R.id.btnMR).setOnClickListener { onInsert(formatNumberForInput(memory)) }
        findViewById<Button>(R.id.btnMPlus).setOnClickListener { onMemoryAdd() }
        findViewById<Button>(R.id.btnMMinus).setOnClickListener { onMemorySub() }

        findViewById<TextView>(R.id.btnSci).setOnClickListener { toggleSciPanel() }
        findViewById<TextView>(R.id.btnHistory).setOnClickListener { showHistory() }
        findViewById<TextView>(R.id.btnUpdate).setOnClickListener { checkForUpdates() }

        findViewById<TextView>(R.id.btnConv).setOnClickListener { startActivity(Intent(this, ConversorActivity::class.java)) }
        findViewById<Button>(R.id.btnQuad).setOnClickListener { showQuadDialog() }
        findViewById<Button>(R.id.btnMMC).setOnClickListener { showMMCDialog() }
        findViewById<Button>(R.id.btnMDC).setOnClickListener { showMDCDialog() }
        findViewById<Button>(R.id.btnR3).setOnClickListener { showR3Dialog() }

        tvPreview.setOnLongClickListener {
            copyResult()
            true
        }

        updateDisplay()
    }

    private fun vibrate() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(10, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(10)
            }
        } catch (_: Exception) {}
    }

    private fun toast(msg: String) {
        runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
    }

    private fun onDigit(d: String) {
        vibrate()
        if (justEvaluated) {
            expression.clear()
            justEvaluated = false
        }
        if (d == "." && currentNumber().contains(".")) return
        expression.append(d)
        updateDisplay()
    }

    private fun onOperator(op: String) {
        vibrate()
        if (justEvaluated) {
            justEvaluated = false
            expression.clear()
            expression.append(formatNumberForInput(result))
        }
        if (expression.isEmpty()) {
            if (op == "−") expression.append("−")
            return
        }
        if (isBinaryOp(expression.last())) {
            expression.setLength(expression.length - 1)
        }
        expression.append(op)
        updateDisplay()
    }

    private fun onPostfix(op: String) {
        vibrate()
        if (expression.isEmpty()) return
        if (justEvaluated) {
            expression.clear()
            expression.append(formatNumberForInput(result))
            justEvaluated = false
        }
        expression.append(op)
        updateDisplay()
    }

    private fun onInsert(text: String) {
        vibrate()
        if (justEvaluated) {
            expression.clear()
            justEvaluated = false
        }
        expression.append(text)
        updateDisplay()
    }

    private fun onAns() {
        vibrate()
        if (justEvaluated) {
            expression.clear()
            justEvaluated = false
        }
        expression.append(formatNumberForInput(lastAnswer))
        updateDisplay()
    }

    private fun onReciprocal() {
        vibrate()
        val num: Double
        if (justEvaluated) {
            num = result
        } else {
            val numStr = currentNumber()
            num = numStr.toDoubleOrNull() ?: return
        }
        if (num == 0.0) { toast("Divisão por zero"); return }
        val inv = 1.0 / num
        result = inv
        lastAnswer = inv
        expression.clear()
        expression.append(formatNumberForInput(inv))
        tvExpression.text = "1/(${formatNumber(num)}) ="
        tvPreview.text = formatNumber(inv)
        addToHistory("1/(${formatNumber(num)}) = ${formatNumber(inv)}")
        justEvaluated = true
    }

    private fun onRand() {
        vibrate()
        if (justEvaluated) {
            expression.clear()
            justEvaluated = false
        }
        expression.append(formatNumberForInput(Random.nextDouble()))
        updateDisplay()
    }

    private fun onToggleSign() {
        vibrate()
        if (justEvaluated) {
            result = -result
            lastAnswer = result
            expression.clear()
            expression.append(formatNumberForInput(result))
            tvPreview.text = formatNumber(result)
            return
        }
        val numStr = currentNumber()
        if (numStr.isEmpty()) return
        val num = numStr.toDoubleOrNull() ?: return
        val prefix = expression.substring(0, expression.length - numStr.length)
        expression.clear()
        expression.append(prefix)
        expression.append(formatNumberForInput(-num))
        updateDisplay()
    }

    private fun onMemoryAdd() {
        vibrate()
        val v = currentValue() ?: return
        memory += v
        toast("Memória: ${formatNumber(memory)}")
    }

    private fun onMemorySub() {
        vibrate()
        val v = currentValue() ?: return
        memory -= v
        toast("Memória: ${formatNumber(memory)}")
    }

    private fun currentValue(): Double? {
        if (justEvaluated) return result
        if (expression.isEmpty()) return null
        return CalcParser.evaluate(expression.toString())
    }

    private fun onPercent() {
        vibrate()
        if (justEvaluated) {
            val prev = result
            result = prev / 100.0
            lastAnswer = result
            expression.clear()
            expression.append(formatNumberForInput(result))
            tvExpression.text = "${formatNumber(prev)}% ="
            tvPreview.text = formatNumber(result)
            addToHistory("${formatNumber(prev)}% = ${formatNumber(result)}")
            return
        }
        val numStr = currentNumber()
        if (numStr.isEmpty()) return
        val num = numStr.toDoubleOrNull() ?: return
        val idx = lastOperatorIndex()
        if (idx >= 0) {
            val op = expression[idx]
            if (op == '+' || op == '−') {
                val beforeOp = expression.substring(0, idx)
                val first = CalcParser.evaluate(beforeOp)
                if (first != null) {
                    val computed = first * num / 100.0
                    expression.clear()
                    expression.append(beforeOp)
                    expression.append(op)
                    expression.append(formatNumberForInput(computed))
                    updateDisplay()
                    return
                }
            }
        }
        val pct = num / 100.0
        val prefix = expression.substring(0, expression.length - numStr.length)
        expression.clear()
        expression.append(prefix)
        expression.append(formatNumberForInput(pct))
        updateDisplay()
    }

    private fun onEquals() {
        vibrate()
        if (justEvaluated) {
            val op = lastOperation
            if (op != null) {
                val prev = result
                val newResult = applyBinary(prev, op.second, op.first)
                tvExpression.text = "${formatNumber(prev)}${op.first}${formatNumber(op.second)} ="
                tvPreview.text = formatNumber(newResult)
                addToHistory("${formatNumber(prev)}${op.first}${formatNumber(op.second)} = ${formatNumber(newResult)}")
                result = newResult
                lastAnswer = newResult
            }
            return
        }
        if (expression.isEmpty()) return
        val exprText = expression.toString()
        val value = CalcParser.evaluate(exprText) ?: return

        val lastOpIdx = findLastBinaryOp(exprText)
        if (lastOpIdx >= 0) {
            val op = exprText[lastOpIdx]
            val operand = exprText.substring(lastOpIdx + 1).toDoubleOrNull()
            if (operand != null && (op == '+' || op == '−' || op == '×' || op == '÷')) {
                lastOperation = Pair(op.toString(), operand)
            }
        }

        result = value
        lastAnswer = value
        tvExpression.text = "$exprText ="
        tvPreview.text = formatNumber(value)
        addToHistory("$exprText = ${formatNumber(value)}")
        justEvaluated = true
    }

    private fun findLastBinaryOp(expr: String): Int {
        var depth = 0
        for (i in expr.length - 1 downTo 0) {
            val c = expr[i]
            if (c == ')') depth++
            else if (c == '(') depth--
            else if (depth == 0 && isBinaryOp(c)) return i
        }
        return -1
    }

    private fun isBinaryOp(c: Char): Boolean = c == '+' || c == '−' || c == '×' || c == '÷' || c == '^'

    private fun applyBinary(a: Double, b: Double, op: String): Double = when (op) {
        "+" -> a + b
        "−" -> a - b
        "×" -> a * b
        "÷" -> if (b == 0.0) Double.NaN else a / b
        "^" -> Math.pow(a, b)
        else -> b
    }

    private fun onClear() {
        vibrate()
        expression.clear()
        result = 0.0
        justEvaluated = false
        lastOperation = null
        updateDisplay()
    }

    private fun onBackspace() {
        vibrate()
        if (justEvaluated) { onClear(); return }
        if (expression.isNotEmpty()) {
            expression.setLength(expression.length - 1)
            updateDisplay()
        }
    }

    private fun toggleSciPanel() {
        vibrate()
        sciPanel.visibility = if (sciPanel.visibility == GridLayout.VISIBLE) GridLayout.GONE else GridLayout.VISIBLE
    }

    private fun copyResult() {
        val text = tvPreview.text?.toString()
        if (text.isNullOrEmpty() || text == "erro") return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Resultado", text))
        toast("Resultado copiado")
    }

    private fun currentNumber(): String {
        val idx = lastOperatorIndex()
        if (idx < 0) return expression.toString()
        return expression.substring(idx + 1)
    }

    private fun lastOperatorIndex(): Int {
        var depth = 0
        for (i in expression.length - 1 downTo 0) {
            val c = expression[i]
            if (c == ')') depth++
            else if (c == '(') depth--
            else if (depth == 0 && (isBinaryOp(c))) return i
        }
        return -1
    }

    private fun updateDisplay() {
        if (justEvaluated) return
        tvExpression.text = expression.toString()
        if (expression.isEmpty()) {
            tvPreview.text = ""
            return
        }
        val v = CalcParser.evaluate(expression.toString())
        if (v != null && !v.isNaN()) {
            tvPreview.text = "= ${formatNumber(v)}"
        } else {
            tvPreview.text = ""
        }
    }

    private fun formatNumber(v: Double): String {
        if (v.isNaN()) return "erro"
        if (v.isInfinite()) return if (v > 0) "∞" else "−∞"
        val absV = abs(v)
        if (absV != 0.0 && (absV >= 1e12 || absV < 1e-6)) {
            return String.format(Locale.US, "%.6e", v)
        }
        val rounded = Math.round(v * 1e10) / 1e10
        return numberFormat.format(rounded)
    }

    private fun formatNumberForInput(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return "0"
        val s: String = if (abs(v) >= 1e15 || (abs(v) > 0 && abs(v) < 1e-10)) {
            val df = DecimalFormat("0.#################", DecimalFormatSymbols(Locale.US))
            df.format(v)
        } else if (v == floor(v)) {
            v.toLong().toString()
        } else {
            v.toString()
        }
        return s.replace("-", "−")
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
            toast("Sem histórico ainda.")
            return
        }
        val items: Array<CharSequence> = history.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Histórico (toque para reusar)")
            .setItems(items) { _, which ->
                val entry = history[which]
                val exprPart = entry.substringBefore(" = ")
                expression.clear()
                expression.append(exprPart)
                justEvaluated = false
                updateDisplay()
            }
            .setPositiveButton("Limpar") { _, _ ->
                history.clear()
                saveHistory()
                toast("Histórico limpo.")
            }
            .setNegativeButton("Fechar", null)
            .show()
    }

    private fun showQuadDialog() {
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(50, 30, 50, 30)
        }
        val etA = android.widget.EditText(this).apply { hint = "a" }
        val etB = android.widget.EditText(this).apply { hint = "b" }
        val etC = android.widget.EditText(this).apply { hint = "c" }
        layout.addView(etA)
        layout.addView(etB)
        layout.addView(etC)
        AlertDialog.Builder(this)
            .setTitle("ax² + bx + c = 0")
            .setView(layout)
            .setPositiveButton("Resolver") { _, _ ->
                val a = etA.text.toString().toDoubleOrNull()
                val b = etB.text.toString().toDoubleOrNull()
                val c = etC.text.toString().toDoubleOrNull()
                if (a == null || b == null || c == null || a == 0.0) {
                    toast("Preencha a, b, c (a diferente de 0)")
                    return@setPositiveButton
                }
                val delta = b * b - 4 * a * c
                val msg = when {
                    delta < 0 -> "Delta = ${formatNumber(delta)}\nSem raizes reais"
                    delta == 0.0 -> "Delta = 0\nx = ${formatNumber(-b / (2 * a))}"
                    else -> {
                        val sd = Math.sqrt(delta)
                        "Delta = ${formatNumber(delta)}\nx1 = ${formatNumber((-b + sd) / (2 * a))}\nx2 = ${formatNumber((-b - sd) / (2 * a))}"
                    }
                }
                AlertDialog.Builder(this).setTitle("Raizes").setMessage(msg).setPositiveButton("OK", null).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun showMMCDialog() {
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            setPadding(50, 30, 50, 30)
        }
        val et1 = android.widget.EditText(this).apply { hint = "n1" }
        val et2 = android.widget.EditText(this).apply { hint = "n2" }
        layout.addView(et1)
        layout.addView(et2)
        AlertDialog.Builder(this)
            .setTitle("MMC (minimo multiplo comum)")
            .setView(layout)
            .setPositiveButton("Calcular") { _, _ ->
                val a = et1.text.toString().toLongOrNull()
                val b = et2.text.toString().toLongOrNull()
                if (a == null || b == null || a <= 0 || b <= 0) {
                    toast("Digite dois positivos")
                    return@setPositiveButton
                }
                val mmc = a * b / gcd(a, b)
                AlertDialog.Builder(this).setTitle("MMC").setMessage("MMC($a, $b) = $mmc").setPositiveButton("OK", null).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun showMDCDialog() {
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            setPadding(50, 30, 50, 30)
        }
        val et1 = android.widget.EditText(this).apply { hint = "n1" }
        val et2 = android.widget.EditText(this).apply { hint = "n2" }
        layout.addView(et1)
        layout.addView(et2)
        AlertDialog.Builder(this)
            .setTitle("MDC (maximo divisor comum)")
            .setView(layout)
            .setPositiveButton("Calcular") { _, _ ->
                val a = et1.text.toString().toLongOrNull()
                val b = et2.text.toString().toLongOrNull()
                if (a == null || b == null || a <= 0 || b <= 0) {
                    toast("Digite dois positivos")
                    return@setPositiveButton
                }
                AlertDialog.Builder(this).setTitle("MDC").setMessage("MDC($a, $b) = ${gcd(a, b)}").setPositiveButton("OK", null).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun gcd(a: Long, b: Long): Long {
        var x = a
        var y = b
        while (y != 0L) {
            val t = x % y
            x = y
            y = t
        }
        return x
    }

    private fun showR3Dialog() {
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(50, 30, 50, 30)
        }
        val etA = android.widget.EditText(this).apply { hint = "a (ex: 2)" }
        val etB = android.widget.EditText(this).apply { hint = "b (ex: 4)" }
        val etC = android.widget.EditText(this).apply { hint = "c (ex: 10)" }
        layout.addView(etA)
        layout.addView(etB)
        layout.addView(etC)
        AlertDialog.Builder(this)
            .setTitle("Regra de 3: a/b = c/x")
            .setView(layout)
            .setPositiveButton("Calcular") { _, _ ->
                val a = etA.text.toString().toDoubleOrNull()
                val b = etB.text.toString().toDoubleOrNull()
                val c = etC.text.toString().toDoubleOrNull()
                if (a == null || b == null || c == null || a == 0.0) {
                    toast("Preencha a, b, c (a diferente de 0)")
                    return@setPositiveButton
                }
                val x = b * c / a
                AlertDialog.Builder(this).setTitle("x").setMessage("$a/$b = $c/x  =>  x = ${formatNumber(x)}").setPositiveButton("OK", null).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
    private fun checkForUpdates() {
        Thread {
            try {
                val apiUrl = "https://api.github.com/repos/Zambiasi1377/CalculadoraApp/releases/latest"
                val conn = URL(apiUrl).openConnection() as HttpURLConnection
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "CalculadoraApp/2.0")
                conn.connectTimeout = 15000
                conn.readTimeout = 15000

                if (conn.responseCode != 200) {
                    toast("Sem releases publicadas ainda.")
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
                    toast("Você já está na versão mais recente.")
                }
            } catch (e: Exception) {
                toast("Erro: ${e.javaClass.simpleName}: ${e.message}")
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
                    conn.setRequestProperty("User-Agent", "CalculadoraApp/2.0")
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
                toast("Falha no download: ${e.message}")
            }
        }.start()
    }

    private fun installApk(apkFile: File) {
        if (!packageManager.canRequestPackageInstalls()) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
            toast("Ative 'Instalar apps desconhecidos' e tente de novo.")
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

object CalcParser {
    private val functions = listOf("sin", "cos", "tan", "log", "ln")
    private val constants = mapOf("π" to Math.PI, "e" to Math.E)

    fun evaluate(expr: String): Double? {
        val tokens = tokenize(expr) ?: return null
        if (tokens.isEmpty()) return null
        return try {
            val parser = Parser(tokens)
            val v = parser.parse()
            if (parser.isAtEnd()) v else null
        } catch (e: Exception) {
            null
        }
    }

    private fun tokenize(expr: String): List<String>? {
        val tokens = mutableListOf<String>()
        var i = 0
        while (i < expr.length) {
            val c = expr[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    while (i < expr.length && (expr[i].isDigit() || expr[i] == '.')) i++
                    tokens.add(expr.substring(start, i))
                }
                c == '+' || c == '−' || c == '×' || c == '÷' || c == '^' || c == '(' || c == ')' -> {
                    tokens.add(c.toString())
                    i++
                }
                c == 'π' || c == 'e' -> {
                    tokens.add(c.toString())
                    i++
                }
                c == '!' || c == '²' -> {
                    tokens.add(c.toString())
                    i++
                }
                c == '√' -> {
                    tokens.add("√")
                    i++
                }
                else -> {
                    val fn = functions.find { expr.startsWith(it, i) }
                    if (fn != null) {
                        tokens.add(fn)
                        i += fn.length
                    } else {
                        return null
                    }
                }
            }
        }
        return tokens
    }

    private class Parser(val tokens: List<String>) {
        var pos = 0

        fun isAtEnd() = pos >= tokens.size
        fun peek(): String? = if (pos < tokens.size) tokens[pos] else null
        fun advance(): String = tokens[pos++]

        fun parse(): Double = parseExpr()

        fun parseExpr(): Double {
            var left = parseTerm()
            while (peek() == "+" || peek() == "−") {
                val op = advance()
                val right = parseTerm()
                left = if (op == "+") left + right else left - right
            }
            return left
        }

        fun parseTerm(): Double {
            var left = parseUnary()
            while (peek() == "×" || peek() == "÷") {
                val op = advance()
                val right = parseUnary()
                left = if (op == "×") left * right else if (right == 0.0) Double.NaN else left / right
            }
            return left
        }

        fun parseUnary(): Double {
            if (peek() == "−") {
                advance()
                return -parseUnary()
            }
            if (peek() == "+") {
                advance()
                return parseUnary()
            }
            return parsePower()
        }

        fun parsePower(): Double {
            val base = parsePostfix()
            if (peek() == "^") {
                advance()
                val exp = parseUnary()
                return Math.pow(base, exp)
            }
            return base
        }

        fun parsePostfix(): Double {
            var v = parsePrimary()
            while (peek() == "!" || peek() == "²") {
                val op = advance()
                v = if (op == "!") factorial(v) else v * v
            }
            return v
        }

        fun parsePrimary(): Double {
            val tok = peek() ?: throw IllegalStateException("EOF")
            if (tok == "(") {
                advance()
                val v = parseExpr()
                if (peek() == ")") advance()
                return v
            }
            if (tok in functions) {
                advance()
                val arg = parseFuncArg()
                return applyFunc(tok, arg)
            }
            if (tok == "√") {
                advance()
                val arg = parseFuncArg()
                return if (arg < 0) Double.NaN else Math.sqrt(arg)
            }
            if (tok in constants) {
                advance()
                return constants[tok]!!
            }
            advance()
            return tok.toDoubleOrNull() ?: Double.NaN
        }

        fun parseFuncArg(): Double {
            if (peek() == "(") {
                advance()
                val v = parseExpr()
                if (peek() == ")") advance()
                return v
            }
            return parsePower()
        }

        fun applyFunc(name: String, arg: Double): Double = when (name) {
            "sin" -> Math.sin(Math.toRadians(arg))
            "cos" -> Math.cos(Math.toRadians(arg))
            "tan" -> Math.tan(Math.toRadians(arg))
            "log" -> Math.log10(arg)
            "ln" -> Math.log(arg)
            else -> Double.NaN
        }

        fun factorial(n: Double): Double {
            if (n < 0 || n != floor(n)) return Double.NaN
            if (n > 170) return Double.POSITIVE_INFINITY
            var r = 1.0
            var i = 2
            while (i <= n.toInt()) {
                r *= i
                i++
            }
            return r
        }
    }
}
