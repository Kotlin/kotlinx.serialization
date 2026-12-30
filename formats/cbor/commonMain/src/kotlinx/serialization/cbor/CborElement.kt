/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */

@file:Suppress("unused")
@file:OptIn(ExperimentalUnsignedTypes::class, UnsafeCborElementApi::class)

package kotlinx.serialization.cbor

import kotlinx.serialization.*
import kotlinx.serialization.cbor.internal.*
import kotlin.collections.emptyList
import kotlin.jvm.*

@OptIn(ExperimentalUnsignedTypes::class)
internal val EMPTY_TAGS: ULongArray = ULongArray(0)

/**
 * Class representing single CBOR element.
 * Can be [CborPrimitive], [CborMap] or [CborList].
 *
 * [CborElement] encapsulates both its value and tags wrapping it in a serialized CBOR document.
 * As a result, two elements representing the same value but with different tags are considered different.
 *
 * [CborElement.toString] properly prints CBOR tree as a human-readable representation.
 * Whole hierarchy is serializable, but only when used with [Cbor] as [CborElement] is purely CBOR-specific structure
 * which has meaningful schemaless semantics only for CBOR.
 *
 * The whole hierarchy is [serializable][Serializable] only by [Cbor] format.
 */
@UnstableCborElementApi
@Serializable(with = CborElementSerializer::class)
public sealed class CborElement(tags: ULongArray = EMPTY_TAGS) {

    @OptIn(ExperimentalUnsignedTypes::class)
    @UnsafeCborElementApi
    internal var rawTags: ULongArray = tags

    /**
     * CBOR tags associated with this element.
     * Tags are optional semantic tagging of other major types (major type 6).
     * See [RFC 8949 3.4. Tagging of Items](https://datatracker.ietf.org/doc/html/rfc8949#name-tagging-of-items).
     */
    public val tags: List<ULong> by lazy { rawTags.toList() }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CborElement) return false

        if (!rawTags.contentEquals(other.rawTags)) return false

        return true
    }

    override fun hashCode(): Int {
        return rawTags.contentHashCode()
    }
}

/**
 * Class representing CBOR primitive value.
 * CBOR primitives include numbers, strings, booleans, byte arrays and special null value [CborNull].
 */
@UnstableCborElementApi
@Serializable(with = CborPrimitiveSerializer::class)
public sealed class CborPrimitive(
    tags: ULongArray = EMPTY_TAGS
) : CborElement(tags)

/**
 * Class representing either:
 * * signed CBOR integer (major type 1 encompassing `-2^64..-1`)
 * * unsigned CBOR integer (major type 0 encompassing `0..2^64-1`)
 *
 * depending on the value of [isPositive].
 *
 * The absolute value of `-2^64`, the smallest negative integer, does not fit a [ULong]. It is represented as
 * [absoluteValue] `0` with [isPositive] set to `false`: `2^64` modulo `2^64`, which is how CBOR encodes it as well
 * (major type 1 with the argument `2^64 - 1`).
 */
@UnstableCborElementApi
@Serializable(with = CborIntSerializer::class)
public class CborInteger(
    public val absoluteValue: ULong,
    public val isPositive: Boolean,
    vararg tags: ULong
) : CborPrimitive(tags) {
    public constructor(absoluteValue: ULong, isPositive: Boolean, tags: List<ULong>) : this(absoluteValue, isPositive, *tags.toULongArray())


    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CborInteger) return false
        if (!super.equals(other)) return false

        if (absoluteValue != other.absoluteValue) return false
        if (isPositive != other.isPositive) return false

        return true
    }

    @SuppressAnimalSniffer // Boolean.hashCode(boolean)
    override fun hashCode(): Int {
        var result = super.hashCode()
        result = 31 * result + absoluteValue.hashCode()
        result = 31 * result + isPositive.hashCode()
        return result
    }

    override fun toString(): String {
        return "CborInteger(tags=${rawTags.joinToString(prefix = "[", postfix = "]")}, " +
            "absoluteValue=" + integerToString(!isPositive, argument) + ")"
    }
}

