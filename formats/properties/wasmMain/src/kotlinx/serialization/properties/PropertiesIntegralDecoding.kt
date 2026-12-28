/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */

package kotlinx.serialization.properties

internal actual fun decodeByteValue(tag: String, value: Any): Byte =
    value as? Byte ?: throw invalidIntegralValue(tag, value, "Byte")

internal actual fun decodeShortValue(tag: String, value: Any): Short =
    value as? Short ?: throw invalidIntegralValue(tag, value, "Short")

internal actual fun decodeIntValue(tag: String, value: Any): Int =
    value as? Int ?: throw invalidIntegralValue(tag, value, "Int")

internal actual fun decodeLongValue(tag: String, value: Any): Long =
    value as? Long ?: throw invalidIntegralValue(tag, value, "Long")
