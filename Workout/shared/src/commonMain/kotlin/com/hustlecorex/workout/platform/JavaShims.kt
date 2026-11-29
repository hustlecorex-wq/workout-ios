package com.hustlecorex.workout.platform

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.time.Clock

/**
 * THE FEW java.lang AND java.util CALLS THE ANDROID CODE MAKES, in common Kotlin.
 *
 * Same names and the same behaviour, so the domain and UI files stay line-for-line
 * with the Android app: a file brought over from Android needs an import line, not
 * a rewrite. A same-named import beats Kotlin's default java.lang import on the
 * desktop JVM, so these are what run there too, not the JDK's.
 */
object System {
    fun currentTimeMillis(): Long = Clock.System.now().toEpochMilliseconds()
}

/**
 * java.lang.Math's subset. round() is Java's: half up (toward positive infinity), and
 * it returns a Long for a Double and an Int for a Float, exactly as the JDK does.
 * kotlin.math.round would round half to EVEN, which is a different number at x.5.
 */
object Math {
    fun floor(x: Double): Double = kotlin.math.floor(x)
    fun ceil(x: Double): Double = kotlin.math.ceil(x)
    fun round(x: Double): Long = if (x.isNaN()) 0L else x.roundToLong()
    fun round(x: Float): Int = if (x.isNaN()) 0 else x.roundToInt()
    fun abs(x: Double): Double = kotlin.math.abs(x)
    fun abs(x: Int): Int = kotlin.math.abs(x)
    fun abs(x: Long): Long = kotlin.math.abs(x)
    fun max(a: Double, b: Double): Double = kotlin.math.max(a, b)
    fun max(a: Int, b: Int): Int = kotlin.math.max(a, b)
    fun min(a: Double, b: Double): Double = kotlin.math.min(a, b)
    fun min(a: Int, b: Int): Int = kotlin.math.min(a, b)
    fun sqrt(x: Double): Double = kotlin.math.sqrt(x)
    fun pow(a: Double, b: Double): Double = a.pow(b)
}

/** The JVM's UUID.randomUUID().toString(), for ids. */
object UUID {
    fun randomUUID(): RandomId = RandomId(kotlin.uuid.Uuid.random().toString())

    class RandomId(private val text: String) {
        override fun toString(): String = text
    }
}

/**
 * A printf for the five shapes this app formats: %d, %s, %f with a precision, a
 * width, and the '-' and '0' flags ("%04d-%02d", "%.1f", "%-36s", "%d:%02d").
 * Locale-free on purpose: digits are always ASCII and the point is always '.',
 * which is what every Android call site asked for with Locale.US.
 *
 * %.Nf rounds HALF_UP on the shortest decimal form of the double, which is what
 * java.util.Formatter does, so "%.1f" of 0.25 is "0.3" on every platform.
 */
fun String.format(vararg args: Any?): String {
    val out = StringBuilder()
    var argIndex = 0
    var i = 0
    val spec = Regex("%([-0,+ ]*)(\\d+)?(?:\\.(\\d+))?([dsfx%n])")
    while (i < length) {
        val c = this[i]
        if (c != '%') {
            out.append(c); i++; continue
        }
        val m = spec.matchAt(this, i) ?: throw IllegalArgumentException("Unsupported format at $i in \"$this\"")
        val flags = m.groupValues[1]
        val width = m.groupValues[2].toIntOrNull() ?: 0
        val precision = m.groupValues[3].toIntOrNull()
        val conv = m.groupValues[4][0]
        i = m.range.last + 1
        if (conv == '%') { out.append('%'); continue }
        if (conv == 'n') { out.append('\n'); continue }
        val arg = args.getOrNull(argIndex++)
        val body = when (conv) {
            'd' -> {
                val n = when (arg) {
                    is Number -> arg.toLong()
                    else -> throw IllegalArgumentException("%d needs a number, got $arg")
                }
                val digits = kotlin.math.abs(n).toString().let { if (n == Long.MIN_VALUE) it.removePrefix("-") else it }
                val grouped = if (',' in flags) group(digits) else digits
                val sign = if (n < 0) "-" else if ('+' in flags) "+" else ""
                sign + grouped
            }
            'x' -> (arg as Number).toLong().toString(16)
            'f' -> {
                val d = when (arg) {
                    is Number -> arg.toDouble()
                    else -> throw IllegalArgumentException("%f needs a number, got $arg")
                }
                val s = fixed(d, precision ?: 6)
                if ('+' in flags && !s.startsWith("-")) "+$s" else s
            }
            else -> {
                val s = arg.toString()
                if (precision != null && s.length > precision) s.substring(0, precision) else s
            }
        }
        out.append(pad(body, width, flags, numeric = conv != 's'))
    }
    return out.toString()
}

