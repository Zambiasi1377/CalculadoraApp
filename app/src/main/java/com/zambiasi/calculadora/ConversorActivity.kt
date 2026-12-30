package com.zambiasi.calculadora

import android.app.Activity
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView

class ConversorActivity : Activity() {

    private lateinit var spinnerCat: Spinner
    private lateinit var spinnerFrom: Spinner
    private lateinit var spinnerTo: Spinner
    private lateinit var etValue: EditText
    private lateinit var tvResult: TextView

    private val categories = listOf("Comprimento", "Massa", "Temperatura", "Velocidade")

    private val unitsByCategory: Map<String, List<String>> = mapOf(
        "Comprimento" to listOf("mm", "cm", "m", "km", "pol", "ft", "mi"),
        "Massa" to listOf("mg", "g", "kg", "t", "oz", "lb"),
        "Temperatura" to listOf("C", "F", "K"),
        "Velocidade" to listOf("m/s", "km/h", "mph", "kn")
    )

    private val factors: Map<String, Double> = mapOf(
        "mm" to 0.001, "cm" to 0.01, "m" to 1.0, "km" to 1000.0,
        "pol" to 0.0254, "ft" to 0.3048, "mi" to 1609.344,
        "mg" to 1e-6, "g" to 0.001, "kg" to 1.0, "t" to 1000.0,
        "oz" to 0.0283495, "lb" to 0.453592,
        "m/s" to 1.0, "km/h" to 0.277778, "mph" to 0.44704, "kn" to 0.514444
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_conversor)

        spinnerCat = findViewById(R.id.spinnerCat)
        spinnerFrom = findViewById(R.id.spinnerFrom)
        spinnerTo = findViewById(R.id.spinnerTo)
        etValue = findViewById(R.id.etValue)
        tvResult = findViewById(R.id.tvResult)

        spinnerCat.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, categories).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

        spinnerCat.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val cat = categories[pos]
                val units = unitsByCategory[cat] ?: emptyList()
                spinnerFrom.adapter = ArrayAdapter(this@ConversorActivity, android.R.layout.simple_spinner_item, units).apply {
                    setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                }
                spinnerTo.adapter = ArrayAdapter(this@ConversorActivity, android.R.layout.simple_spinner_item, units).apply {
                    setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                }
                if (units.size > 1) spinnerTo.setSelection(1)
                updateConversion()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val listener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                updateConversion()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        spinnerFrom.onItemSelectedListener = listener
        spinnerTo.onItemSelectedListener = listener

        etValue.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { updateConversion() }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    private fun updateConversion() {
        val cat = categories[spinnerCat.selectedItemPosition]
        val from = spinnerFrom.selectedItem?.toString() ?: return
        val to = spinnerTo.selectedItem?.toString() ?: return
        val input = etValue.text.toString().replace(",", ".").toDoubleOrNull()
        if (input == null) {
            tvResult.text = "—"
            return
        }

        val converted = if (cat == "Temperatura") {
            convertTemp(input, from, to)
        } else {
            val f1 = factors[from] ?: return
            val f2 = factors[to] ?: return
            input * f1 / f2
        }

        if (converted.isNaN() || converted.isInfinite()) {
            tvResult.text = "—"
        } else {
            tvResult.text = formatResult(converted)
        }
    }

    private fun convertTemp(v: Double, from: String, to: String): Double {
        val celsius = when (from) {
            "C" -> v
            "F" -> (v - 32.0) * 5.0 / 9.0
            "K" -> v - 273.15
            else -> return Double.NaN
        }
        return when (to) {
            "C" -> celsius
            "F" -> celsius * 9.0 / 5.0 + 32.0
            "K" -> celsius + 273.15
            else -> Double.NaN
        }
    }

    private fun formatResult(v: Double): String {
        val absV = kotlin.math.abs(v)
        if (absV != 0.0 && (absV >= 1e12 || absV < 1e-6)) {
            return String.format(java.util.Locale.US, "%.6e", v)
        }
        val rounded = Math.round(v * 1e8) / 1e8
        if (rounded == kotlin.math.floor(rounded)) {
            return rounded.toLong().toString()
        }
        return rounded.toString()
    }
}
