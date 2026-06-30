package com.ibrahim.scientificcalculator


import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.text.DecimalFormat

class MainActivity : AppCompatActivity() {

    private lateinit var tvHistory: TextView
    private lateinit var tvDisplay: TextView

    private var expression = StringBuilder()
    private var isDegreeMode = true
    private var isInverseMode = false
    private var lastAnswer = 0.0
    private var resultShowing = false // true right after '=' until the user types again

    // Buttons whose *label* changes between normal <-> inverse mode
    private lateinit var btnSin: Button
    private lateinit var btnCos: Button
    private lateinit var btnTan: Button
    private lateinit var btnSinh: Button
    private lateinit var btnCosh: Button
    private lateinit var btnTanh: Button
    private lateinit var btnSqrt: Button
    private lateinit var btnDegRad: Button
    private lateinit var tabRad: TextView
    private lateinit var tabInv: TextView

    private val decimalFormat = DecimalFormat("0.##########")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvHistory = findViewById(R.id.tvHistory)
        tvDisplay = findViewById(R.id.tvDisplay)
        btnSin = findViewById(R.id.btnSin)
        btnCos = findViewById(R.id.btnCos)
        btnTan = findViewById(R.id.btnTan)
        btnSinh = findViewById(R.id.btnSinh)
        btnCosh = findViewById(R.id.btnCosh)
        btnTanh = findViewById(R.id.btnTanh)
        btnSqrt = findViewById(R.id.btnSqrt)
        btnDegRad = findViewById(R.id.btnDegRad)
        tabRad = findViewById(R.id.tabRad)
        tabInv = findViewById(R.id.tabInv)

