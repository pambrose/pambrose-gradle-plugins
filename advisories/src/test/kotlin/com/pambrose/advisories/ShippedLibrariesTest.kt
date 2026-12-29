package com.pambrose.advisories

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import org.gradle.api.GradleException
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.UnresolvedDependencyResult

class ShippedLibrariesTest : StringSpec() {
  init {
    val both = ":app com.example:direct:1.0\n:app com.example:transitive:2.0"

    "lists direct and transitive runtime libraries" {
      val project = project("""implementation("com.example:direct:1.0")""")

      project.runner("shippedLibraries").build()

      project.shipped() shouldBe both
    }

    "leaves out test and compile-only libraries, and other modules of the build" {
      val project =
        project(
          """
          implementation(project(":core"))
          compileOnly("com.example:compile:1.0")
          testImplementation("com.example:test:1.0")
          """,
        )
      project.library("com.example:compile:1.0")
      project.library("com.example:test:1.0")
      project.module(
        ":core",
        """
        plugins { `java-library` }
        dependencies { implementation("com.example:direct:1.0") }
        """.trimIndent(),
      )

      project.runner("shippedLibraries").build()

      project.shipped() shouldBe both
    }

    "lists a multiplatform module's JVM libraries" {
      val project = project("")
      project.module(
        ":multi",
        """
        plugins { kotlin("multiplatform") version "2.5.0" }
        kotlin {
          jvm()
          sourceSets.commonMain.dependencies { implementation("com.example:direct:1.0") }
        }
        """.trimIndent(),
      )

      project.runner("shippedLibraries").build()

      project.shipped("multi") shouldContain ":multi com.example:direct:1.0\n"
    }

    "writes an empty file for a project that ships nothing" {
      val project = project("")

      project.runner("shippedLibraries").build()

      project.shipped(".") shouldBe ""
    }

    "fails when a library can't be resolved" {
      val result = project("""implementation("com.example:missing:1.0")""").runner("shippedLibraries").buildAndFail()

      result.output shouldContain "Could not find com.example:missing:1.0"
      result.output shouldContain ":app:shippedLibraries"
    }

    // Gradle stops before this is reached, as the test above shows. It is here because leaving a library out silently
    // would let the check pass without it.
    "refuses a dependency graph with an unresolved library in it" {
      val unresolved =
        mockk<UnresolvedDependencyResult> {
          every { attempted.displayName } returns "com.example:missing:1.0"
          every { failure } returns IllegalStateException("not found")
        }
      val root = mockk<ResolvedComponentResult> { every { dependencies } returns setOf(unresolved) }

      shouldThrow<GradleException> { externalLibraries(root, ":app") }.message shouldContain
        "Could not resolve com.example:missing:1.0, which :app ships"
    }

    "fails when applied outside the root project" {
      val project = TestProject()
      project.build("")
      project.module(":app", """plugins { id("com.pambrose.advisories") }""")

      project.runner("help").buildAndFail().output shouldContain
        "Apply com.pambrose.advisories in the root project"
    }

    "reuses the configuration cache" {
      val project = project("""implementation("com.example:direct:1.0")""")

      project.runner("shippedLibraries", "--configuration-cache").build()
      val second = project.runner("shippedLibraries", "--configuration-cache").build()

      second.output shouldContain "Configuration cache entry reused"
      project.shipped() shouldBe both
    }

    "works with configure on demand" {
      val project = project("""implementation("com.example:direct:1.0")""")

      project.runner(":app:shippedLibraries", "-Dorg.gradle.configureondemand=true").build()

      project.shipped() shouldBe both
    }
  }

  /** A build whose `:app` module has [dependencies], with `direct` 1.0 depending on `transitive` 2.0 to choose from. */
  private fun project(dependencies: String) =
    TestProject().apply {
      library("com.example:direct:1.0", "com.example:transitive:2.0")
      library("com.example:transitive:2.0")
      module(":app", "plugins { `java-library` }\ndependencies {\n${dependencies.trimIndent()}\n}\n")
    }
}
