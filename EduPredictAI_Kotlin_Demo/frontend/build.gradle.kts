plugins { kotlin("multiplatform") }

import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsRootExtension

rootProject.plugins.withType<org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsRootPlugin> {
    rootProject.the<NodeJsRootExtension>().apply {
        download = false
        nodeVersion = "26.13.0"
    }
}

kotlin {
    js(IR) {
        browser {
            commonWebpackConfig { outputFileName = "edupredict.js" }
        }
        binaries.executable()
    }
}