private fun group(digits: String): String {
    val sb = StringBuilder()
    digits.forEachIndexed { idx, ch ->
        if (idx > 0 && (digits.length - idx) % 3 == 0) sb.append(',')
        sb.append(ch)
    }
    return sb.toString()
}

private fun pad(body: String, width: Int, flags: String, numeric: Boolean): String {
    if (body.length >= width) return body
    val fill = width - body.length
    return when {
        '-' in flags -> body + " ".repeat(fill)
        '0' in flags && numeric -> {
            val sign = if (body.startsWith("-") || body.startsWith("+")) body.substring(0, 1) else ""
            sign + "0".repeat(fill) + body.substring(sign.length)
        }
        else -> " ".repeat(fill) + body
    }
}

/** Fixed-point with HALF_UP rounding on the shortest decimal representation. */
internal fun fixed(x: Double, precision: Int): String {
    if (x.isNaN()) return "NaN"
    if (x.isInfinite()) return if (x > 0) "Infinity" else "-Infinity"
    val negative = x < 0 || (x == 0.0 && 1.0 / x < 0)
    val repr = kotlin.math.abs(x).toString()
    // repr is "123.45", "1.0E-5" or "1.2345E10": split into digits and a point position.
    val ePos = repr.indexOfFirst { it == 'E' || it == 'e' }
    val mantissa = if (ePos >= 0) repr.substring(0, ePos) else repr
    val exp = if (ePos >= 0) repr.substring(ePos + 1).toInt() else 0
    val dot = mantissa.indexOf('.')
    val intPart = if (dot >= 0) mantissa.substring(0, dot) else mantissa
    val fracPart = if (dot >= 0) mantissa.substring(dot + 1) else ""
    var digits = intPart + fracPart
    var point = intPart.length + exp
    // Leading zeros carry no value.
    val lead = digits.indexOfFirst { it != '0' }
    if (lead < 0) {
        digits = "0"; point = 1
    } else if (lead > 0) {
        digits = digits.substring(lead); point -= lead
    }
    // Put the digits on a grid long enough to hold the integer part and the precision.
    if (point < 0) {
        digits = "0".repeat(-point) + digits; point = 0
    }
    val keep = point + precision
    val buf = digits.padEnd(keep + 1, '0').toCharArray()
    var kept = buf.concatToString(0, keep)
    if (buf[keep] >= '5') kept = incrementDecimal(kept)
    // A carry can add one digit to the integer part ("9.96" -> "10.0").
    val intLen = point + (kept.length - keep)
    val intDigits = kept.substring(0, intLen).trimStart('0').ifEmpty { "0" }
    val fracDigits = kept.substring(intLen)
    val body = if (precision > 0) "$intDigits.$fracDigits" else intDigits
    return if (negative) "-$body" else body
}

private fun incrementDecimal(s: String): String {
    if (s.isEmpty()) return "1"
    val chars = s.toCharArray()
    var i = chars.size - 1
    while (i >= 0) {
        if (chars[i] == '9') {
            chars[i] = '0'; i--
        } else {
            chars[i] = chars[i] + 1
            return chars.concatToString()
        }
    }
    return "1" + chars.concatToString()
}
