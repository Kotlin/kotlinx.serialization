/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */

/*

TODO: uncomment and use once we decide on how to decode unsigned numbers encoded as signed numbers

package kotlinx.serialization.cbor.internal

internal class UnsignedInlineDecoder(
    private val delegate: CborReader,
) : Decoder by delegate {

    override fun decodeByte(): Byte {
        val value = delegate.parser.nextNumber(delegate.tags)
        if (value !in 0L..UByte.MAX_VALUE.toLong()) {
            throw CborDecodingException("Decoded number $value is not within the range for type UByte ([0..255])")
        }
        return value.toByte()
    }

    override fun decodeShort(): Short {
        val value = delegate.parser.nextNumber(delegate.tags)
        if (value !in 0L..UShort.MAX_VALUE.toLong()) {
            throw CborDecodingException("Decoded number $value is not within the range for type UShort ([0..65535])")
        }
        return value.toShort()
    }

    override fun decodeInt(): Int {
        val value = delegate.parser.nextNumber(delegate.tags)
        if (value !in 0L..UInt.MAX_VALUE.toLong()) {
            throw CborDecodingException(
                "Decoded number $value is not within the range for type UInt ([0..${UInt.MAX_VALUE.toLong()}])"
            )
        }
        return value.toInt()
    }

    override fun decodeLong(): Long {
        val parser = delegate.parser
        val tags = delegate.tags

        return when (parser) {
            is StructuredCborParser -> {
                parser.processTags(tags)
                val element = parser.layer.current
                val integer = element as? CborInteger
                    ?: throw CborDecodingException("Expected number, got ${element::class.simpleName}")

                if (!integer.isPositive) {
                    throw CborDecodingException("Expected unsigned integer, got $integer")
                }
                integer.absoluteValue.toLong()
            }

            is StreamingCborParser -> {
                parser.processTags(tags)
                val header = parser.curByte
                if ((header and MAJOR_TYPE_MASK) != HEADER_POSITIVE) {
                    throw CborDecodingException("unsigned integer", header)
                }
                parser.nextULong(null).toLong()
            }
        }
    }
}
*/