plugins {
    java
    application
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(libs.aws.cdk.lib)
    implementation(libs.constructs)

    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation(libs.assertj.core)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass = "com.fleet.infra.FleetInfraApp"
}

// npm is npm.cmd on Windows.
val npm = if (System.getProperty("os.name").lowercase().contains("windows")) "npm.cmd" else "npm"

val buildFrontend by tasks.registering(Exec::class) {
    description = "Builds the React app that the Web stack uploads to S3 (run `npm ci` in frontend/ once first)."
    val frontend = rootProject.file("frontend")
    workingDir = frontend
    commandLine(npm, "run", "build")
    inputs.dir(frontend.resolve("src"))
    inputs.dir(frontend.resolve("public"))
    inputs.files(
        frontend.resolve("package.json"),
        frontend.resolve("package-lock.json"),
        frontend.resolve("index.html"),
        frontend.resolve("vite.config.ts"),
    )
    outputs.dir(frontend.resolve("dist"))
}

// `cdk synth/diff/deploy` runs this task (see cdk.json): build the API jar and the frontend first,
// then synthesise from the repository root so asset paths ("backend", "frontend/dist") resolve.
tasks.named<JavaExec>("run") {
    dependsOn(":backend:bootJar", buildFrontend)
    workingDir = rootProject.projectDir
}

tasks.test {
    useJUnitPlatform()
}
