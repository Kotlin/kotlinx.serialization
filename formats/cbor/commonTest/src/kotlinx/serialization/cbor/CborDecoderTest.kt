/*
 * Copyright 2017-2024 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */

@file:OptIn(ExperimentalUnsignedTypes::class)

package kotlinx.serialization.cbor

import kotlinx.serialization.*
import kotlinx.serialization.SimpleSealed.*
import kotlinx.serialization.cbor.internal.*
import kotlinx.serialization.descriptors.*
import kotlin.test.*

class CborDecoderTest {

    private val ignoreUnknownKeys = Cbor { ignoreUnknownKeys = true }

    @Test
    fun testDecodeSimpleObject() {
        assertEquals(Simple("str"), Cbor.decodeFromHexString(Simple.serializer(), "bf616163737472ff"))
    }

    @Test
    fun testDecodeComplicatedObject() {
        val test = TypesUmbrella(
            "Hello, world!",
            42,
            null,
            listOf("a", "b"),
            mapOf(1 to true, 2 to false),
            Simple("lol"),
            listOf(Simple("kek")),
            HexConverter.parseHexBinary("cafe"),
            HexConverter.parseHexBinary("cafe")
        )
        // with maps, lists & strings of indefinite length
        assertEquals(
            test, Cbor.decodeFromHexString(
                TypesUmbrella.serializer(),
                "bf637374726d48656c6c6f2c20776f726c64216169182a686e756c6c61626c65f6646c6973749f61616162ff636d6170bf01f502f4ff65696e6e6572bf6161636c6f6cff6a696e6e6572734c6973749fbf6161636b656bffff6a62797465537472696e675f42cafeff696279746541727261799f383521ffff"
            )
        )
        // with maps, lists & strings of definite length
        assertEquals(
            test, Cbor.decodeFromHexString(
                TypesUmbrella.serializer(),
                "a9646c6973748261616162686e756c6c61626c65f6636d6170a202f401f56169182a6a696e6e6572734c69737481a16161636b656b637374726d48656c6c6f2c20776f726c642165696e6e6572a16161636c6f6c6a62797465537472696e6742cafe6962797465417272617982383521"
            )
        )
    }

    @Test
    fun testDecodeCollectionSize() {
        fun decodeCollectionSize(data: String, descriptor: SerialDescriptor): Int {
            val parser = CborParser(ByteArrayInput(data.hexToByteArray()), false)
            val decoder = CborReader(Cbor, parser).beginStructure(descriptor)
            return decoder.decodeCollectionSize(descriptor)
        }

        // Indefinite-length list
        assertEquals(-1, decodeCollectionSize("9F010203FF", listSerialDescriptor<Int>()))
        // Definite-length list
        assertEquals(3, decodeCollectionSize("83010203", listSerialDescriptor<Int>()))
        // Indefinite-length map
        assertEquals(-1, decodeCollectionSize("BF016161026162FF", mapSerialDescriptor<Int, String>()))
        // Definite-length map
        assertEquals(2, decodeCollectionSize("A2016161026162", mapSerialDescriptor<Int, String>()))
        // Decode object size
        assertEquals(-1, decodeCollectionSize("BF61616474657374FF", Simple.serializer().descriptor))
        // Decode object size when the definite-length encoding was used
        assertEquals(-1, decodeCollectionSize("A161616474657374", Simple.serializer().descriptor))
    }

    @Test
    fun testReadByteStringWhenNullable() {
        /* A1                         # map(1)
         *    6A                      # text(10)
         *       62797465537472696E67 # "byteString"
         *    44                      # bytes(4)
         *       01020304             # "\x01\x02\x03\x04"
         */
        assertEquals(
            expected = NullableByteString(byteArrayOf(1, 2, 3, 4)),
            actual = Cbor.decodeFromHexString(
                deserializer = NullableByteString.serializer(),
                hex = "a16a62797465537472696e674401020304"
            )
        )

        /* A1                         # map(1)
         *    6A                      # text(10)
         *       62797465537472696E67 # "byteString"
         *    F6                      # primitive(22)
         */
        assertEquals(
            expected = NullableByteString(byteString = null),
            actual = Cbor.decodeFromHexString(
                deserializer = NullableByteString.serializer(),
                hex = "a16a62797465537472696e67f6"
            )
        )
    }

