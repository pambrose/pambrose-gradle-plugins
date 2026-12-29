import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.SourcesJar
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.gradle.plugins.signing.Sign

// A module of its own, with no runtime dependencies, because every build that applies the plugin gets them on its build
// classpath. The other plugins' artifact brings the Kotlin Gradle plugin, which would raise the Kotlin version of a build
// that is behind it.
plugins {
  `kotlin-dsl`
  alias(libs.plugins.dokka)
  alias(libs.plugins.maven.publish)
}

val groupId = group.toString()
val artifactId = "pambrose-advisories-plugin"
val githubUrl = "https://github.com/pambrose/pambrose-gradle-plugins"

findProperty("overrideVersion")?.toString()?.let { version = it }

repositories {
  mavenCentral()
}

dependencies {
  testImplementation(libs.kotest.runner.junit5)
  testImplementation(libs.kotest.assertions.core)
  testImplementation(libs.mockk)
}

kotlin {
  jvmToolchain(libs.versions.jvm.get().toInt())
}

tasks.test {
  useJUnitPlatform()
  testLogging {
    events = setOf(TestLogEvent.PASSED, TestLogEvent.SKIPPED, TestLogEvent.FAILED, TestLogEvent.STANDARD_ERROR)
    exceptionFormat = TestExceptionFormat.FULL
    showStandardStreams = false
  }
}

gradlePlugin {
  plugins {
    create("AdvisoriesPlugin") {
      id = "$groupId.advisories"
      implementationClass = "$groupId.advisories.AdvisoriesPlugin"
    }
  }
}

dokka {
  moduleName.set(artifactId)
  pluginsConfiguration.html {
    homepageLink.set(githubUrl)
    footerMessage.set(artifactId)
  }
}

mavenPublishing {
  configure(
    com.vanniktech.maven.publish.GradlePlugin(
      javadocJar = JavadocJar.Dokka("dokkaGeneratePublicationHtml"),
      sourcesJar = SourcesJar.Sources(),
    ),
  )
  coordinates(groupId, artifactId, version.toString())

  pom {
    name.set(artifactId)
    description.set("Checks the libraries a Gradle build ships against security advisories")
    url.set(githubUrl)
    licenses {
      license {
        name.set("Apache License 2.0")
        url.set("https://www.apache.org/licenses/LICENSE-2.0")
      }
    }
    developers {
      developer {
        id.set("pambrose")
        name.set("Paul Ambrose")
        email.set("paul@pambrose.com")
      }
    }
    scm {
      connection.set("scm:git:git://github.com/pambrose/pambrose-gradle-plugins.git")
      developerConnection.set("scm:git:ssh://github.com/pambrose/pambrose-gradle-plugins.git")
      url.set(githubUrl)
    }
  }

  publishToMavenCentral(automaticRelease = true)
  signAllPublications()
}

// Skip signing when no GPG key is provided (e.g., local publishing)
tasks.withType<Sign>().configureEach {
  isEnabled = project.findProperty("signingInMemoryKey") != null
}

// Fix implicit dependency: plugin marker publications need explicit dependency on signing
tasks.withType<PublishToMavenRepository>().configureEach {
  dependsOn(tasks.withType<Sign>())
}

tasks.withType<PublishToMavenLocal>().configureEach {
  dependsOn(tasks.withType<Sign>())
}
