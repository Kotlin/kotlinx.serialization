/*
 * Copyright 2017-2024 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */
@file:OptIn(ExperimentalSerializationApi::class, ExperimentalUnsignedTypes::class)

package kotlinx.serialization.cbor.internal

import kotlinx.serialization.*
import kotlinx.serialization.builtins.*
import kotlinx.serialization.cbor.*
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.encoding.*
import kotlinx.serialization.modules.*
import kotlin.experimental.*


//value classes are only inlined on the JVM, so we use a typealias and extensions instead
private typealias Stack = MutableList<AbstractCborWriter.Data>

private fun Stack(initial: AbstractCborWriter.Data): Stack = mutableListOf(initial)
private fun Stack.push(value: AbstractCborWriter.Data) = add(value)
private fun Stack.pop() = removeLast()
private fun Stack.peek() = last()

private enum class RawElementTagPosition { KEY, VALUE }

// Writes class as map [fieldName, fieldValue]
// Split implementation to optimize base case
internal sealed class AbstractCborWriter(
    override val cbor: Cbor,
) : AbstractEncoder(), CborEncoder, CborWriter {

    private var tagsMustBeFollowedByDataItem: Boolean = false
    private var rawElementTagPosition: RawElementTagPosition = RawElementTagPosition.VALUE

    protected fun onDataItemEncoded() {
        tagsMustBeFollowedByDataItem = false
    }

    protected fun ensureNoDanglingTags(context: String) {
        if (tagsMustBeFollowedByDataItem) {
            throw SerializationException(
                "Invalid CBOR encoding: encodeTags() must be followed by another encode* call that writes a CBOR data item ($context)."
            )
        }
    }

    internal fun ensureNoDanglingTagsAtEndOfSerialization() {
        ensureNoDanglingTags("end of serialization")
    }

    final override fun encodeTags(tags: ULongArray) {
        if (tags.isNotEmpty()) tagsMustBeFollowedByDataItem = true
        encodeTagsImpl(tags)
    }

    final override fun encodeElementTags(tags: ULongArray) {
        // a CborElement is being written: the tags of the property around it cannot be optional
        if (rawElementTagPosition == RawElementTagPosition.VALUE && propertyValueTags != null) {
            cbor.configuration.requireValueTagsAroundCborElement()
        }
        propertyValueTags = null
        when (rawElementTagPosition) {
            RawElementTagPosition.KEY -> if (cbor.configuration.encodeKeyTags) encodeTags(tags)
            RawElementTagPosition.VALUE -> if (cbor.configuration.encodeValueTags) encodeTags(tags)
        }
        rawElementTagPosition = RawElementTagPosition.VALUE
    }

    /** The [ValueTags] of the property being encoded, whether or not they are written. */
    private var propertyValueTags: ULongArray? = null

    /** Starts the element at [index] of [descriptor]: checks its annotations and notes where its tags go. */
    protected fun startElement(descriptor: SerialDescriptor, index: Int) {
        setRawElementTagPosition(descriptor, index)
        propertyValueTags = descriptor.getValueTags(index)
    }

    private fun setRawElementTagPosition(descriptor: SerialDescriptor, index: Int) {
        rawElementTagPosition =
            if (!descriptor.hasArrayTag() && descriptor.kind == StructureKind.MAP && index % 2 == 0) {
                RawElementTagPosition.KEY
            } else {
                RawElementTagPosition.VALUE
            }
    }

    protected abstract fun encodeTagsImpl(tags: ULongArray)

    override fun encodeByteString(byteArray: ByteArray) {
        onDataItemEncoded()
        getDestination().encodeByteString(byteArray)
    }

    override fun encodeUndefined() {
        onDataItemEncoded()
        getDestination().encodeUndefined()
    }

    protected var encodeByteArrayAsByteString = false

    protected var encodeNumberAsUnsigned = false

    class Data(val bytes: ByteArrayOutput, var elementCount: Int)

    protected abstract fun getDestination(): ByteArrayOutput

    override val serializersModule: SerializersModule
        get() = cbor.serializersModule


    @OptIn(ExperimentalSerializationApi::class)
    override fun <T> encodeSerializableValue(serializer: SerializationStrategy<T>, value: T) {

        if ((encodeByteArrayAsByteString || cbor.configuration.alwaysUseByteString)
            && serializer.descriptor == ByteArraySerializer().descriptor
        ) {
            encodeByteString(value as ByteArray)
        } else {
            encodeByteArrayAsByteString = encodeByteArrayAsByteString || serializer.descriptor.isInlineByteString()
            super<AbstractEncoder>.encodeSerializableValue(serializer, value)
        }
    }

    override fun shouldEncodeElementDefault(descriptor: SerialDescriptor, index: Int): Boolean =
        cbor.configuration.encodeDefaults

    protected abstract fun incrementChildren()

    override fun encodeString(value: String) {
        onDataItemEncoded()
        getDestination().encodeString(value)
    }


    override fun encodeFloat(value: Float) {
        onDataItemEncoded()
        getDestination().encodeFloat(value)
    }


    override fun encodeDouble(value: Double) {
        onDataItemEncoded()
        getDestination().encodeDouble(value)
    }


    override fun encodeChar(value: Char) {
        onDataItemEncoded()
        getDestination().encodeNumber(value.code.toLong())
    }


    override fun encodeByte(value: Byte) {
        onDataItemEncoded()
        if (encodeNumberAsUnsigned) {
            encodeNumberAsUnsigned = false
            getDestination().encodeUnsignedNumber(value.toUByte().toULong())
        } else {
            getDestination().encodeNumber(value.toLong())
        }
    }


    override fun encodeShort(value: Short) {
        onDataItemEncoded()
        if (encodeNumberAsUnsigned) {
            encodeNumberAsUnsigned = false
            getDestination().encodeUnsignedNumber(value.toUShort().toULong())
        } else {
            getDestination().encodeNumber(value.toLong())
        }
    }

    override fun encodeInt(value: Int) {
        onDataItemEncoded()
        if (encodeNumberAsUnsigned) {
            encodeNumberAsUnsigned = false
            getDestination().encodeUnsignedNumber(value.toUInt().toULong())
        } else {
            getDestination().encodeNumber(value.toLong())
        }
    }


    override fun encodeLong(value: Long) {
        onDataItemEncoded()
        if (encodeNumberAsUnsigned) {
            encodeNumberAsUnsigned = false
            getDestination().encodeUnsignedNumber(value.toULong())
        } else {
            getDestination().encodeNumber(value)
        }
    }

    final override fun encodeRawNumber(value: Long) = encodeLong(value)

    override fun encodeNegative(value: ULong) {
        onDataItemEncoded()
        getDestination().encodeNegative(value)
    }

    override fun encodePositive(value: ULong) {
        onDataItemEncoded()
        getDestination().encodePositive(value)
    }

    override fun encodeBoolean(value: Boolean) {
        onDataItemEncoded()
        getDestination().encodeBoolean(value)
    }


    override fun encodeNull() {
        onDataItemEncoded()
        getDestination().encodeNull()
    }

    @OptIn(ExperimentalSerializationApi::class) // KT-46731
    override fun encodeEnum(
        enumDescriptor: SerialDescriptor,
        index: Int
    ) {
        onDataItemEncoded()
        getDestination().encodeString(enumDescriptor.getElementName(index))
    }

    override fun encodeInline(descriptor: SerialDescriptor): Encoder {
        encodeNumberAsUnsigned = descriptor.isUnsignedNumber
        return this
    }

    override fun encodeElement(descriptor: SerialDescriptor, index: Int): Boolean {
        startElement(descriptor, index)
        val destination = getDestination()
        encodeByteArrayAsByteString = descriptor.isByteString(index)

        val name = descriptor.getElementName(index)


        if (!descriptor.hasArrayTag()) {
            if (cbor.configuration.encodeKeyTags) descriptor.getKeyTags(index)?.forEach { destination.encodeTag(it) }

            if ((descriptor.kind !is StructureKind.LIST) && (descriptor.kind !is StructureKind.MAP) && (descriptor.kind !is PolymorphicKind)) {
                //indices are put into the name field. we don't want to write those, as it would result in double writes
                val cborLabel = descriptor.getCborLabel(index)
                if (cbor.configuration.preferCborLabelsOverNames && cborLabel != null) {
                    destination.encodeNumber(cborLabel)
                } else {
                    destination.encodeString(name)
                }
            }
        }

        if (cbor.configuration.encodeValueTags) {
            descriptor.getValueTags(index)?.forEach { destination.encodeTag(it) }
        }
        incrementChildren() // needed for definite len encoding, NOOP for indefinite length encoding
        return true
    }
}