    @Test
    fun testNullables() {
        assertEquals(NullableByteStringDefaultNull(), Cbor.decodeFromHexString<NullableByteStringDefaultNull>("a0"))
    }

    /**
     * CBOR hex data represents serialized versions of [TypesUmbrella] (which does **not** have a root property 'a') so
     * decoding to [Simple] (which has the field 'a') is expected to fail.
     */
    @Test
    fun testIgnoreUnknownKeysFailsWhenCborDataIsMissingKeysThatArePresentInKotlinClass() {
        // with maps & lists of indefinite length
        assertFailsWithMessage<SerializationException>("Field 'a' is required") {
            ignoreUnknownKeys.decodeFromHexString(
                Simple.serializer(),
                "bf637374726d48656c6c6f2c20776f726c64216169182a686e756c6c61626c65f6646c6973749f61616162ff636d6170bf01f502f4ff65696e6e6572bf6161636c6f6cff6a696e6e6572734c6973749fbf6161636b656bffffff"
            )
        }

        // with maps & lists of definite length
        assertFailsWithMessage<SerializationException>("Field 'a' is required") {
            ignoreUnknownKeys.decodeFromHexString(
                Simple.serializer(),
                "a7646c6973748261616162686e756c6c61626c65f6636d6170a202f401f56169182a6a696e6e6572734c69737481a16161636b656b637374726d48656c6c6f2c20776f726c642165696e6e6572a16161636c6f6c"
            )
        }
    }

    @Test
    fun testIgnoreUnknownKeysFailsWhenDecodingIncompleteCbor() {
        /* A3                 # map(3)
         *    63              # text(3)
         *       737472       # "str"
         *    66              # text(6)
         *       737472696E67 # "string"
         *    61              # text(1)
         *       69           # "i"
         *    00              # unsigned(0)
         *    66              # text(6)
         *       69676E6F7265 # "ignore"
         * (missing value associated with "ignore" key)
         */
        assertFailsWithMessage<CborDecodingException>("Unexpected end of encoded CBOR document") {
            ignoreUnknownKeys.decodeFromHexString(
                TypesUmbrella.serializer(),
                "a36373747266737472696e676169006669676e6f7265"
            )
        }

        /* A3                 # map(3)
         *    63              # text(3)
         *       737472       # "str"
         *    66              # text(6)
         *       737472696E67 # "string"
         *    61              # text(1)
         *       69           # "i"
         *    00              # unsigned(0)
         *    66              # text(6)
         *       69676E6F7265 # "ignore"
         *    A2              # map(2)
         * (missing map contents associated with "ignore" key)
         */
        assertFailsWithMessage<CborDecodingException>("Unexpected end of encoded CBOR document") {
            ignoreUnknownKeys.decodeFromHexString(
                TypesUmbrella.serializer(),
                "a36373747266737472696e676169006669676e6f7265a2"
            )
        }
    }

    @Test
    fun testIgnoreUnknownKeysFailsWhenEncounteringPreemptiveBreak() {
        /* A3                 # map(3)
         *    63              # text(3)
         *       737472       # "str"
         *    66              # text(6)
         *       737472696E67 # "string"
         *    66              # text(6)
         *       69676E6F7265 # "ignore"
         *    FF              # primitive(*)
         */
        assertFailsWithMessage<CborDecodingException>("Expected next data item, but found FF") {
            ignoreUnknownKeys.decodeFromHexString(
                TypesUmbrella.serializer(),
                "a36373747266737472696e676669676e6f7265ff"
            )
        }
    }


    @Test
    fun testDecodeCborWithUnknownField() {
        assertEquals(
            expected = Simple("123"),
            actual = ignoreUnknownKeys.decodeFromHexString(
                deserializer = Simple.serializer(),

                /* BF           # map(*)
                 *    61        # text(1)
                 *       61     # "a"
                 *    63        # text(3)
                 *       313233 # "123"
                 *    61        # text(1)
                 *       62     # "b"
                 *    63        # text(3)
                 *       393837 # "987"
                 *    FF        # primitive(*)
                 */
                hex = "bf616163313233616263393837ff"
            )
        )
    }

