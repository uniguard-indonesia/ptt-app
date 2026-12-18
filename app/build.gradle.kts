/*
 * Copyright (C) 2014 Andrew Comminos
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

import org.gradle.api.plugins.BasePluginExtension

plugins {
    id("com.android.application")
}

repositories {
    mavenCentral()
    google()
}

// Local release signing (not in git); see signing.gradle.example.
val signingFile = rootProject.file("signing.gradle")
if (signingFile.exists()) apply(from = signingFile)

tasks.withType<JavaCompile>().configureEach {
    // TODO include deprecations at some point, but currently they are *many*
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-deprecation", "-Xlint:-dep-ann"))
}

extensions.configure<BasePluginExtension> {
    archivesName.set("ptt")
}

android {
    namespace = "com.uniguard.ptt_app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    // Need to enable this when defaultConfig below contains some custom BuildConfig
    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        minSdk = 24
        targetSdk = 37

        applicationId = "com.uniguard.ptt_app"
        versionCode = 30
        versionName = "2.0.7"

        buildConfigField("long", "TIMESTAMP", "${System.currentTimeMillis()}L")
        buildConfigField("String", "API_URL", "\"https://ptt.uniguard.co.id/api/\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions += "release"
    productFlavors {
        create("official") {
            dimension = "release"
            applicationId = "com.uniguard.ptt_app"
        }
        create("dev") {
            dimension = "release"
            applicationId = "com.uniguard.ptt_app.dev"
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        debug {
            versionNameSuffix = "-debug"
        }
    }

    lint {
        abortOnError = true
        // InvalidPackage is spongycastle-related
        disable += listOf("InvalidPackage", "MissingTranslation")
        explainIssues = true
        ignoreWarnings = false
        quiet = false
    }
}

// Every dev build gets a new, increasing version code, so a fresh one always installs over the last.
androidComponents {
    onVariants { variant ->
        if (variant.flavorName == "dev") {
            variant.outputs.forEach { output ->
                output.versionCode.set((System.currentTimeMillis() / 1000 / 60).toInt())
            }
        }
    }
}

dependencies {
    implementation(project(":libraries:humla"))
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation("androidx.fragment:fragment:1.9.2")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.2.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.11.1")
    implementation("androidx.lifecycle:lifecycle-livedata:2.11.1")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation("org.jsoup:jsoup:1.24.1")
    implementation("info.guardianproject.netcipher:netcipher:2.1.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.preference:preference:1.2.1")
    implementation("androidx.core:core-splashscreen:1.2.0")

    // Rest API
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("com.squareup.retrofit2:converter-gson:3.0.0")
    implementation("com.squareup.okhttp3:logging-interceptor:5.5.1")

    // Maps and Location
    implementation("com.google.android.gms:play-services-maps:20.1.0")
    implementation("com.google.maps.android:android-maps-utils:8.0.0")
    implementation("com.google.android.gms:play-services-location:21.4.0")

    implementation("com.google.code.gson:gson:2.15.0")

    implementation("com.google.android.play:app-update:2.1.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:5.5.1")
}