/**
 * Creates:
 * * signed CBOR integer (major type 1 encompassing `-2^64..-1`)
 * * unsigned CBOR integer (major type 0 encompassing `0..2^64-1`)
 *
 * depending on whether a positive or a negative number was passed.
 * If you want to create a negative number exceeding [Long.MIN_VALUE], manually specify sign: `CborInteger(ULong.MAX_VALUE, isPositive = false)`.
 */
@UnstableCborElementApi
public fun CborInteger(value: Long, vararg tags: ULong): CborInteger =
    if (value >= 0L) CborInteger(value.toULong(), isPositive = true, tags = tags)
    else CborInteger(ULong.MAX_VALUE - value.toULong() + 1uL, isPositive = false, tags = tags)

/**
 * Creates an unsigned CBOR integer (major type 0).
 */
@UnstableCborElementApi
public fun CborInteger(value: ULong, vararg tags: ULong): CborInteger =
    CborInteger(value, isPositive = true, tags = tags)

/**
 * Converts this integer to [Long], throwing if it cannot be represented as [Long].
 */
@UnstableCborElementApi
public val CborInteger.long: Long
    get() = longOrNull ?: throw ArithmeticException("$this cannot be represented as Long")

/**
 * Converts this integer to [Long], or returns `null` if it cannot be represented as [Long].
 */
@get:SuppressAnimalSniffer // Long.compareUnsigned(long, long)
@UnstableCborElementApi
public val CborInteger.longOrNull: Long?
    get() {
        val max = Long.MAX_VALUE.toULong()
        return if (isPositive) {
            if (absoluteValue <= max) absoluteValue.toLong() else null
        } else {
            when {
                absoluteValue == 0uL -> null // -2^64
                absoluteValue <= max -> -absoluteValue.toLong()
                absoluteValue == max + 1uL -> Long.MIN_VALUE
                else -> null
            }
        }
    }

/** The argument of this integer's CBOR head: the value itself, or `-1 - value` for a negative integer. */
@UnstableCborElementApi
internal val CborInteger.argument: ULong
    get() = if (isPositive) absoluteValue else absoluteValue - 1uL

/** The decimal value of an integer with this sign and CBOR head [argument], over the whole range `-2^64..2^64-1`. */
@SuppressAnimalSniffer // Long.toUnsignedString(long)
internal fun integerToString(negative: Boolean, argument: ULong): String = when {
    !negative -> argument.toString()
    argument == ULong.MAX_VALUE -> "-18446744073709551616"
    else -> "-${argument + 1uL}"
}

/**
 * Converts this integer to [Int], throwing if it cannot be represented as [Int].
 */
@UnstableCborElementApi
public val CborInteger.int: Int
    get() = intOrNull ?: throw ArithmeticException("$this cannot be represented as Int")

/**
 * Converts this integer to [Int], or returns `null` if it cannot be represented as [Int].
 */
@UnstableCborElementApi
public val CborInteger.intOrNull: Int?
    get() {
        val longValue = longOrNull ?: return null
        if (longValue !in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) return null
        return longValue.toInt()
    }

/**
 * Converts this integer to [Short], throwing if it cannot be represented as [Short].
 */
@UnstableCborElementApi
public val CborInteger.short: Short
    get() = shortOrNull ?: throw ArithmeticException("$this cannot be represented as Short")

/**
 * Converts this integer to [Short], or returns `null` if it cannot be represented as [Short].
 */
@UnstableCborElementApi
public val CborInteger.shortOrNull: Short?
    get() {
        val longValue = longOrNull ?: return null
        if (longValue !in Short.MIN_VALUE.toLong()..Short.MAX_VALUE.toLong()) return null
        return longValue.toShort()
    }

/**
 * Converts this integer to [Byte], throwing if it cannot be represented as [Byte].
 */
@UnstableCborElementApi
public val CborInteger.byte: Byte
    get() = byteOrNull ?: throw ArithmeticException("$this cannot be represented as Byte")