// optimized indefinite length encoder
internal class IndefiniteLengthCborWriter(cbor: Cbor, private val output: ByteArrayOutput) : AbstractCborWriter(
    cbor
) {

    override fun beginStructure(descriptor: SerialDescriptor): CompositeEncoder {
        descriptor.throwIfCborElementHasIncompatibleAnnotations(cbor.configuration)
        onDataItemEncoded()
        if (cbor.configuration.encodeObjectTags) descriptor.getObjectTags()?.forEach {
            output.encodeTag(it)
        }
        if (descriptor.hasArrayTag()) {
            output.startArray()
        } else {
            when (descriptor.kind) {
                StructureKind.LIST, is PolymorphicKind -> output.startArray()
                is StructureKind.MAP -> output.startMap()
                else -> output.startMap()
            }
        }
        return this
    }

    override fun endStructure(descriptor: SerialDescriptor) {
        ensureNoDanglingTags("endStructure")
        output.end()
    }

    override fun getDestination(): ByteArrayOutput = output


    override fun incrementChildren() {
        // NOOP
    }

    override fun encodeTagsImpl(tags: ULongArray) = tags.forEach { getDestination().encodeTag(it) }

}

// optimized indefinite length encoder
@UnstableCborElementApi
internal class StructuredCborWriter(cbor: Cbor) : AbstractCborWriter(cbor) {

