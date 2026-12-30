/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */
@file:OptIn(ExperimentalUnsignedTypes::class)

package kotlinx.serialization.cbor.internal

/**
 * Common interface for CBOR parsers that can read CBOR data from different sources.
 */
internal sealed interface CborParser {
    // Basic state checks
    fun isNull(): Boolean
    fun isEnd(): Boolean
    fun end()
    
    // Collection operations
    fun startArray(tags: ULongArray? = null): Int
    fun startMap(tags: ULongArray? = null): Int
    
    // Value reading operations
    fun nextNull(tags: ULongArray? = null): Nothing?
    fun nextBoolean(tags: ULongArray? = null): Boolean
    fun nextNumber(tags: ULongArray? = null): Long
    /**
     * Like [nextNumber], but wraps an integer beyond the [Long] range,
     * see [kotlinx.serialization.cbor.CborConfiguration.decodeSignedIntegersWithOverflow].
     */
    fun nextNumberWithOverflow(tags: ULongArray? = null): Long
    fun nextString(tags: ULongArray? = null): String
    fun nextByteString(tags: ULongArray? = null): ByteArray
    fun nextDouble(tags: ULongArray? = null): Double
    fun nextFloat(tags: ULongArray? = null): Float
    
    // Map key operations
    fun nextTaggedStringOrNumber(): Triple<String?, Long?, ULongArray?>
    
    // Skip operations
    //used only to skip unknown elements
    fun skipElement(tags: ULongArray?)
    
    // Tag verification
    fun verifyTagsAndThrow(expected: ULongArray, actual: ULongArray?)

    @IgnorableReturnValue
    fun processTags(tags: ULongArray?): ULongArray?
}
