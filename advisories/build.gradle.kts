import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.SourcesJar

// A module of its own, with no runtime dependencies, because every build that applies the plugin gets them on its build
// classpath. The other plugins' artifact brings the Kotlin Gradle plugin, which would raise the Kotlin version of a build
// that is behind it. The settings it shares with that artifact are in the root project's allprojects block.
plugins {
  `kotlin-dsl`
  alias(libs.plugins.dokka)
  alias(libs.plugins.maven.publish)
}

val groupId = group.toString()
val artifactId = "pambrose-advisories-plugin"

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
    homepageLink.set("https://github.com/pambrose/pambrose-gradle-plugins")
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
  }

  publishToMavenCentral(automaticRelease = true)
  signAllPublications()
}