/**
 * Converts this integer to [Byte], or returns `null` if it cannot be represented as [Byte].
 */
@UnstableCborElementApi
public val CborInteger.byteOrNull: Byte?
    get() {
        val longValue = longOrNull ?: return null
        if (longValue !in Byte.MIN_VALUE.toLong()..Byte.MAX_VALUE.toLong()) return null
        return longValue.toByte()
    }

/**
 * Class representing CBOR floating point value (major type 7).
 */
@UnstableCborElementApi
@Serializable(with = CborFloatSerializer::class)
public class CborFloat(
    public val value: Double,
    vararg tags: ULong
) : CborPrimitive(tags) {
    public constructor(value: Double, tags: List<ULong>) : this(value, *tags.toULongArray())

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CborFloat) return false
        if (!super.equals(other)) return false
        return value.equals(other.value)
    }

    @SuppressAnimalSniffer // Double.hashCode(boolean)
    override fun hashCode(): Int = 31 * super.hashCode() + value.hashCode()

    override fun toString(): String {
        return "CborFloat(" +
            "tags=${rawTags.joinToString(prefix = "[", postfix = "]")}, " +
            "value=$value" +
            ")"
    }
}

/**
 * Class representing CBOR string value.
 */
@UnstableCborElementApi
@Serializable(with = CborStringSerializer::class)
public class CborString(
    public val value: String,
    vararg tags: ULong
) : CborPrimitive(tags) {
    public constructor(value: String, tags: List<ULong>) : this(value, *tags.toULongArray())

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CborString) return false
        if (!super.equals(other)) return false
        return value == other.value
    }

    override fun hashCode(): Int = 31 * super.hashCode() + value.hashCode()

    override fun toString(): String {
        return "CborString(" +
            "tags=${rawTags.joinToString(prefix = "[", postfix = "]")}, " +
            "value=$value" +
            ")"
    }
}

/**
 * Class representing CBOR boolean value.
 */
@UnstableCborElementApi
@Serializable(with = CborBooleanSerializer::class)
public class CborBoolean(
    public val value: Boolean,
    vararg tags: ULong
) : CborPrimitive(tags) {

    public constructor(value: Boolean, tags: List<ULong>) : this(value, *(tags.toULongArray()))

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CborBoolean) return false
        if (!super.equals(other)) return false
        return value == other.value
    }

    @SuppressAnimalSniffer // Boolean.hashCode(boolean)
    override fun hashCode(): Int = 31 * super.hashCode() + value.hashCode()

    override fun toString(): String {
        return "CborBoolean(" +
            "tags=${rawTags.joinToString(prefix = "[", postfix = "]")}, " +
            "value=$value" +
            ")"
    }
}

/**
 * Class representing CBOR byte string value.
 */
@UnstableCborElementApi
@Serializable(with = CborByteStringSerializer::class)
public class CborByteString
internal constructor (
    @PublishedApi @UnsafeCborElementApi
    internal val bytes: ByteArray,
    disambiguationToken: Any?,
    vararg tags: ULong,
) : CborPrimitive(tags) {
    public constructor(bytes: ByteArray, vararg tags: ULong) : this(bytes.copyOf(), null, *tags)
    public constructor(bytes: ByteArray, tags: List<ULong>) : this(bytes.copyOf(), null, *(tags.toULongArray()))

    /**
     * Returns a deep copy of this CBOR byte string contents.
     */
    public fun toByteArray(): ByteArray = bytes.copyOf()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CborByteString) return false
        if (!rawTags.contentEquals(other.rawTags)) return false
        return bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = rawTags.contentHashCode()
        result = 31 * result + (bytes.contentHashCode())
        return result
    }

    override fun toString(): String {
        return "CborByteString(" +
            "tags=${rawTags.joinToString(prefix = "[", postfix = "]")}, " +
            "bytes=h'${bytes.toHexString()}" +
            ")"
    }

    internal fun getBytes(): ByteArray = bytes
}

/**
 * Class representing CBOR `null` value
 */