        setupDigitAndSymbolButtons()
        setupFunctionButtons()
        setupControlButtons()
        updateDisplay()
    }

    // ---------------- Button wiring ----------------

    private fun setupDigitAndSymbolButtons() {
        val digitIds = mapOf(
            R.id.btn0 to "0", R.id.btn1 to "1", R.id.btn2 to "2", R.id.btn3 to "3",
            R.id.btn4 to "4", R.id.btn5 to "5", R.id.btn6 to "6", R.id.btn7 to "7",
            R.id.btn8 to "8", R.id.btn9 to "9", R.id.btnDot to "."
        )
        for ((id, text) in digitIds) {
            findViewById<Button>(id).setOnClickListener { appendToExpression(text) }
        }

        val opIds = mapOf(
            R.id.btnPlus to "+", R.id.btnMinus to "−",
            R.id.btnMultiply to "×", R.id.btnDivide to "÷",
            R.id.btnOpenParen to "(", R.id.btnCloseParen to ")"
        )
        for ((id, text) in opIds) {
            findViewById<Button>(id).setOnClickListener { appendToExpression(text) }
        }

        findViewById<Button>(R.id.btnPi).setOnClickListener { appendToExpression("π") }
        findViewById<Button>(R.id.btnE).setOnClickListener { appendToExpression("e") }
        findViewById<Button>(R.id.btnFactorial).setOnClickListener { appendToExpression("!") }
        findViewById<Button>(R.id.btnNPr).setOnClickListener { appendToExpression("nPr") }
        findViewById<Button>(R.id.btnNCr).setOnClickListener { appendToExpression("nCr") }
        findViewById<Button>(R.id.btnAns).setOnClickListener {
            appendToExpression(formatNumber(lastAnswer))
        }
    }

    private fun setupFunctionButtons() {
        btnSin.setOnClickListener { insertFunction(if (isInverseMode) "asin" else "sin") }
        btnCos.setOnClickListener { insertFunction(if (isInverseMode) "acos" else "cos") }
        btnTan.setOnClickListener { insertFunction(if (isInverseMode) "atan" else "tan") }
        btnSinh.setOnClickListener { insertFunction(if (isInverseMode) "asinh" else "sinh") }
        btnCosh.setOnClickListener { insertFunction(if (isInverseMode) "acosh" else "cosh") }
        btnTanh.setOnClickListener { insertFunction(if (isInverseMode) "atanh" else "tanh") }
        btnSqrt.setOnClickListener {
            if (isInverseMode) appendToExpression("^2") else insertFunction("√")
        }
    }

    private fun setupControlButtons() {
        findViewById<Button>(R.id.btnAC).setOnClickListener {
            expression.clear()
            tvHistory.text = ""
            resultShowing = false
            updateDisplay()
        }
        findViewById<Button>(R.id.btnBackspace).setOnClickListener { backspace() }
        findViewById<Button>(R.id.btnEquals).setOnClickListener { evaluateExpression() }

        findViewById<Button>(R.id.btnShift).setOnClickListener { toggleInverseMode() }
        tabInv.setOnClickListener { toggleInverseMode() }

        btnDegRad.setOnClickListener { toggleDegreeMode() }
        tabRad.setOnClickListener { toggleDegreeMode() }
    }

    // ---------------- Core behaviour ----------------

    private fun appendToExpression(text: String) {
        if (resultShowing) {
            // Start fresh after a result, unless the next input is an operator that should
            // continue from the answer (e.g. pressing '+' right after '=').
            val continuesFromAnswer = text.length == 1 && text[0] in "+−×÷^"
            if (!continuesFromAnswer) expression.clear()
            resultShowing = false
        }
        expression.append(text)
        updateDisplay()
    }

    private fun insertFunction(funcName: String) {
        if (resultShowing) { expression.clear(); resultShowing = false }
        expression.append(funcName).append("(")
        updateDisplay()
    }

    private fun backspace() {
        if (resultShowing) {
            expression.clear()
            resultShowing = false
            updateDisplay()
            return
        }
        if (expression.isEmpty()) return

        // Remove a whole trailing function token (e.g. "sin(") in one tap, not just '('.
        val multiCharTokens = listOf(
            "asinh(", "acosh(", "atanh(", "asin(", "acos(", "atan(",
            "sinh(", "cosh(", "tanh(", "sin(", "cos(", "tan(", "sqrt(", "log(", "ln(",
            "nPr", "nCr"
        )
        val current = expression.toString()
        val matched = multiCharTokens.firstOrNull { current.endsWith(it) }
        if (matched != null) {
            expression.setLength(expression.length - matched.length)
        } else {
            expression.setLength(expression.length - 1)
        }
        updateDisplay()
    }

    private fun toggleInverseMode() {
        isInverseMode = !isInverseMode
        tabInv.isSelected = isInverseMode
        btnSin.text = if (isInverseMode) "sin⁻¹" else "sin"
        btnCos.text = if (isInverseMode) "cos⁻¹" else "cos"
        btnTan.text = if (isInverseMode) "tan⁻¹" else "tan"
        btnSinh.text = if (isInverseMode) "sinh⁻¹" else "sinh"
        btnCosh.text = if (isInverseMode) "cosh⁻¹" else "cosh"
        btnTanh.text = if (isInverseMode) "tanh⁻¹" else "tanh"
        btnSqrt.text = if (isInverseMode) "x²" else "√"
    }

    private fun toggleDegreeMode() {
        isDegreeMode = !isDegreeMode
        btnDegRad.text = if (isDegreeMode) "Deg/Rad" else "Rad/Deg"
        tabRad.text = if (isDegreeMode) "RAD" else "DEG"
    }

    private fun evaluateExpression() {
        val exprText = expression.toString()
        if (exprText.isBlank()) return
        try {
            val evaluator = ExpressionEvaluator(isDegreeMode)
            val result = evaluator.evaluate(exprText)
            tvHistory.text = "$exprText ="
            val formatted = formatNumber(result)
            tvDisplay.text = formatted
            lastAnswer = result
            expression = StringBuilder(formatted)
            resultShowing = true
        } catch (e: MathError) {
            showError("Math Error")
        } catch (e: SyntaxError) {
            showError("Syntax Error")
        } catch (e: Exception) {
            showError("Error")
        }
    }

    private fun showError(message: String) {
        tvHistory.text = "$expression ="
        tvDisplay.text = message
        expression.clear()
        resultShowing = true
    }

    private fun updateDisplay() {
        tvDisplay.text = if (expression.isEmpty()) "0" else expression.toString()
    }

    private fun formatNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "Math Error"
        return decimalFormat.format(value)
    }
}