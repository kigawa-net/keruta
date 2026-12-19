
plugins {
    id("kmp")
}
kotlin {
    js {
        binaries.library()
        generateTypeScriptDefinitions()
        compilerOptions {
            moduleKind = org.jetbrains.kotlin.gradle.dsl.JsModuleKind.MODULE_ES
        }
        compilations["main"].packageJson {
            customField("type", "module")
            customField("types", "keruta-kidi-kidi-infra.d.mts")
        }
    }
    sourceSets["commonMain"].dependencies {
        api(project(":kidi:kidi-domain"))
        implementation("org.kotlincrypto.macs:hmac-sha2:${Version.KOTLINCRYPTO_HMAC_SHA2}")
        implementation("org.kotlincrypto.random:crypto-rand:${Version.KOTLINCRYPTO_CRYPTO_RAND}")
    }
    sourceSets["commonTest"].dependencies {
    }
    sourceSets["jvmMain"].dependencies {}
}
