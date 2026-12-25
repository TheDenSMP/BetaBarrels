plugins {
    id("java")
    id("com.gradleup.shadow") version "9.6.1"
    id("checkstyle")
    id("com.diffplug.spotless") version "8.9.0"
}

group = "com.densmp"
version = "1.0.0"

repositories {
    maven("https://repo.bristermitten.me/public")
    maven("https://repo.bristermitten.me/snapshots")
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")

    val mittenLibVersion = "7.1.0-SNAPSHOT"
    implementation("me.bristermitten:mittenlib-core:$mittenLibVersion")
    annotationProcessor("me.bristermitten:mittenlib-annotation-processor:$mittenLibVersion")

    testImplementation("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    testImplementation("org.junit.jupiter:junit-jupiter:5.8.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // Paper brings its own at runtime
    testRuntimeOnly("org.xerial:sqlite-jdbc:3.49.1.0")
}

// A plugin for scripts/verify-migration.sh, never installed on the live server
val verify: SourceSet by sourceSets.creating

dependencies {
    "verifyCompileOnly"("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

tasks {
    withType<JavaCompile>().configureEach {
        options.compilerArgs.add("-parameters")
    }

    test {
        useJUnitPlatform()
        testLogging {
            events("failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }

    val verifyJar by registering(Jar::class) {
        archiveBaseName.set("DenBarrelsVerify")
        archiveVersion.set("")
        from(verify.output)
    }

    build {
        dependsOn(verifyJar)
    }

    shadowJar {
        archiveClassifier.set("")
        archiveVersion.set("")
        archiveBaseName.set("DenBarrels")
    }
}

checkstyle {
    toolVersion = "10.12.5"
    configFile = file("${project.rootDir}/config/checkstyle/checkstyle.xml")
    isIgnoreFailures = false
    maxWarnings = 0
}

tasks.withType<Checkstyle>().configureEach {
    exclude("**/build/generated/**")
}

spotless {
    java {
        importOrder()
        removeUnusedImports()
        googleJavaFormat()
        formatAnnotations()
    }
}
