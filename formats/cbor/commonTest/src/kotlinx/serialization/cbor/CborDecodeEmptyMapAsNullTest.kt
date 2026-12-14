/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */
@file:OptIn(UnstableCborElementApi::class, ExperimentalSerializationApi::class)

package kotlinx.serialization.cbor

import kotlinx.serialization.*
import kotlinx.serialization.cbor.internal.*
import kotlin.test.*

// An empty map (0xA0) decodes as null for any nullable value, so {} and null are the same, unless
// decodeEmptyMapAsNull is off.
class CborDecodeEmptyMapAsNullTest {

    private val cbor = Cbor {
        decodeEmptyMapAsNull = false
        useDefiniteLengthEncoding = true // writes an empty class as 0xA0 rather than 0xBFFF
    }

    @Serializable
    private data class Inner(val x: Int = 1)

    @Serializable
    private data class Outer(val inner: Inner?)

    @Serializable
    private data class OuterMap(val map: Map<String, Int>?)

    @Serializable
    private data class OuterString(val string: String?)

    private inline fun <reified T> decodeBothWays(hex: String, cbor: Cbor = this.cbor): List<T> = listOf(
        cbor.decodeFromHexString<T>(hex),
        cbor.decodeFromCborElement<T>(cbor.decodeFromHexString<CborElement>(hex)),
    )

    @Test
    fun testEmptyMapDecodesAsNullByDefault() {
        assertTrue(Cbor.configuration.decodeEmptyMapAsNull)
        // {"inner": {}}
        assertEquals(List(2) { Outer(null) }, decodeBothWays<Outer>("a165696e6e6572a0", Cbor))
        // {"map": {}}
        assertEquals(List(2) { OuterMap(null) }, decodeBothWays<OuterMap>("a1636d6170a0", Cbor))
    }

    @Test
    fun testClassWithDefaultsDoesNotRoundTripByDefault() {
        val definiteLength = Cbor { useDefiniteLengthEncoding = true }
        val value = Outer(Inner())
        assertEquals(Outer(null), definiteLength.decodeFromByteArray<Outer>(definiteLength.encodeToByteArray(value)))
    }

    @Test
    fun testSwitchIsInheritedByBuilder() {
        assertFalse(Cbor(from = cbor) {}.configuration.decodeEmptyMapAsNull)
    }

    @Test
    fun testEmptyMapDecodesAsAClassWithDefaults() {
        // {"inner": {}}
        assertEquals(List(2) { Outer(Inner()) }, decodeBothWays<Outer>("a165696e6e6572a0"))
    }

    @Test
    fun testClassWithDefaultsRoundTrips() {
        val value = Outer(Inner())
        assertEquals(value, cbor.decodeFromByteArray<Outer>(cbor.encodeToByteArray(value)))
    }

    @Test
    fun testEmptyMapDecodesAsAnEmptyMap() {
        // {"map": {}}
        assertEquals(List(2) { OuterMap(emptyMap()) }, decodeBothWays<OuterMap>("a1636d6170a0"))
    }

    @Test
    fun testNullStillDecodesAsNull() {
        // {"inner": null}
        assertEquals(List(2) { Outer(null) }, decodeBothWays<Outer>("a165696e6e6572f6"))
    }

    @Test
    fun testEmptyMapIsNotANullableString() {
        // {"string": {}}
        val hex = "a166737472696e67a0"
        assertFailsWith<CborDecodingException> { cbor.decodeFromHexString<OuterString>(hex) }
        val element = cbor.decodeFromHexString<CborElement>(hex)
        assertFailsWith<CborDecodingException> { cbor.decodeFromCborElement<OuterString>(element) }
    }
}
