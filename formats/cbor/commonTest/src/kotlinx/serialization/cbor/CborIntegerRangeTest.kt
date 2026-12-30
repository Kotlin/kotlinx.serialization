/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */
@file:OptIn(UnstableCborElementApi::class)

package kotlinx.serialization.cbor

import kotlinx.serialization.*
import kotlinx.serialization.cbor.internal.*
import kotlin.test.*

// Integers beyond the range of the signed type that reads them wrap around, unless decodeIntegersWithOverflow is off.
class CborIntegerRangeTest {

    private val nonOverflowingCbor = Cbor { decodeSignedIntegersWithOverflow = false }

    /** Decodes [hex] directly, and through a [CborElement], so that both parsers are covered. */
    private inline fun <reified T> decodeBothWays(hex: String, cbor: Cbor = this.nonOverflowingCbor): List<T> = listOf(
        cbor.decodeFromHexString<T>(hex),
        cbor.decodeFromCborElement<T>(cbor.decodeFromHexString<CborElement>(hex)),
    )

    private inline fun <reified T> assertRejectedBothWays(hex: String, cbor: Cbor = this.nonOverflowingCbor) {
        assertFailsWith<CborDecodingException>("streaming $hex") { cbor.decodeFromHexString<T>(hex) }
        val element = cbor.decodeFromHexString<CborElement>(hex)
        assertFailsWith<CborDecodingException>("structured $hex") { cbor.decodeFromCborElement<T>(element) }
    }

    @Test
    fun testSignedTypesWrapByDefault() {
        assertTrue(Cbor.configuration.decodeSignedIntegersWithOverflow)
        assertEquals(listOf<Byte>(-1, -1), decodeBothWays<Byte>("18ff", Cbor)) // 255
        assertEquals(listOf<Short>(-16162, -16162), decodeBothWays<Short>("19c0de", Cbor)) // 0xC0DE
        assertEquals(listOf(-1, -1), decodeBothWays<Int>("1affffffff", Cbor)) // 2^32 - 1
        assertEquals(listOf(-7L, -7L), decodeBothWays<Long>("1bfffffffffffffff9", Cbor)) // 2^64 - 7
        assertEquals(listOf(Long.MAX_VALUE, Long.MAX_VALUE), decodeBothWays<Long>("3b8000000000000000", Cbor)) // -2^63 - 1
        assertEquals(listOf(0L, 0L), decodeBothWays<Long>("3bffffffffffffffff", Cbor)) // -2^64
        // 2^64 - 7 wraps to the Long -7 first, which is within the Int range
        assertEquals(listOf(-7, -7), decodeBothWays<Int>("1bfffffffffffffff9", Cbor))
    }

    @Test
    fun testByDefaultValuesBeyondBothRangesAreRejected() {
        assertRejectedBothWays<Byte>("190100", Cbor) // 256
        assertRejectedBothWays<Short>("3a00008000", Cbor) // -32769
        assertRejectedBothWays<Int>("1b0000000100000000", Cbor) // 2^32
    }

    @Test
    fun testUnsignedTypesWrapByDefault() {
        // -2^63 - 1 wraps to the Long 2^63 - 1
        assertEquals(List(2) { Long.MAX_VALUE.toULong() }, decodeBothWays<ULong>("3b8000000000000000", Cbor))
        assertEquals(List(2) { UInt.MAX_VALUE }, decodeBothWays<UInt>("1affffffff", Cbor))
    }

    @Test
    fun testSwitchIsInheritedByBuilder() {
        assertFalse(Cbor(from = nonOverflowingCbor) {}.configuration.decodeSignedIntegersWithOverflow)
    }

    @Test
    fun testSignedTypesRejectValuesBeyondTheirRange() {
        assertRejectedBothWays<Byte>("1880") // 128
        assertRejectedBothWays<Byte>("18ff") // 255, formerly -1
        assertRejectedBothWays<Short>("19ffff") // 65535, formerly -1
        assertRejectedBothWays<Int>("1a80000000") // 2^31, formerly Int.MIN_VALUE
        assertRejectedBothWays<Int>("1affffffff") // 2^32 - 1, formerly -1
        assertRejectedBothWays<Long>("1b8000000000000000") // 2^63, formerly Long.MIN_VALUE
        assertRejectedBothWays<Long>("1bfffffffffffffff9") // 2^64 - 7, formerly -7
        assertRejectedBothWays<Long>("3b8000000000000000") // -2^63 - 1, formerly Long.MAX_VALUE
        assertRejectedBothWays<Long>("3bffffffffffffffff") // -2^64
    }