@UnstableCborElementApi
@Serializable(with = CborNullSerializer::class)
public class CborNull(vararg tags: ULong) : CborPrimitive(tags) {

    public constructor(tags: List<ULong>) : this(*(tags.toULongArray()))

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CborNull) return false
        return super.equals(other)
    }

    override fun hashCode(): Int = CborNull::class.hashCode() * 31 + super.hashCode()

    override fun toString(): String {
        return "CborNull(tags=${rawTags.joinToString(prefix = "[", postfix = "]")})"
    }
}

/**
 * Class representing CBOR `undefined` value
 */
@UnstableCborElementApi
@Serializable(with = CborUndefinedSerializer::class)
public class CborUndefined(vararg tags: ULong) : CborPrimitive(tags) {

    public constructor(tags: List<ULong>) : this(*(tags.toULongArray()))

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CborUndefined) return false
        return super.equals(other)
    }

    override fun hashCode(): Int = CborUndefined::class.hashCode() * 31 + super.hashCode()

    override fun toString(): String {
        return "CborUndefined(tags=${rawTags.joinToString(prefix = "[", postfix = "]")})"
    }
}

/**
 * Class representing CBOR map, consisting of key-value pairs, where both key and value are arbitrary [CborElement]
 *
 * Since this class also implements [Map] interface, you can use
 * traditional methods like [Map.get] or [Map.getValue] to obtain CBOR elements.
 *
 * Note, however, that equality of [CborElement]s also depends on their tags, so if the map's key has tags,
 * a corresponding value will only be found if an element passed to [get] or [getValue] has the same tags.
 */
@UnstableCborElementApi
@Serializable(with = CborMapSerializer::class)
public class CborMap(
    private val content: Map<CborElement, CborElement>,
    vararg tags: ULong
) : CborElement(tags), Map<CborElement, CborElement> by content {
    public constructor(content: Map<CborElement, CborElement>, tags: List<ULong>) : this(
        content,
        *(tags.toULongArray())
    )

    internal constructor(content: Map<CborElement, CborElement>, tags: ULongArray, disambiguationToken: Any?) : this(content, *tags)

    public override fun equals(other: Any?): Boolean =
        other is CborMap && other.content == content && other.rawTags.contentEquals(rawTags)

    public override fun hashCode(): Int = content.hashCode() * 31 + rawTags.contentHashCode()

    override fun toString(): String {
        return "CborMap(" +
            "tags=${rawTags.joinToString(prefix = "[", postfix = "]")}, " +
            "content=$content" +
            ")"
    }
}

/**
 * Returns a value corresponding to a tag-less [CborInteger] representing the specified [key],
 * or `null` if CborMap does not contain such a key.
 */
@UnstableCborElementApi
public operator fun CborMap.get(key: Int): CborElement? = this[CborInteger(key.toLong())]

/**
 * Return a value corresponding to a tag-less [CborInteger] representing the specified [key],
 * or throws an exception if CborMap does not contain such a key.
 *
 * @throws NoSuchElementException when the CborMap doesn't contain a value for the specified key.
 */
@UnstableCborElementApi
public fun CborMap.getValue(key: Int): CborElement = this.getValue(CborInteger(key.toLong()))

/**
 * Returns a value corresponding to a tag-less [CborInteger] representing the specified [key],
 * or `null` if CborMap does not contain such a key.
 */
@UnstableCborElementApi
public operator fun CborMap.get(key: Long): CborElement? = this[CborInteger(key)]

/**
 * Return a value corresponding to a tag-less [CborInteger] representing the specified [key],
 * or throws an exception if CborMap does not contain such a key.
 *
 * @throws NoSuchElementException when the CborMap doesn't contain a value for the specified key.
 */
@UnstableCborElementApi
public fun CborMap.getValue(key: Long): CborElement = this.getValue(CborInteger(key))

/**
 * Returns a value corresponding to a tag-less [CborInteger] representing the specified [key],
 * or `null` if CborMap does not contain such a key.
 */
@UnstableCborElementApi
public operator fun CborMap.get(key: String): CborElement? = this[CborString(key)]

