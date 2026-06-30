package com.ibrahim.scientificcalculator



import kotlin.math.*

/** Thrown for domain/range errors (e.g. sqrt of a negative number, division by zero). */
class MathError(message: String) : Exception(message)

/** Thrown when the typed expression is malformed (mismatched brackets, dangling operator, etc.). */
class SyntaxError(message: String) : Exception(message)

private enum class TokType { NUM, PLUS, MINUS, MUL, DIV, POW, LPAREN, RPAREN, FACT, FUNC, CONST, NPR, NCR }

private data class Token(val type: TokType, val text: String, val value: Double = 0.0)

private val FUNCTION_NAMES = listOf(
    "asinh", "acosh", "atanh", // longest first so tokenizer matches greedily
    "asin", "acos", "atan",
    "sinh", "cosh", "tanh",
    "sin", "cos", "tan",
    "sqrt", "log", "ln"
)

/**
 * Evaluates a calculator expression typed by the user.
 * [isDegree] controls whether plain trig functions (sin/cos/tan and their inverses)
 * interpret/produce angles in degrees instead of radians. Hyperbolic functions are
 * never angle-based, so isDegree has no effect on them.
 */
class ExpressionEvaluator(private val isDegree: Boolean) {

    fun evaluate(raw: String): Double {
        val cleaned = raw
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")

        if (cleaned.isBlank()) throw SyntaxError("Empty expression")

        val tokens = tokenize(cleaned)
        if (tokens.isEmpty()) throw SyntaxError("Empty expression")

        val parser = Parser(tokens)
        val result = parser.parseAddSub()
        if (parser.pos != tokens.size) throw SyntaxError("Unexpected token")
        if (result.isNaN() || result.isInfinite()) throw MathError("Math Error")
        return result
    }

    // ---------------- Tokenizer ----------------