    @Test
    fun testDecodeCborWithUnknownNestedIndefiniteFields() {
        assertEquals(
            expected = Simple("123"),
            actual = ignoreUnknownKeys.decodeFromHexString(
                deserializer = Simple.serializer(),

                /* BF             # map(*)
                 *    61          # text(1)
                 *       61       # "a"
                 *    63          # text(3)
                 *       313233   # "123"
                 *    61          # text(1)
                 *       62       # "b"
                 *    BF          # map(*)
                 *       7F       # text(*)
                 *          61    # text(1)
                 *             78 # "x"
                 *          FF    # primitive(*)
                 *       A1       # map(1)
                 *          61    # text(1)
                 *             79 # "y"
                 *          0A    # unsigned(10)
                 *       FF       # primitive(*)
                 *    61          # text(1)
                 *       63       # "c"
                 *    9F          # array(*)
                 *       01       # unsigned(1)
                 *       02       # unsigned(2)
                 *       03       # unsigned(3)
                 *       FF       # primitive(*)
                 *    FF          # primitive(*)
                 */
                hex = "bf6161633132336162bf7f6178ffa161790aff61639f010203ffff"
            )
        )
    }

    /**
     * The following CBOR diagnostic output demonstrates the additional fields (prefixed with `+` in front of each line)
     * present in the encoded CBOR data that does not have associated fields in the Kotlin classes (they will be skipped
     * over with `ignoreUnknownKeys` is enabled).
     *
     * ```diff
     *   {
     * +   "extra": [
     * +     9,
     * +     8,
     * +     7
     * +   ],
     *     "boxed": [
     *       [
     *         "kotlinx.serialization.SimpleSealed.SubSealedA",
     *         {
     *           "s": "a",
     * +         "newA": {
     * +           "x": 1,
     * +           "y": 2
     * +         }
     *         }
     *       ],
     *       [
     *         "kotlinx.serialization.SimpleSealed.SubSealedB",
     *         {
     *           "i": 1
     *         }
     *       ]
     *     ]
     *   }
     * ```
     */
    @Test
    fun testDecodeCborWithUnknownKeysInSealedClasses() {
        /* BF                      # map(*)
         *    65                   # text(5)
         *       6578747261        # "extra"
         *    83                   # array(3)
         *       09                # unsigned(9)
         *       08                # unsigned(8)
         *       07                # unsigned(7)
         *    65                   # text(5)
         *       626F786564        # "boxed"
         *    9F                   # array(*)
         *       9F                # array(*)
         *          78 2D          # text(45)
         *             6B6F746C696E782E73657269616C697A6174696F6E2E53696D706C655365616C65642E5375625365616C656441 # "kotlinx.serialization.SimpleSealed.SubSealedA"
         *          BF             # map(*)
         *             61          # text(1)
         *                73       # "s"
         *             61          # text(1)
         *                61       # "a"
         *             64          # text(4)
         *                6E657741 # "newA"
         *             BF          # map(*)
         *                61       # text(1)
         *                   78    # "x"
         *                01       # unsigned(1)
         *                61       # text(1)
         *                   79    # "y"
         *                02       # unsigned(2)
         *                FF       # primitive(*)
         *             FF          # primitive(*)
         *          FF             # primitive(*)
         *       9F                # array(*)
         *          78 2D          # text(45)
         *             6B6F746C696E782E73657269616C697A6174696F6E2E53696D706C655365616C65642E5375625365616C656442 # "kotlinx.serialization.SimpleSealed.SubSealedB"
         *          BF             # map(*)
         *             61          # text(1)
         *                69       # "i"
         *             01          # unsigned(1)
         *             FF          # primitive(*)
         *          FF             # primitive(*)
         *       FF                # primitive(*)
         *    FF                   # primitive(*)
         */

        assertEquals(
            expected = SealedBox(
                listOf(
                    SubSealedA("a"),
                    SubSealedB(1)
                )
            ),
            actual = ignoreUnknownKeys.decodeFromHexString(
                SealedBox.serializer(),
                "bf6565787472618309080765626f7865649f9f782d6b6f746c696e782e73657269616c697a6174696f6e2e53696d706c655365616c65642e5375625365616c656441bf61736161646e657741bf617801617902ffffff9f782d6b6f746c696e782e73657269616c697a6174696f6e2e53696d706c655365616c65642e5375625365616c656442bf616901ffffffff"
            )
        )
    }

    @Test
    fun testReadCustomByteString() {
        assertEquals(
            expected = TypeWithCustomByteString(CustomByteString(0x11, 0x22, 0x33)),
            actual = Cbor.decodeFromHexString("bf617843112233ff")
        )
    }

