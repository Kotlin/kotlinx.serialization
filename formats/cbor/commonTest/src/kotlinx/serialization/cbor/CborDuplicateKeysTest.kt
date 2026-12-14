/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */
@file:OptIn(UnstableCborElementApi::class, ExperimentalSerializationApi::class)

package kotlinx.serialization.cbor

import kotlinx.serialization.*
import kotlinx.serialization.builtins.*
import kotlinx.serialization.cbor.internal.*
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.encoding.*
import kotlin.test.*

// RFC 8949, Section 5.6: a map with two keys of equal value is not valid CBOR. Decoding used to keep the last value.
class CborDuplicateKeysTest {

    @Serializable
    private class Plain(val a: Int)

    @Serializable
    private class Labelled(@CborLabel(1) @SerialName("alg") val alg: Int)

    private val lenient = Cbor { ignoreUnknownKeys = true }

    @Test
    fun testCborMapRejectsDuplicateKeys() {
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<CborElement>("a201010102") } // {1: 1, 1: 2}
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<CborElement>("bf01010102ff") } // {_ 1: 1, 1: 2}
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<CborElement>("81a201010102") } // [{1: 1, 1: 2}]
        // 1 and 1_0 (0x1801) are the same value
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<CborElement>("a20101180102") }
    }

    @Test
    fun testCborMapKeepsKeysThatDifferInTags() {
        // {1: 1, 1(1): 2}: a tag is part of the key's value
        val map = Cbor.decodeFromHexString<CborElement>("a20101c10102") as CborMap
        assertEquals(2, map.size)
    }

    @Test
    fun testClassRejectsTheSameKeyTwice() {
        // {"a": 1, "a": 2}
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<Plain>("a2616101616102") }
        assertFailsWith<CborDecodingException> { lenient.decodeFromHexString<Plain>("a2616101616102") }
    }

    @Test
    fun testClassRejectsALabelAndTheSerialNameOfOneElement() {
        // {1: -7, "alg": -8}: two distinct CBOR keys that name the same property
        val hex = "a2012663616c6727"
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<Labelled>(hex) }
        assertFailsWith<CborDecodingException> { lenient.decodeFromHexString<Labelled>(hex) }
        val element = Cbor.decodeFromHexString<CborElement>(hex)
        assertFailsWith<CborDecodingException> { Cbor.decodeFromCborElement<Labelled>(element) }
    }

    @Test
    fun testMapRejectsKeysThatDecodeToTheSameValue() {
        // {1: 1, 1: 2}
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<Map<Int, Int>>("a201010102") }
        // {1: 1, 1(1): 2}: distinct CBOR keys, but both decode to 1
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<Map<Int, Int>>("a20101c10102") }
        val element = Cbor.decodeFromHexString<CborElement>("a20101c10102")
        assertFailsWith<CborDecodingException> { Cbor.decodeFromCborElement<Map<Int, Int>>(element) }
        // byte string keys compare by content: {h'01': 1, h'01': 2}
        val bytes = Cbor { alwaysUseByteString = true }
        assertFailsWith<CborDecodingException> { bytes.decodeFromHexString<Map<ByteArray, Int>>("a2410101410102") }
    }

    /** Reads a map of Int to String the way hand-written serializers do: keys through decodeIntElement. */
    private object IntKeyedSerializer : KSerializer<List<Pair<Int, String>>> {
        private val map = MapSerializer(Int.serializer(), String.serializer())
        override val descriptor: SerialDescriptor = map.descriptor
        override fun serialize(encoder: Encoder, value: List<Pair<Int, String>>) =
            map.serialize(encoder, value.toMap())

        override fun deserialize(decoder: Decoder): List<Pair<Int, String>> = decoder.decodeStructure(descriptor) {
            val entries = mutableListOf<Pair<Int, String>>()
            var key = 0
            while (true) {
                val index = decodeElementIndex(descriptor)
                if (index == CompositeDecoder.DECODE_DONE) break
                if (index % 2 == 0) key = decodeIntElement(descriptor, index)
                else entries += key to decodeSerializableElement(descriptor, index, String.serializer())
            }
            entries
        }
    }

    @Test
    fun testKeysReadAsPrimitivesDecode() {
        // {1: "a", 2: "b"}
        assertEquals(listOf(1 to "a", 2 to "b"), Cbor.decodeFromHexString(IntKeyedSerializer, "a2016161026162"))
    }

    @Test
    fun testKeysReadAsPrimitivesAreCheckedForDuplicates() {
        // {1: "a", 1: "b"}
        assertFailsWithMessage<CborDecodingException>("Duplicate map key: 1") {
            Cbor.decodeFromHexString(IntKeyedSerializer, "a2016161016162")
        }
    }

    @Test
    fun testMalformedInputIsReportedBeforeADuplicate() {
        // {_ 1: 2, 1: 2 without its break byte (RFC 8949, Appendix F.1)
        val eof = "Unexpected end of encoded CBOR document"
        assertFailsWithMessage<CborDecodingException>(eof) { Cbor.decodeFromHexString<CborElement>("bf01020102") }
        assertFailsWithMessage<CborDecodingException>(eof) { Cbor.decodeFromHexString<Map<Int, Int>>("bf01020102") }
    }

    @Test
    fun testDistinctKeysStillDecode() {
        assertEquals(mapOf(1 to 1, 2 to 2), Cbor.decodeFromHexString<Map<Int, Int>>("a201010202"))
        assertEquals(-7, Cbor.decodeFromHexString<Labelled>("a10126").alg)
    }
}
