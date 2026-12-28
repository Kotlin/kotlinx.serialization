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

    // 'apiCheck' is a stub task that keeps the name of the former BCV plugin task.
    // Excluding 'apiCheck' ('-x apiCheck') skips all ABI validation tasks.
    tasks.register("apiCheck") {
        group = "verification"
        description = "Checks the public API (ABI) of this project against the reference dump."
        dependsOn("checkKotlinAbi")
    }
    val apiCheckExcluded = gradle.startParameter.excludedTaskNames.any {
        it == "apiCheck" || it.endsWith(":apiCheck")
    }
    tasks.matching { it.name == "checkKotlinAbi" || it.name == "internalDumpKotlinAbi" }
        .configureEach { onlyIf("'apiCheck' task is not excluded") { !apiCheckExcluded } }
}