    @Test
    fun testReadNullableCustomByteString() {
        assertEquals(
            expected = TypeWithNullableCustomByteString(CustomByteString(0x11, 0x22, 0x33)),
            actual = Cbor.decodeFromHexString("bf617843112233ff")
        )
    }

    @Test
    fun testReadNullCustomByteString() {
        assertEquals(
            expected = TypeWithNullableCustomByteString(null),
            actual = Cbor.decodeFromHexString("bf6178f6ff")
        )
    }

    @Test
    fun testReadValueClassWithByteString() {
        assertContentEquals(
            expected = byteArrayOf(0x11, 0x22, 0x33),
            actual = Cbor.decodeFromHexString<ValueClassWithByteString>("43112233").x
        )
    }

    @Test
    fun testReadValueClassCustomByteString() {
        assertEquals(
            expected = ValueClassWithCustomByteString(CustomByteString(0x11, 0x22, 0x33)),
            actual = Cbor.decodeFromHexString("43112233")
        )
    }

    @Test
    fun testReadValueClassWithUnlabeledByteString() {
        assertContentEquals(
            expected = byteArrayOf(
                0x11,
                0x22,
                0x33
            ),
            actual = Cbor.decodeFromHexString<ValueClassWithUnlabeledByteString>("43112233").x.x
        )
    }

    @Test
    fun testMismatchedByteStringRepresentationError() {
        @Serializable class BytesHolder(@ByteString val bytes: ByteArray)
        @Serializable class ArrayHolder(val bytes: ByteArray)

        assertFailsWithMessage<CborDecodingException>("Expected a start of array, but found 40, " +
            "which corresponds to the start of a byte string. " +
            "Make sure you correctly set 'alwaysUseByteString' setting " +
            "and/or 'kotlinx.serialization.cbor.ByteString' annotation.") {
            Cbor.decodeFromHexString<ArrayHolder>(Cbor.encodeToHexString(BytesHolder(ByteArray(0))))
        }

        assertFailsWithMessage<CborDecodingException>("Expected a start of a byte string, but found 9F, " +
            "which corresponds to the start of an array. " +
            "Make sure you correctly set 'alwaysUseByteString' setting " +
            "and/or 'kotlinx.serialization.cbor.ByteString' annotation.") {
            Cbor.decodeFromHexString<BytesHolder>(Cbor.encodeToHexString(ArrayHolder(ByteArray(0))))
        }
    }

    @Test
    fun testIndefiniteLengthTextStrings() {
        @Serializable
        class StringHolder(val string: String)

        assertEquals(
            "hello world",
            Cbor.decodeFromHexString<StringHolder>("BF66737472696E677F6568656C6C6F612065776F726C64FFFF").string
        )


        // Read a truncated sequence
        assertFailsWithMessage<CborDecodingException>("Unexpected end of encoded CBOR document") {
            Cbor.decodeFromHexString<StringHolder>("BF66737472696E677F6568656C6C6F612065776F726C64")
        }

        // Nested indefinite-length string (illegal as per https://www.rfc-editor.org/rfc/rfc8949.html#name-indefinite-length-byte-stri)
        // BF
        //   66 # key
        //     737472696E67
        //   7F # value, indefinite-length string
        //     65 # text chunk, 5 bytes
        //       68656C6C6F
        //     7F # indefinite length chunk
        //       61 # definite length cheunk
        //          20
        //     FF
        //     65 # text chunk, 5 bytes
        //       776F726C64
        //   FF # end of value
        // FF # end of object
        assertFailsWith<CborDecodingException> {
            Cbor.decodeFromHexString<StringHolder>("BF66737472696E677F6568656C6C6F7F6120FF65776F726C64FFFF")
        }

        // Indefinite-length string can only consist of definite-length string of the same major type
        // (see https://www.rfc-editor.org/rfc/rfc8949.html#name-indefinite-length-byte-stri).
        // Here, one of the chunks is an integer value.
        // BF
        //   66 # key
        //     737472696E67
        //   7F # value
        //     65 # text chunk, 5 bytes
        //       68656C6C6F
        //     01 # integer value, 1
        //     65 # text chunk, 5 bytes
        //       776F726C64
        //   FF
        // FF
        assertFailsWith<CborDecodingException> {
            Cbor.decodeFromHexString<StringHolder>("BF66737472696E677F6568656C6C6F0165776F726C64FFFF")
        }

        // Indefinite-length string can only consist of definite-length string of the same major type
        // (see https://www.rfc-editor.org/rfc/rfc8949.html#name-indefinite-length-byte-stri).
        // Here, one of the chunks is a byte-string.
        // BF
        //   66 # key
        //     737472696E67
        //   7F # value
        //     65 # text chunk, 5 bytes
        //       68656C6C6F
        //     41 # byte-string, 1 byte
        //       20
        //     65 # text chunk, 5 bytes
        //       776F726C64
        //   FF
        // FF
        assertFailsWith<CborDecodingException> {
            Cbor.decodeFromHexString<StringHolder>("BF66737472696E677F6568656C6C6F412065776F726C64FFFF")
        }

        // Indefinite-length string can only consist of definite-length string of the same major type
        // (see https://www.rfc-editor.org/rfc/rfc8949.html#name-indefinite-length-byte-stri).
        // Here, one of the chunks is a regular array.
        // BF
        //   66 # key
        //     737472696E67
        //   7F # value
        //     65 # text chunk, 5 bytes
        //       68656C6C6F
        //     81 # array
        //       1820
        //     65 # text chunk, 5 bytes
        //       776F726C64
        //   FF
        // FF
        assertFailsWith<CborDecodingException> {
            Cbor.decodeFromHexString<StringHolder>("BF66737472696E677F6568656C6C6F81182065776F726C64FFFF")
        }
    }