/**
 * Return a value corresponding to a tag-less [CborInteger] representing the specified [key],
 * or throws an exception if CborMap does not contain such a key.
 *
 * @throws NoSuchElementException when the CborMap doesn't contain a value for the specified key.
 */
@UnstableCborElementApi
public fun CborMap.getValue(key: String): CborElement = this.getValue(CborString(key))

/**
 * Creates an empty [CborMap] without any tags.
 */
@UnstableCborElementApi
@JvmName("EmptyCborMap")
public fun CborMap(): CborMap = CborMap(emptyMap(), EMPTY_TAGS, null)

/**
 * Creates a [CborMap] with the specified [content] and [tags].
 * [content] keys are transformed into [CborElement] during construction.
 */
@UnstableCborElementApi
@JvmName("CborMapWithStringKeys")
public fun CborMap(content: Map<String, CborElement>, tags: List<ULong>): CborMap =
    CborMap(content.mapKeys { (k, _) -> CborString(k) }, tags.toULongArray(), null)

/**
 * Creates a [CborMap] with the specified [content] and [tags].
 * [content] keys are transformed into [CborElement] during construction.
 */
@UnstableCborElementApi
@JvmName("CborMapWithLongKeys")
public fun CborMap(content: Map<Long, CborElement>, tags: List<ULong>): CborMap =
    CborMap(content.mapKeys { (k, _) -> CborInteger(k) }, tags.toULongArray(), null)

/**
 * Creates a [CborMap] with the specified [content] and [tags].
 * [content] keys are transformed into [CborElement] during construction.
 */
@UnstableCborElementApi
@JvmName("CborMapWithStringKeys")
public fun CborMap(content: Map<String, CborElement>, vararg tags: ULong): CborMap =
    CborMap(content.mapKeys { (k, _) -> CborString(k) }, tags, null)

/**
 * Creates a [CborMap] with the specified [content] and [tags].
 * [content] keys are transformed into [CborElement] during construction.
 */
@UnstableCborElementApi
@JvmName("CborMapWithLongKeys")
public fun CborMap(content: Map<Long, CborElement>, vararg tags: ULong): CborMap =
    CborMap(content.mapKeys { (k, _) -> CborInteger(k) }, tags, null)

/**
 * Class representing CBOR array consisting of CBOR elements.
 *
 * Since this class also implements [List] interface, you can use
 * traditional methods like [List.get] or [List.size] to obtain CBOR elements.
 */
@UnstableCborElementApi
@Serializable(with = CborListSerializer::class)
public class CborList(
    private val content: List<CborElement>,
    vararg tags: ULong
) : CborElement(tags), List<CborElement> by content {

    public constructor(content: List<CborElement>, tags: List<ULong>) : this(content, *(tags.toULongArray()))

    public override fun equals(other: Any?): Boolean =
        other is CborList && other.content == content && other.rawTags.contentEquals(rawTags)

    public override fun hashCode(): Int = content.hashCode() * 31 + rawTags.contentHashCode()

    override fun toString(): String {
        return "CborList(" +
            "tags=${rawTags.joinToString(prefix = "[", postfix = "]")}, " +
            "content=$content" +
            ")"
    }
}

/**
 * Creates an empty [CborList] without any tags.
 */
@UnstableCborElementApi
public fun CborList(): CborList = CborList(emptyList())

/**
 * Creates a copy of this [CborElement] with the specified [tags], discarding any existing tags.
 */
@UnstableCborElementApi
@Suppress("UNCHECKED_CAST")
public fun <T : CborElement> T.tagged(vararg tags: ULong): T =
    when (this) {
        is CborBoolean -> CborBoolean(value, *tags)
        is CborByteString -> CborByteString(bytes, null, *tags)
        is CborFloat -> CborFloat(value, *tags)
        is CborInteger -> CborInteger(absoluteValue, isPositive, *tags)
        is CborNull -> CborNull(*tags)
        is CborString -> CborString(value, *tags)
        is CborUndefined -> CborUndefined(*tags)
        is CborList -> CborList(toList(), *tags)
        is CborMap -> CborMap(toMap(), *tags)
    } as T