    private fun tokenize(s: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                    val text = s.substring(start, i)
                    tokens.add(Token(TokType.NUM, text, text.toDoubleOrNull()
                        ?: throw SyntaxError("Bad number: $text")))
                }
                c == '+' -> { tokens.add(Token(TokType.PLUS, "+")); i++ }
                c == '-' -> { tokens.add(Token(TokType.MINUS, "-")); i++ }
                c == '*' -> { tokens.add(Token(TokType.MUL, "*")); i++ }
                c == '/' -> { tokens.add(Token(TokType.DIV, "/")); i++ }
                c == '^' -> { tokens.add(Token(TokType.POW, "^")); i++ }
                c == '(' -> { tokens.add(Token(TokType.LPAREN, "(")); i++ }
                c == ')' -> { tokens.add(Token(TokType.RPAREN, ")")); i++ }
                c == '!' -> { tokens.add(Token(TokType.FACT, "!")); i++ }
                c == '√' -> { tokens.add(Token(TokType.FUNC, "sqrt")); i++ }
                c == 'π' -> { tokens.add(Token(TokType.CONST, "π", PI)); i++ }
                s.startsWith("nPr", i) -> { tokens.add(Token(TokType.NPR, "nPr")); i += 3 }
                s.startsWith("nCr", i) -> { tokens.add(Token(TokType.NCR, "nCr")); i += 3 }
                c == 'e' -> { tokens.add(Token(TokType.CONST, "e", E)); i++ }
                c.isLetter() -> {
                    val match = FUNCTION_NAMES.firstOrNull { s.startsWith(it, i) }
                        ?: throw SyntaxError("Unknown symbol at position $i")
                    tokens.add(Token(TokType.FUNC, match))
                    i += match.length
                }
                else -> throw SyntaxError("Unexpected character: $c")
            }
        }
        return tokens
    }

    // ---------------- Recursive-descent parser ----------------
    // Precedence (low to high): + - | * / (incl. implicit) | nPr nCr | unary - | ^ | ! postfix | primary
    // Note: unary minus binds LOOSER than '^', so -2^2 = -(2^2) = -4, matching standard
    // calculator/math convention (NOT (-2)^2 = 4). Exponents may still carry their own sign, e.g. 2^-3.

    private inner class Parser(val tokens: List<Token>) {
        var pos = 0

        private fun peek(): Token? = if (pos < tokens.size) tokens[pos] else null
        private fun advance(): Token = tokens[pos++]

        private fun startsFactor(t: Token?): Boolean =
            t != null && (t.type == TokType.NUM || t.type == TokType.CONST ||
                    t.type == TokType.LPAREN || t.type == TokType.FUNC)

        fun parseAddSub(): Double {
            var left = parseMulDiv()
            while (true) {
                val t = peek() ?: break
                when (t.type) {
                    TokType.PLUS -> { advance(); left += parseMulDiv() }
                    TokType.MINUS -> { advance(); left -= parseMulDiv() }
                    else -> return left
                }
            }
            return left
        }

        private fun parseMulDiv(): Double {
            var left = parseCombinatoric()
            while (true) {
                val t = peek()
                when {
                    t == null -> return left
                    t.type == TokType.MUL -> { advance(); left *= parseCombinatoric() }
                    t.type == TokType.DIV -> {
                        advance()
                        val divisor = parseCombinatoric()
                        if (divisor == 0.0) throw MathError("Math Error")
                        left /= divisor
                    }
                    startsFactor(t) -> left *= parseCombinatoric() // implicit multiplication, e.g. 2π or 3(4+5)
                    else -> return left
                }
            }
        }

        private fun parseCombinatoric(): Double {
            var left = parseUnary()
            while (true) {
                val t = peek() ?: return left
                when (t.type) {
                    TokType.NPR -> { advance(); left = nPr(left, parseUnary()) }
                    TokType.NCR -> { advance(); left = nCr(left, parseUnary()) }
                    else -> return left
                }
            }
        }

        private fun parseUnary(): Double {
            val t = peek()
            if (t != null && t.type == TokType.MINUS) { advance(); return -parsePower() }
            if (t != null && t.type == TokType.PLUS) { advance(); return parseUnary() }
            return parsePower()
        }

        private fun parsePower(): Double {
            val base = parsePostfix()
            val t = peek()
            if (t != null && t.type == TokType.POW) {
                advance()
                val exponent = parseUnary() // right-associative, sign-aware exponent
                val result = base.pow(exponent)
                if (result.isNaN()) throw MathError("Math Error")
                return result
            }
            return base
        }

        private fun parsePostfix(): Double {
            var v = parsePrimary()
            while (true) {
                val t = peek()
                if (t != null && t.type == TokType.FACT) { advance(); v = factorial(v) } else return v
            }
        }

        private fun parsePrimary(): Double {
            val t = peek() ?: throw SyntaxError("Unexpected end of expression")
            return when (t.type) {
                TokType.NUM -> { advance(); t.value }
                TokType.CONST -> { advance(); t.value }
                TokType.LPAREN -> {
                    advance()
                    val v = parseAddSub()
                    val close = peek()
                    if (close == null || close.type != TokType.RPAREN) throw SyntaxError("Missing closing bracket")
                    advance()
                    v
                }
                TokType.FUNC -> {
                    advance()
                    val open = peek()
                    if (open == null || open.type != TokType.LPAREN) throw SyntaxError("Expected '(' after ${t.text}")
                    advance()
                    val arg = parseAddSub()
                    val close = peek()
                    if (close == null || close.type != TokType.RPAREN) throw SyntaxError("Missing closing bracket")
                    advance()
                    applyFunction(t.text, arg)
                }
                else -> throw SyntaxError("Unexpected token '${t.text}'")
            }
        }
    }

    // ---------------- Math functions ----------------

    private fun toRad(x: Double): Double = if (isDegree) Math.toRadians(x) else x
    private fun fromRad(x: Double): Double = if (isDegree) Math.toDegrees(x) else x

    private fun applyFunction(name: String, x: Double): Double {
        val result = when (name) {
            "sin" -> guardTrig(sin(toRad(x)))
            "cos" -> guardTrig(cos(toRad(x)))
            "tan" -> guardTrig(tan(toRad(x)))
            "asin" -> { if (x < -1.0 || x > 1.0) throw MathError("Math Error"); fromRad(asin(x)) }
            "acos" -> { if (x < -1.0 || x > 1.0) throw MathError("Math Error"); fromRad(acos(x)) }
            "atan" -> fromRad(atan(x))
            "sinh" -> sinh(x)
            "cosh" -> cosh(x)
            "tanh" -> tanh(x)
            "asinh" -> asinh(x) // ln(x + sqrt(x^2+1)), defined for all real x
            "acosh" -> { if (x < 1.0) throw MathError("Math Error"); acosh(x) }
            "atanh" -> { if (x <= -1.0 || x >= 1.0) throw MathError("Math Error"); atanh(x) }
            "sqrt" -> { if (x < 0.0) throw MathError("Math Error"); sqrt(x) }
            "ln" -> { if (x <= 0.0) throw MathError("Math Error"); ln(x) }
            "log" -> { if (x <= 0.0) throw MathError("Math Error"); log10(x) }
            else -> throw SyntaxError("Unknown function $name")
        }
        if (result.isNaN() || result.isInfinite()) throw MathError("Math Error")
        return result
    }

    /** Guards against the asymptote case (e.g. tan(90 degrees)) where floating point
     *  rounding produces a huge finite number instead of true infinity. */
    private fun guardTrig(v: Double): Double {
        if (abs(v) > 1e14) throw MathError("Math Error")
        return v
    }

    private fun factorial(x: Double): Double {
        if (x < 0.0 || abs(x - round(x)) > 1e-9) throw MathError("Math Error")
        val n = round(x).toInt()
        if (n > 170) throw MathError("Math Error") // 171! overflows Double
        var result = 1.0
        for (k in 2..n) result *= k
        return result
    }

    private fun nPr(n: Double, r: Double): Double {
        validateCombinatoric(n, r)
        val nn = round(n).toInt(); val rr = round(r).toInt()
        var result = 1.0
        for (k in 0 until rr) result *= (nn - k)
        return result
    }

    private fun nCr(n: Double, r: Double): Double {
        validateCombinatoric(n, r)
        val nn = round(n).toInt(); val rr = round(r).toInt()
        var result = 1.0
        for (k in 1..rr) result = result * (nn - rr + k) / k
        return result
    }

    private fun validateCombinatoric(n: Double, r: Double) {
        if (n < 0.0 || r < 0.0 || r > n ||
            abs(n - round(n)) > 1e-9 || abs(r - round(r)) > 1e-9) {
            throw MathError("Math Error")
        }
        if (n > 1e6) throw MathError("Math Error")
    }
}