    @Test
    fun testIndefiniteLengthByteStrings() {
        @Serializable
        class BytesHolder(@ByteString val bytes: ByteArray)

        assertContentEquals(
            byteArrayOf(0, 1, 2),
            Cbor.decodeFromHexString<BytesHolder>("BF6562797465735F4100420102FFFF").bytes
        )

        // Read a truncated sequence
        assertFailsWithMessage<CborDecodingException>("Unexpected end of encoded CBOR document") {
            Cbor.decodeFromHexString<BytesHolder>("BF6562797465735F4100420102")
        }

        // Nested indefinite-length byte-strings are illegal
        // (see https://www.rfc-editor.org/rfc/rfc8949.html#name-indefinite-length-byte-stri).
        //
        // BF
        //   65 # key
        //     6279746573
        //   5F # value
        //     5F # nested byte-string
        //       41 # fixed-length chunk
        //         00
        //     FF
        //     42 # fixed-length chunk
        //       0102
        //   FF
        // FF
        assertFailsWith<CborDecodingException> {
            Cbor.decodeFromHexString<BytesHolder>("BF6562797465735F5F4100FF420102FFFF")
        }

        // Indefinite-length byte-string can only consist of definite-length string of the same major type
        // (see https://www.rfc-editor.org/rfc/rfc8949.html#name-indefinite-length-byte-stri).
        // Here, one of the chunks is an integer value.
        // BF
        //   65 # key
        //     6279746573
        //   5F # value
        //     00 # integer value (0)
        //     42 # fixed-length chunk
        //       0102
        //   FF
        // FF
        assertFailsWith<CborDecodingException> {
            Cbor.decodeFromHexString<BytesHolder>("BF6562797465735F00420102FFFF")
        }

        // Indefinite-length string can only consist of definite-length string of the same major type
        // (see https://www.rfc-editor.org/rfc/rfc8949.html#name-indefinite-length-byte-stri).
        // Here, one of the chunks is a text-string.
        // BF
        //   65 # key
        //     6279746573
        //   5F # value
        //     61 # text-string
        //       00
        //     42 # fixed-length chunk
        //       0102
        //   FF
        // FF
        assertFailsWith<CborDecodingException> {
            Cbor.decodeFromHexString<BytesHolder>("BF6562797465735F6100420102FFFF")
        }

        // Indefinite-length string can only consist of definite-length string of the same major type
        // (see https://www.rfc-editor.org/rfc/rfc8949.html#name-indefinite-length-byte-stri).
        // Here, one of the chunks is an array.
        // BF
        //   65 # key
        //     6279746573
        //   5F # value
        //     81 # array
        //       00
        //     42 # fixed-length chunk
        //       0102
        //   FF
        // FF
        assertFailsWith<CborDecodingException> {
            Cbor.decodeFromHexString<BytesHolder>("BF6562797465735F8100420102FFFF")
        }
    }

    private inline fun <reified T> checkDecodingException(inputHexString: String, exceptionMessage: String, cbor: BinaryFormat = Cbor) {
        assertFailsWithMessage<CborDecodingException>(exceptionMessage) {
            cbor.decodeFromHexString<T>(inputHexString)
        }
    }