    /**
     * Tags and values are "written", i.e. recorded/prepared for encoding separately. Hence, we need a helper that allows
     * for setting tags and values independently, and then merging them into the final [CborElement] at the end.
     */
    internal sealed class CborContainer(private val tags: ULongArray, protected val elements: MutableList<CborElement>) {

        open fun add(element: CborElement) {
            elements.add(element)
        }
        class Map(tags: ULongArray, elements: MutableList<CborElement> = mutableListOf()) :
            CborContainer(tags, elements)

        class List(tags: ULongArray, elements: MutableList<CborElement> = mutableListOf()) :
            CborContainer(tags, elements)

        class Root(tags: ULongArray) : CborContainer(tags, elements = mutableListOf()) {
            override fun add(element: CborElement) {
                require(elements.isEmpty()) { "Implementation error. Please report a bug." }
                elements.add(element)
            }
        }

        fun finalize() = when (this) {
            is List -> CborList(content = elements, tags = tags)
            is Map -> CborMap(
                content = if (elements.isNotEmpty()) {
                    require(elements.size % 2 == 0) {
                        "Implementation error: map element list must contain alternating keys and values, but had odd size ${elements.size}."
                    }
                    buildMap(elements.size / 2) {
                        for (index in elements.indices step 2) {
                            put(elements[index], elements[index + 1])
                        }
                    }
                } else {
                    mapOf<CborElement, CborElement>()
                },
                tags = tags
            )

            is Root -> elements.first().also {
                @OptIn(UnsafeCborElementApi::class)
                it.rawTags += tags
            }

        }
    }

    private operator fun CborContainer.plusAssign(element: CborElement) {
        add(element)
    }

    private val stack = ArrayDeque<CborContainer>()
    private var currentElement: CborContainer = CborContainer.Root(tags = EMPTY_TAGS)

    // value tags are collects inside beginStructure, so we need to cache them here and write them in beginStructure or encodeXXX
    // and then null them out, so there are no leftovers
    private var pendingValueTags: ULongArray = EMPTY_TAGS

