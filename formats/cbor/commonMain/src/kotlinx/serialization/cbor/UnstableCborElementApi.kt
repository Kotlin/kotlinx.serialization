/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */

package kotlinx.serialization.cbor

/**
 * Marks declarations constituting API to work with [CborElement]. The API is experimental, has some known design issues
 * and will change in the future. Compatibility with future versions of `kotlinx.serialization` is not guaranteed
 * and will be preserved on the best-effort basis.
 *
 * If you found issues or have any other feedback to share, please join the discussion in the project's
 * GitHub repository (https://github.com/Kotlin/kotlinx.serialization/discussions/3165), or file a new issue.
 */
@MustBeDocumented
@Target(AnnotationTarget.CLASS, AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.TYPEALIAS)
@RequiresOptIn(level = RequiresOptIn.Level.ERROR)
public annotation class UnstableCborElementApi