    @Test
    fun testEOF() {
        val eof = "Unexpected end of encoded CBOR document"
        checkDecodingException<Int>("", eof)
        checkDecodingException<Boolean>("", eof)
        checkDecodingException<Double>("", eof)
        checkDecodingException<String>("", eof)
        checkDecodingException<ByteArray>("", eof)
        checkDecodingException<Map<String, String>>("", eof)
        // Fixed length map, missing the second key-value pair
        checkDecodingException<Map<String, String>>("A261616161", eof)
        // Fixed length map, missing the second key-value pair's key is truncated
        checkDecodingException<Map<String, String>>("A26161616161", "Unexpected EOF, available 0 bytes, requested: 1")
        // Fixed length map, missing the second key-value pair's value is missing
        checkDecodingException<Map<String, String>>("A2616161616161", eof)
        // Fixed length array, second element is missing
        checkDecodingException<List<String>>("826161", eof)
        // Fixed length array, second element is corrupted
        checkDecodingException<List<String>>("82616161", "Unexpected EOF, available 0 bytes, requested: 1")
        // Only tag is present
        checkDecodingException<Int>("C0", eof)
        // Only tag is present, but it's truncated
        checkDecodingException<Int>("D7", eof)
    }

    @Test
    fun testValueTruncation() {
        @Serializable data class IntHolder(val v: Int)
        @Serializable data class ShortHolder(val v: Short)
        @Serializable data class ByteHolder(val v: Byte)

        //          18: single-byte int \  / 2A
        val singleByteValue = "BF6176182AFF"
        //       39: two-byte int \   / -16162
        val twoByteValue = "BF6176393F21FF"
        //                       19: two-byte int \   / C0DE
        val twoByteValueWithShortOverflow = "BF617619C0DEFF"
        //                       19: two-byte int \   / 01DE
        val twoByteValueSlightlyOutOfByte = "BF61761901DEFF"
        //                    38: negative single-byte int \   / 80
        val negativeTwoByteValueSlightlyOutOfByte = "BF61763880FF"
        //       1A: four-byte int \  / 0BADC0DE
        val fourByteValue = "BF61761A0BADC0DEFF"
        //                         1A: four-byte int \  / 0001CODE
        val fourByteValueSlightlyOutOfShort = "BF61761A0001C0DEFF"
        //                         39: two-byte negative int \  / 8000
        val negativeFourByteValueSlightlyOutOfShort = "BF6176398000FF"
        //       1B: eight-byte int \  / 0BADC0DE15BAD000
        val eightByteValue = "BF61761B0BADC0DE15BAD000FF"

        assertEquals(0x2A, Cbor.decodeFromHexString<IntHolder>(singleByteValue).v)
        assertEquals(0xC0DE, Cbor.decodeFromHexString<IntHolder>(twoByteValueWithShortOverflow).v)
        assertEquals(0xBADC0DE, Cbor.decodeFromHexString<IntHolder>(fourByteValue).v)
        assertEquals(0x1C0DE,Cbor.decodeFromHexString<IntHolder>(fourByteValueSlightlyOutOfShort).v)
        assertEquals(-32769,Cbor.decodeFromHexString<IntHolder>(negativeFourByteValueSlightlyOutOfShort).v)
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<IntHolder>(eightByteValue) }