    private fun takePendingValueTags(): ULongArray =
        pendingValueTags.also { pendingValueTags = EMPTY_TAGS }

    fun finalize() = currentElement.finalize()

    override fun beginStructure(descriptor: SerialDescriptor): CompositeEncoder {
        descriptor.throwIfCborElementHasIncompatibleAnnotations(cbor.configuration)
        onDataItemEncoded()
        val tags = takePendingValueTags() +
            if (cbor.configuration.encodeObjectTags) descriptor.getObjectTags() ?: EMPTY_TAGS
            else EMPTY_TAGS
        val element = if (descriptor.hasArrayTag()) {
            CborContainer.List(tags)
        } else {
            when (descriptor.kind) {
                StructureKind.LIST, is PolymorphicKind -> CborContainer.List(tags)
                is StructureKind.MAP -> CborContainer.Map(tags)
                else -> CborContainer.Map(tags)
            }
        }
        stack.addLast(currentElement)
        currentElement = element
        return this
    }

    override fun endStructure(descriptor: SerialDescriptor) {
        ensureNoDanglingTags("endStructure")
        val finalized = currentElement.finalize()
        if (stack.isNotEmpty()) {
            currentElement = stack.removeLast()
            currentElement += finalized
        }
    }

    override fun getDestination() = throw IllegalStateException("There is no byteArrayInput")

    override fun incrementChildren() {
        /*NOOP*/
    }


    override fun encodeElement(descriptor: SerialDescriptor, index: Int): Boolean {
        startElement(descriptor, index)
        encodeByteArrayAsByteString = descriptor.isByteString(index)
        //TODO check if cborelement and be done
        val name = descriptor.getElementName(index)
        if (!descriptor.hasArrayTag()) {
            val keyTags = if (cbor.configuration.encodeKeyTags) descriptor.getKeyTags(index) else null

            if ((descriptor.kind !is StructureKind.LIST) && (descriptor.kind !is StructureKind.MAP) && (descriptor.kind !is PolymorphicKind)) {
                //indices are put into the name field. we don't want to write those, as it would result in double writes
                val cborLabel = descriptor.getCborLabel(index)
                if (cbor.configuration.preferCborLabelsOverNames && cborLabel != null) {
                    currentElement += CborInteger(value = cborLabel, tags = keyTags ?: EMPTY_TAGS)
                } else {
                    currentElement += CborString(name, tags = keyTags ?: EMPTY_TAGS)
                }
            }
        }

        if (cbor.configuration.encodeValueTags) {
            descriptor.getValueTags(index).let { valueTags ->
                //collect them for late encoding in beginStructure or encodeXXX
                pendingValueTags = valueTags ?: EMPTY_TAGS
            }
        }
        return true
    }


    override fun encodeTagsImpl(tags: ULongArray) {
        if (tags.isEmpty()) return
        pendingValueTags = if (pendingValueTags.isEmpty()) tags else pendingValueTags + tags
    }

    override fun encodeBoolean(value: Boolean) {
        onDataItemEncoded()
        currentElement += CborBoolean(value, tags = takePendingValueTags())
    }

    override fun encodeByte(value: Byte) {
        onDataItemEncoded()
        currentElement += CborInteger(value.toLong(), tags = takePendingValueTags())
    }

    override fun encodeChar(value: Char) {
        onDataItemEncoded()
        currentElement += CborInteger(value.code.toLong(), tags = takePendingValueTags())
    }

    override fun encodeDouble(value: Double) {
        onDataItemEncoded()
        currentElement += CborFloat(value, tags = takePendingValueTags())
    }

    override fun encodeFloat(value: Float) {
        onDataItemEncoded()
        currentElement += CborFloat(value.toDouble(), tags = takePendingValueTags())
    }

    override fun encodeInt(value: Int) {
        onDataItemEncoded()
        currentElement += CborInteger(value.toLong(), tags = takePendingValueTags())
    }

    override fun encodeLong(value: Long) {
        onDataItemEncoded()
        currentElement += CborInteger(value, tags = takePendingValueTags())
    }

