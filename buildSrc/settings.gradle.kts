/*
 * Copyright 2017-2026 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license.
 */

import java.io.*
import java.util.*

pluginManagement {
    includeBuild("../build-settings-logic")
}

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))

            overriddenKotlinVersion()?.also { overriddenVersion ->
                logger.info("Overriding Kotlin version in buildSrc: $overriddenVersion")
                version("kotlin", overriddenVersion)
            }
        }
    }
}

plugins {
    id("serialization-cache-redirector")
}

fun overriddenKotlinVersion(): String? {
    // The root gradle.properties is not visible to this build as Gradle properties
    val rootGradleProperties: Provider<Properties> = providers
        .fileContents(layout.rootDirectory.file("../gradle.properties"))
        .asText
        .map { content -> Properties().apply { load(StringReader(content)) } }
    fun rootGradleProperty(name: String): String? = rootGradleProperties.orNull?.getProperty(name)

    val kotlinRepoUrl: String? = providers.gradleProperty("kotlin_repo_url").orNull
    val repoVersion: String? = providers.gradleProperty("kotlin_version").orNull

    val bootstrap: String? = providers.gradleProperty("bootstrap").orNull
    val bootstrapVersion: String? = providers.gradleProperty("kotlin.version.snapshot").orNull

    val buildSnapshotTrain: String? = providers.gradleProperty("build_snapshot_train").orNull

    if (kotlinRepoUrl?.isNotEmpty() == true) {
        return repoVersion ?: rootGradleProperty("kotlin_version") ?: throw IllegalArgumentException("\"kotlin_version\" Gradle property should be defined")
    } else if (bootstrap != null) {
        return bootstrapVersion ?: rootGradleProperty("kotlin.version.snapshot") ?: throw IllegalArgumentException("\"kotlin.version.snapshot\" Gradle property should be defined")
    }
    if (buildSnapshotTrain?.isNotEmpty() == true) {
        return repoVersion ?: rootGradleProperty("kotlin_version") ?: throw IllegalArgumentException("\"kotlin_version\" should be defined when building with snapshot compiler")
    }
    return null
}