        assertEquals(0x2A, Cbor.decodeFromHexString<ShortHolder>(singleByteValue).v)
        assertEquals(0xC0DE.toShort(), Cbor.decodeFromHexString<ShortHolder>(twoByteValue).v)
        assertEquals(0xC0DE.toShort(), Cbor.decodeFromHexString<ShortHolder>(twoByteValueWithShortOverflow).v)
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<ShortHolder>(fourByteValue) }
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<ShortHolder>(fourByteValueSlightlyOutOfShort) }
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<ShortHolder>(negativeFourByteValueSlightlyOutOfShort) }
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<ShortHolder>(eightByteValue) }

        assertEquals(0x2A, Cbor.decodeFromHexString<ByteHolder>(singleByteValue).v)
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<ByteHolder>(twoByteValue) }
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<ByteHolder>(twoByteValueSlightlyOutOfByte) }
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<ByteHolder>(fourByteValueSlightlyOutOfShort) }
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<ByteHolder>(negativeTwoByteValueSlightlyOutOfByte) }
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<ByteHolder>(negativeFourByteValueSlightlyOutOfShort) }
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<ByteHolder>(fourByteValue) }
        assertFailsWith<CborDecodingException> { Cbor.decodeFromHexString<ByteHolder>(eightByteValue) }
    }

    // Check behavior for examples from https://www.rfc-editor.org/rfc/rfc8949.html#section-f.1
    @Test
    fun rfcWellFormednessComplianceTest() {
        val shortEOF = "Unexpected EOF"
        val longEOF = "Unexpected end of encoded CBOR document"
        val CborABS = Cbor { alwaysUseByteString = true }

        // End of input in a head
        checkDecodingException<Long>("18", shortEOF)
        checkDecodingException<Long>("19", shortEOF)
        checkDecodingException<Long>("1A", shortEOF)
        checkDecodingException<Long>("1B", shortEOF)
        checkDecodingException<Long>("1901", shortEOF)
        checkDecodingException<Long>("1A0102", shortEOF)
        checkDecodingException<Long>("1B01020304050607", shortEOF)
        checkDecodingException<Long>("38", shortEOF)
        checkDecodingException<ByteArray>("58", shortEOF, CborABS)
        checkDecodingException<String>("78", shortEOF)
        checkDecodingException<IntArray>("98", shortEOF)
        checkDecodingException<IntArray>("9A01FF00", shortEOF)
        checkDecodingException<Map<String, String>>("B8", shortEOF)
        checkDecodingException<Int>("D8", shortEOF)
        // we don't support arbitrary simple values
        // checkEof<Boolean>("F8") }
        checkDecodingException<Double>("F900", shortEOF)
        checkDecodingException<Double>("FA0000", shortEOF)
        checkDecodingException<Double>("FB000000", shortEOF)

        // Definite-length strings with short data
        checkDecodingException<ByteArray>("41", shortEOF, CborABS)
        checkDecodingException<String>("61", shortEOF)
        checkDecodingException<ByteArray>("5AFFFFFFFF00", "length for byte string is too large", CborABS)
        checkDecodingException<ByteArray>("5BFFFFFFFFFFFFFFFF010203", "negative length value was decoded for byte string", CborABS)
        checkDecodingException<String>("7AFFFFFFFF00", "length for string is too large")
        checkDecodingException<String>("7B7FFFFFFFFFFFFFFF010203", "length for string is too large")

        // Definite-length maps and arrays not closed with enough items:
        checkDecodingException<IntArray>("81",
            "Unexpected EOF, available 0 bytes, but at least 1 are needed to decode the array.")
        checkDecodingException<Array<Array<Array<Array<Array<Array<Array<Array<Array<Int>>>>>>>>>>("818181818181818181",
            "Unexpected EOF, available 0 bytes, but at least 1 are needed to decode the array.")
        checkDecodingException<IntArray>("8200",
            "Unexpected EOF, available 1 bytes, but at least 2 are needed to decode the array.")
        checkDecodingException<Map<Int, Int>>("A1",
            "Unexpected EOF, available 0 bytes, but at least 2 are needed to decode the map.")
        checkDecodingException<Map<Int, Int>>("A20102",
            "Unexpected EOF, available 2 bytes, but at least 4 are needed to decode the map.")
        checkDecodingException<Map<Int, Int>>("A100",
            "Unexpected EOF, available 1 bytes, but at least 2 are needed to decode the map.")
        checkDecodingException<Map<Int, Int>>("A2000000",
            "Unexpected EOF, available 3 bytes, but at least 4 are needed to decode the map.")

        // Tag number not followed by tag content
        checkDecodingException<Long>("C0", longEOF)

        // Indefinite-length strings not closed by a "break" stop code:
        checkDecodingException<ByteArray>("5F4100", longEOF, CborABS)
        checkDecodingException<String>("7F6100", longEOF)

        // Indefinite-length maps and arrays not closed by a "break" stop code:
        checkDecodingException<IntArray>("9F", longEOF)
        checkDecodingException<IntArray>("9F0102", longEOF)
        checkDecodingException<Map<Int, Int>>("BF", longEOF)
        checkDecodingException<Map<Int, Int>>("BF01020102", longEOF)
        checkDecodingException<Array<Array<Int>>>("819F", longEOF)
        checkDecodingException<IntArray>("9F8000", "Expected an unsigned or negative integer, but found 80")
        checkDecodingException<IntArray>("9F9F9F9F9FFFFFFFFF", "Expected an unsigned or negative integer, but found 9F")
        checkDecodingException<IntArray>("9F819F819F9FFFFFFF", "Expected an unsigned or negative integer, but found 81")
    }

    @Test
    fun testTrailingBytesAfterDecoding() {
        @Serializable
        class BytesHolder(@ByteString val bytes: ByteArray)

        val paddedInput = "BF6562797465735F4100420102FFFFBADBADBADBAD"
        assertFailsWith<CborDecodingException> {
            Cbor.decodeFromHexString<BytesHolder>(paddedInput)
        }
    }

    @Test
    fun testEncodeUnsignedValuesFromPositiveInteger() {
        assertEquals(200U.toUByte(), Cbor.decodeFromHexString<UByte>("18C8"))
        checkDecodingException<UByte>("197D00", "Decoded number 32000 is not within the range for type Byte ([-128..127]), nor it is within the range for UByte ([0..255])")
        assertEquals(32000U.toUShort(), Cbor.decodeFromHexString<UShort>("197D00"))
        assertEquals(32000.toChar(), Cbor.decodeFromHexString<Char>("197D00"))
        checkDecodingException<Char>("1A80000000", "Decoded number 2147483648 is not within the range for type Char ([0..65535])")
        checkDecodingException<UShort>("1A80000000", "Decoded number 2147483648 is not within the range for type Short ([-32768..32767]), nor it is within the range for UShort ([0..65535])")
        assertEquals(2147483648U, Cbor.decodeFromHexString<UInt>("1A80000000"))
        checkDecodingException<UInt>("1B8000000000000000", "Decoded number -9223372036854775808 is not within the range for type Int ([-2147483648..2147483647]), nor it is within the range for UInt ([0..4294967295])")
        assertEquals(9223372036854775808UL, Cbor.decodeFromHexString<ULong>("1B8000000000000000"))
    }

    @Test
    fun testSkipTruncatedByteStringWithIgnoreUnknownKeys() {
        // A1          # map(1)
        //    61       # text(1)
        //       78    # "x"
        //    45       # bytes(5), but the input has no value bytes
        assertFailsWith<SerializationException> {
            ignoreUnknownKeys.decodeFromHexString(NullableByteStringDefaultNull.serializer(), "a1617845")
        }
    }

    @Test
    fun testSkipTruncatedTextStringWithIgnoreUnknownKeys() {
        // A1          # map(1)
        //    61       # text(1)
        //       78    # "x"
        //    65       # text(5), but the input has no value bytes
        assertFailsWith<SerializationException> {
            ignoreUnknownKeys.decodeFromHexString(NullableByteStringDefaultNull.serializer(), "a1617865")
        }
    }

    @Test
    fun testFailFastOnTruncatedDLEMap() {
        // B8 64    # map(100)
        //   01    # unsigned(1)
        //   01    # unsigned(1)
        //   02    # unsigned(2)
        //   02    # unsigned(2)
        // <truncated>
        val truncatedDefiniteLengthMap = "B86401010202"
        assertFailsWithMessage<SerializationException>(
            "Unexpected EOF, available 4 bytes, but at least 200 are needed to decode the map."
        ) {
            Cbor.decodeFromHexString<Map<Int, Int>>(truncatedDefiniteLengthMap)
        }
    }

    @Test
    fun testFailFastOnTruncatedDLEList() {
        // 98 64    # array(100)
        //   01    # unsigned(1)
        //   02    # unsigned(2)
        //   03    # unsigned(3)
        // <truncated>
        val truncatedDefiniteLengthList = "9864010203"
        assertFailsWithMessage<SerializationException>(
            "Unexpected EOF, available 3 bytes, but at least 100 are needed to decode the array."
        ) {
            Cbor.decodeFromHexString<IntArray>(truncatedDefiniteLengthList)
        }
    }

    @Test
    fun testFailFastOnTruncatedDLEClass() {
        // A9                         # map(9)
        //   62                      # text(2)
        //      737472               # "st"
        //   64                      # text(4)
        //      74657374             # "test"
        // <truncated>
        assertFailsWithMessage<SerializationException>(
            "Unexpected EOF, available 8 bytes, but at least 18 are needed to decode the map."
        ) {
            Cbor.decodeFromHexString(TypesUmbrella.serializer(), "A96273746474657374")
        }
    }
}