    override fun encodeNegative(value: ULong) {
        onDataItemEncoded()
        currentElement += CborInteger(value, isPositive = false, tags = takePendingValueTags())
    }

    override fun encodePositive(value: ULong) {
        onDataItemEncoded()
        currentElement += CborInteger(value, isPositive = true, tags = takePendingValueTags())
    }


    override fun encodeShort(value: Short) {
        onDataItemEncoded()
        currentElement += CborInteger(value.toLong(), tags = takePendingValueTags())
    }

    override fun encodeString(value: String) {
        onDataItemEncoded()
        currentElement += CborString(value, tags = takePendingValueTags())
    }

    override fun encodeByteString(byteArray: ByteArray) {
        onDataItemEncoded()
        currentElement += CborByteString(byteArray, tags = takePendingValueTags())
    }

    override fun encodeUndefined() {
        onDataItemEncoded()
        currentElement += CborUndefined(tags = takePendingValueTags())
    }

    override fun encodeNull() {
        onDataItemEncoded()
        val tags = takePendingValueTags()
        currentElement += CborNull(tags = tags)
    }

    override fun encodeEnum(enumDescriptor: SerialDescriptor, index: Int) {
        onDataItemEncoded()
        currentElement += CborString(enumDescriptor.getElementName(index), tags = takePendingValueTags())
    }

}

//optimized definite length encoder
internal class DefiniteLengthCborWriter(cbor: Cbor, output: ByteArrayOutput) : AbstractCborWriter(cbor) {

    private val structureStack = Stack(Data(output, -1))
    override fun getDestination(): ByteArrayOutput =
        structureStack.peek().bytes


    override fun incrementChildren() {
        structureStack.peek().elementCount++
    }

    override fun encodeTagsImpl(tags: ULongArray) = tags.forEach { getDestination().encodeTag(it) }

    override fun beginStructure(descriptor: SerialDescriptor): CompositeEncoder {
        descriptor.throwIfCborElementHasIncompatibleAnnotations(cbor.configuration)
        onDataItemEncoded()
        val current = Data(ByteArrayOutput(), 0)
        val _ = structureStack.push(current)
        return this
    }

    override fun endStructure(descriptor: SerialDescriptor) {
        ensureNoDanglingTags("endStructure")
        val completedCurrent = structureStack.pop()

        val accumulator = getDestination()

        val numChildren = completedCurrent.elementCount

        if (cbor.configuration.encodeObjectTags) descriptor.getObjectTags()?.forEach {
            accumulator.encodeTag(it)
        }

        if (descriptor.hasArrayTag()) {
            accumulator.startArray(numChildren.toULong())
        } else {
            when (descriptor.kind) {
                StructureKind.LIST, is PolymorphicKind -> accumulator.startArray(numChildren.toULong())
                is StructureKind.MAP -> accumulator.startMap((numChildren / 2).toULong())
                else -> accumulator.startMap((numChildren).toULong())
            }
        }
        accumulator.copyFrom(completedCurrent.bytes)
    }
}


private fun ByteArrayOutput.startArray() = write(BEGIN_ARRAY)

private fun ByteArrayOutput.startArray(size: ULong) {
    composePositiveInline(size, HEADER_ARRAY)
}

private fun ByteArrayOutput.startMap() = write(BEGIN_MAP)

private fun ByteArrayOutput.startMap(size: ULong) {
    composePositiveInline(size, HEADER_MAP)
}

internal fun ByteArrayOutput.encodeTag(tag: ULong) {
    composePositiveInline(tag, HEADER_TAG)
}

internal fun ByteArrayOutput.end() = write(BREAK)

internal fun ByteArrayOutput.encodeNull() = write(NULL)

internal fun ByteArrayOutput.encodeUndefined() = write(UNDEFINED)

internal fun ByteArrayOutput.writeByte(byteValue: Int) = write(byteValue)

internal fun ByteArrayOutput.encodeBoolean(value: Boolean) = write(if (value) TRUE else FALSE)

internal fun ByteArrayOutput.encodeNumber(value: Long) = write(composeNumber(value))

