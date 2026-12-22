/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */

import org.jetbrains.kotlin.gradle.dsl.KotlinBaseExtension
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") { enableAbiValidation() }
pluginManager.withPlugin("org.jetbrains.kotlin.jvm") { enableAbiValidation() }

fun enableAbiValidation() {
    @OptIn(ExperimentalAbiValidation::class)
    extensions.configure<KotlinBaseExtension>("kotlin") {
        abiValidation { }
    }
}
