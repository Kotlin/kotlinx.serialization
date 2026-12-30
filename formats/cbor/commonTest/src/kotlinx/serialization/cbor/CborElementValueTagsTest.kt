/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */
@file:OptIn(UnstableCborElementApi::class, ExperimentalSerializationApi::class, ExperimentalUnsignedTypes::class)

package kotlinx.serialization.cbor

import kotlinx.serialization.*
import kotlinx.serialization.cbor.internal.*
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.encoding.*
import kotlin.test.*

// @ValueTags on a property whose value is a CborElement, declared as such or read and written through
// decodeCborElement and encodeCborElement by a custom serializer. The tags of an element are part of its value, so
// the property's tags cannot be optional around it: with encodeValueTags and verifyValueTags, they are always written
// in front of the element's own tags, and decoding requires and removes them. Any other configuration is rejected.
// Decoding used to leave them on the element, so each round trip added the property's tags once more.
class CborElementValueTagsTest {

    private object PassThroughSerializer : KSerializer<CborElement> {
        override val descriptor = PrimitiveSerialDescriptor("PassThrough", PrimitiveKind.STRING)
        override fun serialize(encoder: Encoder, value: CborElement) =
            (encoder as CborEncoder).encodeCborElement(value)

        override fun deserialize(decoder: Decoder): CborElement = (decoder as CborDecoder).decodeCborElement()
    }

    @Serializable
    private data class Declared(@ValueTags(5u) val element: CborElement)

    @Serializable
    private data class Custom(
        @ValueTags(5u) @Serializable(with = PassThroughSerializer::class) val element: CborElement,
    )

    @Serializable
    private data class UntaggedList(@ValueTags(5u) val elements: List<CborElement>)

    private val tagging = Cbor { encodeValueTags = true; verifyValueTags = true; useDefiniteLengthEncoding = true }

    /** Configurations in which the property's tags would be optional around the element. */
    private val optional = mapOf(
        "neither" to Cbor { useDefiniteLengthEncoding = true },
        "only encodeValueTags" to Cbor { encodeValueTags = true; useDefiniteLengthEncoding = true },
        "only verifyValueTags" to Cbor { verifyValueTags = true; useDefiniteLengthEncoding = true },
    )

    private val required = "ValueTags on a property whose value is a CborElement need both"

    // {"element": 5(1)}
    private val propertyTagged = "a167656c656d656e74c501"

    @Test
    fun testDeclaredElementRoundTrips() {
        assertEquals(propertyTagged, tagging.encodeToHexString(Declared(CborInteger(1))))
        assertEquals(Declared(CborInteger(1)), tagging.decodeFromHexString<Declared>(propertyTagged))
    }

    @Test
    fun testCustomSerializerElementRoundTrips() {
        assertEquals(propertyTagged, tagging.encodeToHexString(Custom(CborInteger(1))))
        assertEquals(Custom(CborInteger(1)), tagging.decodeFromHexString<Custom>(propertyTagged))
    }

    @Test
    fun testRoundTripDoesNotRepeatThePropertyTags() {
        val once = tagging.encodeToHexString(Custom(CborInteger(1)))
        val twice = tagging.encodeToHexString(tagging.decodeFromHexString<Custom>(once))
        assertEquals(once, twice)
    }

    @Test
    fun testTheElementKeepsItsOwnTags() {
        // {"element": 5(7(1))}
        val hex = "a167656c656d656e74c5c701"
        assertEquals(hex, tagging.encodeToHexString(Declared(CborInteger(1, 7u))))
        assertEquals(Declared(CborInteger(1, 7u)), tagging.decodeFromHexString<Declared>(hex))
        assertEquals(Custom(CborInteger(1, 7u)), tagging.decodeFromHexString<Custom>(hex))
    }

    @Test
    fun testAnElementTaggedLikeThePropertyKeepsItsTag() {
        // {"element": 5(5(1))}: the property's 5, then the element's own 5
        val hex = "a167656c656d656e74c5c501"
        assertEquals(hex, tagging.encodeToHexString(Declared(CborInteger(1, 5u))))
        assertEquals(Declared(CborInteger(1, 5u)), tagging.decodeFromHexString<Declared>(hex))
        assertEquals(Custom(CborInteger(1, 5u)), tagging.decodeFromHexString<Custom>(hex))
    }

    @Test
    fun testStructuredDecodingRemovesThePropertyTags() {
        val declared = tagging.encodeToCborElement(Declared(CborInteger(1, 7u)))
        assertEquals(Declared(CborInteger(1, 7u)), tagging.decodeFromCborElement<Declared>(declared))
        val custom = tagging.encodeToCborElement(Custom(CborInteger(1, 7u)))
        assertEquals(Custom(CborInteger(1, 7u)), tagging.decodeFromCborElement<Custom>(custom))
    }

    @Test
    fun testMissingPropertyTagsAreRejected() {
        // {"element": 1}
        val hex = "a167656c656d656e7401"
        assertFailsWithMessage<CborDecodingException>("do not start with specified tags") {
            tagging.decodeFromHexString<Declared>(hex)
        }
        assertFailsWithMessage<CborDecodingException>("do not start with specified tags") {
            tagging.decodeFromHexString<Custom>(hex)
        }
    }

    @Test
    fun testOptionalPropertyTagsAreRejectedWhenEncoding() {
        for ((name, cbor) in optional) {
            val declared = assertFailsWith<SerializationException>(name) { cbor.encodeToHexString(Declared(CborInteger(1))) }
            assertTrue(declared.message!!.contains(required), name)
            val custom = assertFailsWith<SerializationException>(name) { cbor.encodeToHexString(Custom(CborInteger(1))) }
            assertTrue(custom.message!!.contains(required), name)
            val structured = assertFailsWith<SerializationException>(name) { cbor.encodeToCborElement(Custom(CborInteger(1))) }
            assertTrue(structured.message!!.contains(required), name)
        }
    }

    @Test
    fun testOptionalPropertyTagsAreRejectedWhenDecoding() {
        for ((name, cbor) in optional) {
            for (hex in listOf(propertyTagged, "a167656c656d656e7401")) {
                val declared = assertFailsWith<SerializationException>(name) { cbor.decodeFromHexString<Declared>(hex) }
                assertTrue(declared.message!!.contains(required), name)
                val custom = assertFailsWith<SerializationException>(name) { cbor.decodeFromHexString<Custom>(hex) }
                assertTrue(custom.message!!.contains(required), name)
            }
        }
    }

    @Test
    fun testPropertyTagsOnACollectionOfElementsTagTheCollection() {
        // {"elements": 5([1])}: the tags belong to the list, and its elements are not affected
        val value = UntaggedList(listOf(CborInteger(1)))
        val hex = "a168656c656d656e7473c58101"
        assertEquals(hex, tagging.encodeToHexString(value))
        assertEquals(value, tagging.decodeFromHexString<UntaggedList>(hex))
        assertEquals(value, Cbor { useDefiniteLengthEncoding = true }.decodeFromHexString<UntaggedList>("a168656c656d656e74738101"))
    }
}
