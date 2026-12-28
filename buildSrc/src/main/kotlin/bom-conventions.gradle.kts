/*
 * Copyright 2017-2024 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */

import org.gradle.kotlin.dsl.*
import org.jetbrains.kotlin.gradle.dsl.*

val bomProjectPath = ":kotlinx-serialization-bom"

pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
    kotlinExtension.sourceSets.matching { it.name == "jvmMain" }.configureEach {
        dependencies {
            api(project.dependencies.platform(project(bomProjectPath)))
        }
    }
}

pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
    dependencies {
        "api"(platform(project(bomProjectPath)))
    }
}
