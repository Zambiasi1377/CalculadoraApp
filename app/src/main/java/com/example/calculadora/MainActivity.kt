package com.example.calculadora

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.EditText

class MainActivity : Activity() {

    private lateinit var display: EditText
    private val buffer = StringBuilder()
    private var firstOperand = 0.0
    private var pendingOp = ""
    private var resetOnNextDigit = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        display = findViewById(R.id.display)

        val digitMap = mapOf(
            R.id.btn0 to "0", R.id.btn1 to "1", R.id.btn2 to "2", R.id.btn3 to "3",
            R.id.btn4 to "4", R.id.btn5 to "5", R.id.btn6 to "6", R.id.btn7 to "7",
            R.id.btn8 to "8", R.id.btn9 to "9", R.id.btnDot to "."
        )
        for ((id, digit) in digitMap) {
            findViewById<Button>(id).setOnClickListener { appendDigit(digit) }
        }

        findViewById<Button>(R.id.btnAdd).setOnClickListener { setOp("+") }
        findViewById<Button>(R.id.btnSub).setOnClickListener { setOp("-") }
        findViewById<Button>(R.id.btnMul).setOnClickListener { setOp("*") }
        findViewById<Button>(R.id.btnDiv).setOnClickListener { setOp("/") }
        findViewById<Button>(R.id.btnEq).setOnClickListener  { compute() }
        findViewById<Button>(R.id.btnC).setOnClickListener   { clearAll() }
    }

    private fun appendDigit(d: String) {
        if (resetOnNextDigit) {
            buffer.clear()
            resetOnNextDigit = false
        }
        if (d == "." && buffer.contains(".")) return
        buffer.append(d)
        display.setText(buffer.toString())
    }

    private fun setOp(op: String) {
        val current = buffer.toString().toDoubleOrNull() ?: return
        firstOperand = current
        pendingOp = op
        resetOnNextDigit = true
    }

    private fun compute() {
        val second = buffer.toString().toDoubleOrNull() ?: return
        if (pendingOp.isEmpty()) return
        val result = when (pendingOp) {
            "+" -> firstOperand + second
            "-" -> firstOperand - second
            "*" -> firstOperand * second
            "/" -> if (second == 0.0) Double.NaN else firstOperand / second
            else -> return
        }
        buffer.clear()
        buffer.append(formatResult(result))
        display.setText(buffer.toString())
        pendingOp = ""
        resetOnNextDigit = true
    }

    private fun formatResult(v: Double): String {
        if (v.isNaN()) return "erro"
        val asLong = v.toLong().toDouble()
        return if (v == asLong) v.toLong().toString() else v.toString()
    }

    private fun clearAll() {
        buffer.clear()
        firstOperand = 0.0
        pendingOp = ""
        resetOnNextDigit = false
        display.setText("")
    }
}
