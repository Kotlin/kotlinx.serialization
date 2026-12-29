/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */
@file:OptIn(UnstableCborElementApi::class, ExperimentalSerializationApi::class)

package kotlinx.serialization.cbor

import kotlinx.serialization.*
import kotlinx.serialization.cbor.internal.*
import kotlin.test.*

// The parser reads one byte ahead, so a single byte after the value used to go unnoticed.
class CborTrailingBytesTest {

    @Serializable
    data class Text(val a: String)

    @Test
    fun testSingleTrailingByteAfterIntegerIsRejected() {
        assertFailsWithMessage<CborDecodingException>("Input contains 1 unprocessed bytes") {
            Cbor.decodeFromHexString<Int>("0000")
        }
    }

    @Test
    fun testSingleTrailingByteAfterElementIsRejected() {
        assertFailsWithMessage<CborDecodingException>("Input contains 1 unprocessed bytes") {
            Cbor.decodeFromHexString<CborElement>("0000")
        }
    }

    @Test
    fun testSingleTrailingByteAfterClassIsRejected() {
        assertFailsWithMessage<CborDecodingException>("Input contains 1 unprocessed bytes") {
            Cbor.decodeFromHexString<Text>("a16161616100")
        }
    }

    @Test
    fun testStrayBreakAfterValueIsRejected() {
        assertFailsWithMessage<CborDecodingException>("Input contains 1 unprocessed bytes") {
            Cbor.decodeFromHexString<String>("6161ff")
        }
    }

    @Test
    fun testTrailingByteAfterIndefiniteLengthStringIsRejected() {
        assertFailsWithMessage<CborDecodingException>("Input contains 1 unprocessed bytes") {
            Cbor.decodeFromHexString<CborElement>("5f4161ff00")
        }
    }

    @Test
    fun testSeveralTrailingBytesAreCounted() {
        assertFailsWithMessage<CborDecodingException>("Input contains 3 unprocessed bytes") {
            Cbor.decodeFromHexString<Int>("01020304")
        }
    }

    @Test
    fun testValueWithoutTrailingBytesDecodes() {
        assertEquals(Text("a"), Cbor.decodeFromHexString<Text>("a161616161"))
        assertEquals(CborInteger(0L), Cbor.decodeFromHexString<CborElement>("00"))
    }
}
