// Root build configuration for morphe-patches-template

plugins {
    id("com.diffplug.spotless") version "8.12.0"
}

repositories {
    // Spotless resolves the formatter artifacts (Eclipse JDT) from here.
    mavenCentral()
}

// Code formatting. Run via the pre-commit hook (.githooks/pre-commit) on staged files only;
// see "Formatting" in README.md.
spotless {
    // Java: Eclipse JDT formatter with the exact profile the IDE's jdtls uses
    // (Eclipse built-in + jdtls defaults, 4-space indent, 120 cols). See the XML for details.
    java {
        target("extensions/*/src/**/*.java", "patches/src/**/*.java")
        eclipse().configFile("config/formatter/eclipse-java.xml")
    }
    // Kotlin: whitespace hygiene only. The IDE has no working Kotlin formatter right now
    // (kotlin-lsp isn't installed), and ktlint/ktfmt would restructure most files.
    // If kotlin-lsp gets fixed, swap this for ktlint("1.8.0") (reads .editorconfig) or similar.
    format("kotlin") {
        target("patches/src/**/*.kt", "extensions/*/src/**/*.kt", "*.gradle.kts", "*/*.gradle.kts", "extensions/*/*.gradle.kts")
        trimTrailingWhitespace()
        leadingTabsToSpaces(4)
        endWithNewline()
    }
}
