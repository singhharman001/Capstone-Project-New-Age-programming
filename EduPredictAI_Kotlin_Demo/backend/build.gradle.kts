plugins {
    kotlin("jvm")
    application
    kotlin("plugin.serialization") version "2.1.10"
}
kotlin { jvmToolchain(21) }
application { mainClass.set("edu.edupredict.ApplicationKt") }
tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
}
dependencies {
    implementation("io.ktor:ktor-server-core-jvm:3.1.3")
    implementation("io.ktor:ktor-server-netty-jvm:3.1.3")
    implementation("io.ktor:ktor-server-content-negotiation-jvm:3.1.3")
    implementation("io.ktor:ktor-serialization-kotlinx-json-jvm:3.1.3")
    implementation("io.ktor:ktor-server-cors-jvm:3.1.3")
    implementation("ch.qos.logback:logback-classic:1.5.18")
    implementation("org.xerial:sqlite-jdbc:3.49.1.0")
}
