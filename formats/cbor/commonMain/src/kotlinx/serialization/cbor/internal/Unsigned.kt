/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */
@file:OptIn(ExperimentalUnsignedTypes::class)

package kotlinx.serialization.cbor.internal

import kotlinx.serialization.cbor.*
import kotlinx.serialization.encoding.*

/**
 * Decodes the unsigned types [UByte], [UShort], [UInt] and [ULong], which decode through
 * [Decoder.decodeInline] and the signed primitive of the same width.
 *
 * An unsigned integer (major type 0) must lie within the unsigned type's range. For compatibility with documents
 * written by earlier versions, which encoded unsigned values through their signed counterparts, a negative integer
 * within the signed type's range is accepted as well and reinterpreted, as before.
 * The signed types themselves accept their signed range only (see [CborReader]).
 */
internal class UnsignedNumberDecoder(private val delegate: CborReader) : Decoder by delegate {

    override fun decodeByte(): Byte =
        nextWithinRange(Byte.MIN_VALUE.toLong(), UByte.MAX_VALUE.toULong(), "Byte").toByte()

    override fun decodeShort(): Short =
        nextWithinRange(Short.MIN_VALUE.toLong(), UShort.MAX_VALUE.toULong(), "Short").toShort()

    override fun decodeInt(): Int =
        nextWithinRange(Int.MIN_VALUE.toLong(), UInt.MAX_VALUE.toULong(), "Int").toInt()

    override fun decodeLong(): Long =
        nextWithinRange(Long.MIN_VALUE, ULong.MAX_VALUE, "Long")

    /**
     * The next integer as the bits of a [Long]: an unsigned integer up to [unsignedMax], or a negative integer down to
     * [signedMin].
     */
    @SuppressAnimalSniffer // Long.compareUnsigned(long, long)
    private fun nextWithinRange(signedMin: Long, unsignedMax: ULong, type: String): Long {
        val [negative, argument] = nextInteger()
        val inRange = if (negative) {
            argument < 0x8000_0000_0000_0000uL && argument.toLong().fromCborNegativeArgument() >= signedMin
        } else {
            argument <= unsignedMax
        }
        if (!inRange) throw CborDecodingException(
            "Decoded number ${integerToString(negative, argument)} is not within the range for type $type " +
                "([$signedMin..${(unsignedMax shr 1)}]), nor it is within the range for U$type ([0..$unsignedMax])"
        )
        return if (negative) argument.toLong().fromCborNegativeArgument() else argument.toLong()
    }

    /** The next integer's sign and CBOR head argument. */
    @OptIn(UnstableCborElementApi::class)
    private fun nextInteger(): Pair<Boolean, ULong> = when (val parser = delegate.parser) {
        is StructuredCborParser -> {
            parser.processTags(delegate.tags)
            val integer = parser.layer.current as? CborInteger
                ?: throw CborDecodingException("Expected number, got ${parser.layer.current::class.simpleName}")
            !integer.isPositive to integer.argument
        }

        is StreamingCborParser -> {
            parser.processTags(delegate.tags)
            if (parser.isAtUnsignedInteger()) false to parser.nextULong(null)
            // a negative integer within the Long range; anything else fails with the parser's own message
            else true to parser.nextNumber(null).fromCborNegativeArgument().toULong()
        }
    }
}
