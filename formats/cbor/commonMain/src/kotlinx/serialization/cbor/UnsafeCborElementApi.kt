/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */

package kotlinx.serialization.cbor

@MustBeDocumented
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.CLASS) // no direct targets, only argument to @SubclassOptInRequired
@RequiresOptIn(
    message = "The annotated property accesses a shared mutable state of otherwise immutable CborElement. " +
        "While reading it is safe, mutation of the returned value will result in a potential runtime errors and data loss. " +
        "Please make sure that the data will not be mutated, or element you're reading data from will no longer used.",
    level = RequiresOptIn.Level.ERROR
)
public annotation class UnsafeCborElementApi
