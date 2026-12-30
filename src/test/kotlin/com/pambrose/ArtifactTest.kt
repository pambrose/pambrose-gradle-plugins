package com.pambrose

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File

/** Checks what every build that applies one of these plugins gets on its classpath along with it. */
class ArtifactTest : StringSpec() {
  init {
    "the artifact leaves the Kotlin version to the builds that apply its plugins" {
      val pom = File("build/publications/pluginMaven/pom-default.xml").readText()

      pom shouldContain "<artifactId>kotlinter-gradle</artifactId>"
      pom shouldNotContain "<artifactId>kotlin-gradle-plugin</artifactId>"
    }
  }
}
