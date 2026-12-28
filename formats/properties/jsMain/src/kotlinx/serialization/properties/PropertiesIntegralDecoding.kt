/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */

package kotlinx.serialization.properties

private const val MAX_SAFE_INTEGER: Double = 9007199254740991.0 // 2^53 - 1

internal actual fun decodeByteValue(tag: String, value: Any): Byte =
    decodeIntegralValue<Byte>(tag, value, Byte.MIN_VALUE.toDouble(), Byte.MAX_VALUE.toDouble(), "Byte").toInt().toByte()

internal actual fun decodeShortValue(tag: String, value: Any): Short =
    decodeIntegralValue<Short>(tag, value, Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble(), "Short").toInt().toShort()

internal actual fun decodeIntValue(tag: String, value: Any): Int =
    decodeIntegralValue<Int>(tag, value, Int.MIN_VALUE.toDouble(), Int.MAX_VALUE.toDouble(), "Int").toInt()

internal actual fun decodeLongValue(tag: String, value: Any): Long {
    if (value is Long) return value

    // Kotlin/JS represents Byte, Short, Int, Float and Double as the same JavaScript Number,
    // so all of them satisfy both `is Float` and `is Double`. Long has a distinct representation.
    val isFloat = value is Float
    val isDouble = value is Double
    if (isFloat && isDouble) {
        val number = (value as Number).toDouble()
        if (number.isFinite() && number % 1.0 == 0.0 && number in -MAX_SAFE_INTEGER..MAX_SAFE_INTEGER) {
            return number.toLong()
        }
    }

    throw invalidIntegralValue(tag, value, "Long")
}

private inline fun <reified T : Number> decodeIntegralValue(
    tag: String,
    value: Any,
    min: Double,
    max: Double,
    type: String
): Double {
    val number = (value as? T)?.toDouble() ?: throw invalidIntegralValue(tag, value, type)
    if (!number.isFinite() || number % 1.0 != 0.0 || number !in min..max) {
        throw invalidIntegralValue(tag, value, type)
    }
    return number
}