    @Test
    fun testSignedTypesAcceptTheirWholeRange() {
        assertEquals(listOf(Byte.MIN_VALUE, Byte.MIN_VALUE), decodeBothWays<Byte>("387f"))
        assertEquals(listOf(Int.MAX_VALUE, Int.MAX_VALUE), decodeBothWays<Int>("1a7fffffff"))
        assertEquals(listOf(Long.MIN_VALUE, Long.MIN_VALUE), decodeBothWays<Long>("3b7fffffffffffffff"))
        assertEquals(listOf(Long.MAX_VALUE, Long.MAX_VALUE), decodeBothWays<Long>("1b7fffffffffffffff"))
    }

    @Test
    fun testOutOfRangeMessageNamesTheEncodedValue() {
        val message = assertFailsWith<CborDecodingException> { nonOverflowingCbor.decodeFromHexString<Long>("1bfffffffffffffff9") }
            .message
        assertEquals(
            "Decoded number 18446744073709551609 is not within the range for type Long " +
                "([-9223372036854775808..9223372036854775807])",
            message
        )
    }

    @Test
    fun testOutOfRangePropertyIsRejected() {
        @Serializable
        class Holder(val value: Long)

        // {"value": 2^64 - 7}
        assertFailsWith<CborDecodingException> { nonOverflowingCbor.decodeFromHexString<Holder>("a16576616c75651bfffffffffffffff9") }
    }

    @Test
    fun testUnsignedTypesAcceptTheirWholeRange() {
        assertEquals(listOf(UByte.MAX_VALUE, UByte.MAX_VALUE), decodeBothWays<UByte>("18ff"))
        assertEquals(listOf(UShort.MAX_VALUE, UShort.MAX_VALUE), decodeBothWays<UShort>("19ffff"))
        assertEquals(listOf(UInt.MAX_VALUE, UInt.MAX_VALUE), decodeBothWays<UInt>("1affffffff"))
        assertEquals(listOf(ULong.MAX_VALUE, ULong.MAX_VALUE), decodeBothWays<ULong>("1bffffffffffffffff"))
    }

    @Test
    fun testUnsignedTypesStillAcceptLegacySignedEncodings() {
        // earlier versions wrote unsigned values through their signed counterparts
        assertEquals(listOf(UByte.MAX_VALUE, UByte.MAX_VALUE), decodeBothWays<UByte>("20"))
        assertEquals(listOf(UInt.MAX_VALUE, UInt.MAX_VALUE), decodeBothWays<UInt>("20"))
        assertEquals(listOf(ULong.MAX_VALUE, ULong.MAX_VALUE), decodeBothWays<ULong>("20"))
    }

    @Test
    fun testUnsignedTypesRejectValuesBeyondBothRanges() {
        assertRejectedBothWays<UByte>("190100") // 256
        assertRejectedBothWays<UByte>("3880") // -129
        assertRejectedBothWays<UInt>("1b0000000100000000") // 2^32
        assertRejectedBothWays<ULong>("3b8000000000000000") // -2^63 - 1
    }

    @Test
    fun testIntegerKeyBeyondLongRangeIsAnUnknownKey() {
        @Serializable
        class Labelled(@CborLabel(-7) val value: Int = 0)

        // {2^64 - 7: 1}: the key formerly wrapped to -7 and matched the label. Keys never wrap, whatever the switch.
        val hex = "a11bfffffffffffffff901"
        for (format in listOf(nonOverflowingCbor, Cbor)) {
            assertFailsWith<CborDecodingException> { format.decodeFromHexString<Labelled>(hex) }
            val lenient = Cbor(from = format) { ignoreUnknownKeys = true }
            assertEquals(0, lenient.decodeFromHexString<Labelled>(hex).value)
            assertEquals(0, lenient.decodeFromCborElement<Labelled>(Cbor.decodeFromHexString<CborElement>(hex)).value)
        }
    }

    @Test
    fun testMinusTwoToThe64IsACborInteger() {
        val element = Cbor.decodeFromHexString<CborElement>("3bffffffffffffffff")
        assertEquals(CborInteger(0uL, isPositive = false), element)
        assertNull((element as CborInteger).longOrNull)
        assertEquals("3bffffffffffffffff", Cbor.encodeToHexString<CborElement>(element))
        assertEquals("CborInteger(tags=[], absoluteValue=-18446744073709551616)", element.toString())
    }
}
