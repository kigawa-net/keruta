
plugins {
    id("kmp")
    id("serialize")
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
            customField("types", "keruta-kidi-kidi-usecase.d.mts")
        }
    }
    sourceSets["commonMain"].dependencies {
        api(project(":kidi:kidi-domain"))
    }
    sourceSets["commonTest"].dependencies {
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:${Version.KOTLINX_COROUTINES}")
    }
    sourceSets["jvmMain"].dependencies {}
}