/**
 * Creates copy of this [CborBoolean] with the specified [value], copying all tags.
 *
 * To override tags, use [tagged].
 */
@UnstableCborElementApi
public fun CborBoolean.copy(value: Boolean): CborBoolean = CborBoolean(value, *(rawTags.copyOf()))

/**
 * Creates copy of this [CborInteger] with the specified [value], copying all tags.
 *
 * To override tags, use [tagged].
 */
@UnstableCborElementApi
public fun CborInteger.copy(value: Long): CborInteger = CborInteger(value, *(rawTags.copyOf()))

/**
 * Creates copy of this [CborInteger] with the specified [absoluteValue] and [isPositive], copying all tags.
 *
 * To override tags, use [tagged].
 */
@UnstableCborElementApi
public fun CborInteger.copy(absoluteValue: ULong, isPositive: Boolean): CborInteger =
    CborInteger(absoluteValue, isPositive, *(rawTags.copyOf()))

/**
 * Creates copy of this [CborFloat] with the specified [value], copying all tags.
 *
 * To override tags, use [tagged].
 */
@UnstableCborElementApi
public fun CborFloat.copy(value: Double): CborFloat = CborFloat(value, *(rawTags.copyOf()))

/**
 * Creates copy of this [CborString] with the specified [value], copying all tags.
 *
 * To override tags, use [tagged].
 */
@UnstableCborElementApi
public fun CborString.copy(value: String): CborString = CborString(value, *(rawTags.copyOf()))

/**
 * Creates copy of this [CborByteString] with the specified [bytes], copying all tags.
 *
 * To override tags, use [tagged].
 */
@UnstableCborElementApi
public fun CborByteString.copy(bytes: ByteArray): CborByteString = CborByteString(bytes, *(rawTags.copyOf()))

/**
 * Creates copy of this [CborMap] with the specified [content], copying all tags.
 *
 * To override tags, use [tagged].
 */
@UnstableCborElementApi
public fun CborMap.copy(content: Map<CborElement, CborElement>): CborMap = CborMap(content, *(rawTags.copyOf()))

/**
 * Creates copy of this [CborMap] with the specified [content], copying all tags.
 *
 * To override tags, use [tagged].
 */
@UnstableCborElementApi
@JvmName("CborMapCopyStringMap")
public fun CborMap.copy(content: Map<String, CborElement>): CborMap =
    CborMap(content.mapKeys { (k, _) -> CborString(k) }, rawTags.copyOf(), null)

/**
 * Creates copy of this [CborMap] with the specified [content], copying all tags.
 *
 * To override tags, use [tagged].
 */
@UnstableCborElementApi
@JvmName("CborMapCopyLongMap")
public fun CborMap.copy(content: Map<Long, CborElement>): CborMap =
    CborMap(content.mapKeys { (k, _) -> CborInteger(k) }, rawTags.copyOf(), null)

/**
 * Creates copy of this [CborList] with the specified [content], copying all tags.
 *
 * To override tags, use [tagged].
 */
@UnstableCborElementApi
public fun CborList.copy(content: List<CborElement>): CborList = CborList(content, *(rawTags.copyOf()))

@UnsafeCborElementApi
@UnstableCborElementApi
public object UnsafeCborByteStringOperations {
    /**
     * Accesses [byteString]'s bytes without copying them and passes it into [block].
     * [CborByteString] is immutable and special care should be taken to prevent its backing [ByteArray] modification.
     */
    public inline fun <T> withCborByteStringBytes(byteString: CborByteString, block: (ByteArray) -> T): T {
        return block(byteString.bytes)
    }

    /**
     * Creates a new [CborByteString] by wrapping [bytes] without copying it.
     * Make sure that the wrapped array won't be modified during the lifespan of the returned byte string.
     */
    public fun wrapByteArray(bytes: ByteArray, vararg tags: ULong): CborByteString =
        CborByteString(bytes, null, *tags)
}