internal fun ByteArrayOutput.encodeUnsignedNumber(value: ULong) = write(composePositive(value))

internal fun ByteArrayOutput.encodeNegative(value: ULong) = write(composeNegativeULong(value))

internal fun ByteArrayOutput.encodePositive(value: ULong) = write(composePositive(value))

internal fun ByteArrayOutput.encodeByteString(data: ByteArray) {
    this.encodeByteArray(data, HEADER_BYTE_STRING)
}

internal fun ByteArrayOutput.encodeString(value: String) {
    this.encodeByteArray(value.encodeToByteArray(), HEADER_STRING)
}

internal fun ByteArrayOutput.encodeByteArray(data: ByteArray, type: Int) {
    composePositiveInline(data.size.toULong(), type)
    write(data)
}

internal fun ByteArrayOutput.encodeFloat(value: Float) {
    write(NEXT_FLOAT)
    val bits = value.toRawBits()
    for (i in 0..3) {
        write((bits shr (24 - 8 * i)) and 0xFF)
    }
}

internal fun ByteArrayOutput.encodeDouble(value: Double) {
    write(NEXT_DOUBLE)
    val bits = value.toRawBits()
    for (i in 0..7) {
        write(((bits shr (56 - 8 * i)) and 0xFF).toInt())
    }
}

//don't know why, but if the negative branch is also optimized and everything operates directly on the ByteArrayOutput it gets slower
private fun composeNumber(value: Long): ByteArray =
    if (value >= 0) composePositive(value.toULong()) else composeNegative(value)

private fun ByteArrayOutput.composePositiveInline(value: ULong, mod: Int) = when (value) {
    in 0u..23u -> writeByte(value.toInt() or mod)
    in 24u..UByte.MAX_VALUE.toUInt() -> {
        writeByte(24 or mod)
        writeByte(value.toInt())
    }

    in (UByte.MAX_VALUE.toUInt() + 1u)..UShort.MAX_VALUE.toUInt() -> encodeToInline(value, 2, 25 or mod)
    in (UShort.MAX_VALUE.toUInt() + 1u)..UInt.MAX_VALUE -> encodeToInline(value, 4, 26 or mod)
    else -> encodeToInline(value, 8, 27 or mod)
}


private fun composePositive(value: ULong): ByteArray = when (value) {
    in 0u..23u -> byteArrayOf(value.toByte())
    in 24u..UByte.MAX_VALUE.toUInt() -> byteArrayOf(24, value.toByte())
    in (UByte.MAX_VALUE.toUInt() + 1u)..UShort.MAX_VALUE.toUInt() -> encodeToByteArray(value, 2, 25)
    in (UShort.MAX_VALUE.toUInt() + 1u)..UInt.MAX_VALUE -> encodeToByteArray(value, 4, 26)
    else -> encodeToByteArray(value, 8, 27)
}


private fun ByteArrayOutput.encodeToInline(value: ULong, bytes: Int, tag: Int) {
    val limit = bytes * 8 - 8
    writeByte(tag)
    for (i in 0 until bytes) {
        writeByte(((value shr (limit - 8 * i)) and 0xFFu).toInt())
    }
}

private fun encodeToByteArray(value: ULong, bytes: Int, tag: Byte): ByteArray {
    val result = ByteArray(bytes + 1)
    val limit = bytes * 8 - 8
    result[0] = tag
    for (i in 0 until bytes) {
        result[i + 1] = ((value shr (limit - 8 * i)) and 0xFFu).toByte()
    }
    return result
}

private fun composeNegative(value: Long): ByteArray {
    val aVal = if (value == Long.MIN_VALUE) Long.MAX_VALUE else value.fromCborNegativeArgument()
    val data = composePositive(aVal.toULong())
    data[0] = data[0] or HEADER_NEGATIVE.toByte()
    return data
}

private fun composeNegativeULong(value: ULong): ByteArray {
    val data = composePositive(value-1uL)
    data[0] = data[0] or HEADER_NEGATIVE.toByte()
    return data
}
