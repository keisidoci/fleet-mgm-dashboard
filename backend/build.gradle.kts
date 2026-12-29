plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
}

group = "com.fleet"
version = "0.0.1"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation(platform(libs.aws.sdk.bom))
    implementation(libs.aws.dynamodb.enhanced)

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// One executable jar with a fixed name: the Dockerfile copies build/libs/app.jar.
tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
    archiveFileName = "app.jar"
}

tasks.named<Jar>("jar") {
    enabled = false
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    // Local development always runs against DynamoDB Local (see docker-compose.yml).
    systemProperty("spring.profiles.active", "local")
}

tasks.test {
    useJUnitPlatform()
    // Rancher Desktop exposes Docker on ~/.rd/docker.sock instead of /var/run/docker.sock.
    // Point Testcontainers at it when no DOCKER_HOST is set (no effect on Docker Desktop, CI or Windows).
    val rancherSocket = File(System.getProperty("user.home"), ".rd/docker.sock")
    if (System.getenv("DOCKER_HOST") == null && rancherSocket.exists()) {
        environment("DOCKER_HOST", "unix://${rancherSocket.absolutePath}")
        environment("TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE", "/var/run/docker.sock")
    }
}
