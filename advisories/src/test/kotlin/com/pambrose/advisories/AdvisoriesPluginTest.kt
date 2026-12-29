package com.pambrose.advisories

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File

class AdvisoriesPluginTest : StringSpec() {
  init {
    "an affected library fails the build" {
      val build = Build().apply { projectAdvisories(advisory(ID, "< 1.1", "1.1"), other(1), other(2)) }

      build.fail().run {
        this shouldContain
          """
          com.example:lib:1.0 (:app)
            GHSA-aaaa-aaaa-aaaa, critical, fixed in 1.1: Summary text
            https://github.com/example/lib/security/advisories/GHSA-aaaa-aaaa-aaaa
          Checked 2 libraries in 1 module against GitHub's database and 3 advisories from 1 repository: 1 advisory applies
          No JVM libraries to check in: root project
          """.trimIndent()
        this shouldContain "1 advisory applies to what this build ships"
      }
    }

    "passes when no advisory applies" {
      Build().pass() shouldContain
        "Checked 2 libraries in 1 module against GitHub's database and 0 advisories from 1 repository: " +
        "no advisories apply"
    }

    "an advisory in GitHub's database alone fails the build" {
      Build().apply { databaseAdvisories(advisory(ID, "< 1.1", "1.1")) }.fail() shouldContain
        "$ID, critical, fixed in 1.1"
    }

    "a low advisory with no fixed version is listed" {
      Build().apply { projectAdvisories(advisory(ID, "< 1.1", "", "low")) }.pass().run {
        this shouldContain "$ID, low, no fixed version: Summary text"
        this shouldContain "1 advisory from 1 repository: 1 listed, no others apply"
      }
    }

    "says what couldn't be read" {
      Build().apply { projectAdvisories(advisory(ID, "All", "")) }.fail() shouldContain
        "It may not apply: its version range couldn't be read"
    }

    "an ignored advisory passes, with the reason" {
      Build("""ignore("$ID", "Only affects servers")""")
        .apply { projectAdvisories(advisory(ID, "< 1.1", "1.1")) }
        .pass()
        .run {
          this shouldContain "Ignored $ID in com.example:lib:1.0: Only affects servers"
          this shouldContain "1 ignored, no others apply"
        }
    }

    "an ignore that matches nothing passes, with a reminder" {
      Build("""ignore("$ID", "Only affects servers")""").pass() shouldContain
        "$ID matches nothing this build ships any more, so remove it from the advisories block"
    }

    "an ignore needs a reason" {
      Build("""ignore("$ID", " ")""").fail() shouldContain "ignore(\"$ID\") needs a reason"
    }

    "a library that isn't listed fails the build until the build says who publishes its advisories" {
      val unlisted = """implementation("com.new:thing:1.0")"""

      Build(dependency = unlisted).fail().run {
        this shouldContain "The check is incomplete"
        this shouldContain "repository(\"com.new:thing\", "
      }
      Build("""repository("com.new:thing")""", unlisted).pass() shouldContain "from 1 repository: no advisories apply"
      Build("""repository("com.new", "example/lib")""", unlisted).pass() shouldContain "from 1 repository"
    }

    "leaves an excluded project out, though it can't be resolved" {
      val build = Build("""exclude(":broken")""")
      build.project.module(
        ":broken",
        """
        plugins { `java-library` }
        dependencies { implementation("com.example:missing:1.0") }
        """.trimIndent(),
      )

      build.pass().run {
        this shouldContain "in 1 module"
        this shouldNotContain ":broken"
      }
    }

    "checks a library the build names" {
      val build = Build("""library("com.example:tool:1.0")""")
      build.projectAdvisories(advisory(ID, "< 1.1", "1.1", library = "com.example:tool"))

      build.fail().run {
        this shouldContain "com.example:tool:1.0 (build)"
        this shouldContain "Checked 3 libraries in 1 module"
      }
      Build("""library("com.example:tool")""").fail() shouldContain "com.example:tool"
    }

    "names every project that ships a library, and every advisory that applies to it" {
      val build = Build()
      build.project.module(
        ":web",
        """
        plugins { `java-library` }
        dependencies { implementation("com.example:lib:1.0") }
        """.trimIndent(),
      )
      build.projectAdvisories(advisory(ID, "< 1.1", "1.1", "low"), advisory("GHSA-bbbb-bbbb-bbbb", "< 2", "2"))

      build.fail().run {
        this shouldContain
          """
          com.example:lib:1.0 (:app, :web)
            GHSA-bbbb-bbbb-bbbb, critical, fixed in 2: Summary text
            https://github.com/example/lib/security/advisories/GHSA-bbbb-bbbb-bbbb
            GHSA-aaaa-aaaa-aaaa, low, fixed in 1.1: Summary text
          """.trimIndent()
        this shouldContain "in 2 modules"
        this shouldContain ": 2 advisories apply"
      }
    }

    "prints an advisory's text on one line, without control characters" {
      val build = Build().apply { projectAdvisories(advisory(ID, "< 1.1", "1.1", summary = "One\\n\\u001b[2Jtwo")) }

      build.fail() shouldContain "$ID, critical, fixed in 1.1: One [2Jtwo"
    }

    "fails when nothing ships, because then nothing was checked" {
      Build(dependency = "").fail() shouldContain "No shipped libraries were found"
    }

    "fails when gh can't be run, or isn't logged in" {
      Build().run {
        fail("-Padvisories.gh=${project.dir}/no-such-gh").run {
          this shouldContain "The check is incomplete"
          this shouldContain "no-such-gh"
        }
        gh.writeText("#!/bin/sh\necho 'run: gh auth login' >&2\nexit 4\n")
        fail().run {
          this shouldContain "The check is incomplete"
          this shouldContain "gh auth login"
        }
      }
    }

    "reuses the configuration cache and still asks again" {
      val build = Build()
      build.pass("--configuration-cache") shouldContain "no advisories apply"

      build.projectAdvisories(advisory(ID, "< 1.1", "1.1"))

      build.fail("--configuration-cache").run {
        this shouldContain "Reusing configuration cache"
        this shouldContain "1 advisory applies"
      }
    }

    "checks every project with configure on demand" {
      Build().apply { projectAdvisories(advisory(ID, "< 1.1", "1.1")) }
        .fail("-Dorg.gradle.configureondemand=true") shouldContain "com.example:lib:1.0 (:app)"
    }

    "fails when configure on demand leaves a project out, which running the task by its path does" {
      val build = Build()
      build.project.build(
        """
        plugins {
          `java-library`
          id("com.pambrose.advisories")
        }
        advisories { repository("com.example", "example/lib") }
        dependencies { implementation("com.example:core:1.0") }
        """.trimIndent(),
      )

      build.project.runner(":advisories", "-Padvisories.gh=${build.gh}", "-Dorg.gradle.configureondemand=true")
        .buildAndFail().output shouldContain "Gradle hasn't configured :app, so there is no telling what it ships"
    }
  }

  /**
   * A build whose `:app` module ships `com.example:lib:1.0`, which ships `com.example:core:1.0`, both published by
   * example/lib, unless [dependency] says otherwise. Its `gh` is a script that prints what the test gives it.
   */
  private class Build(
    configuration: String = "",
    dependency: String = """implementation("com.example:lib:1.0")""",
  ) {
    val project = TestProject()
    val gh: File = project.dir.resolve("gh")

    init {
      project.library("com.example:core:1.0")
      project.library("com.example:lib:1.0", "com.example:core:1.0")
      project.library("com.new:thing:1.0", "com.example:core:1.0")
      project.build(
        """
        plugins { id("com.pambrose.advisories") }
        advisories {
          repository("com.example", "example/lib")
          $configuration
        }
        """.trimIndent(),
      )
      project.module(":app", "plugins { `java-library` }\ndependencies { $dependency }\n")
      databaseAdvisories()
      projectAdvisories()
      gh.writeText(
        """
        #!/bin/sh
        case "$*" in
          "api -X GET /advisories "*) cat "${project.dir}/database.json" ;;
          "api repos/example/lib/security-advisories"*) cat "${project.dir}/project.json" ;;
          *) echo "gh: Not Found (HTTP 404)" >&2; exit 1 ;;
        esac
        """.trimIndent(),
      )
      gh.setExecutable(true)
    }

    fun databaseAdvisories(vararg json: String) = write("database.json", json)

    fun projectAdvisories(vararg json: String) = write("project.json", json)

    fun pass(vararg arguments: String): String = runner(arguments).build().output

    fun fail(vararg arguments: String): String = runner(arguments).buildAndFail().output

    private fun runner(arguments: Array<out String>) = project.runner("advisories", "-Padvisories.gh=$gh", *arguments)

    private fun write(
      file: String,
      json: Array<out String>,
    ) = project.dir.resolve(file).writeText(json.joinToString(",", "[", "]"))
  }

  private companion object {
    const val ID = "GHSA-aaaa-aaaa-aaaa"

    fun advisory(
      id: String,
      range: String,
      patched: String,
      severity: String = "critical",
      library: String = "com.example:lib",
      summary: String = "Summary text",
    ) = """
      {
        "ghsa_id": "$id", "severity": "$severity", "summary": "$summary", "withdrawn_at": null,
        "html_url": "https://github.com/example/lib/security/advisories/$id",
        "vulnerabilities": [{
          "package": { "ecosystem": "maven", "name": "$library" },
          "vulnerable_version_range": "$range", "patched_versions": "$patched"
        }]
      }
      """

    fun other(number: Int) = advisory("GHSA-$number", "< 0.$number", "0.$number")
  }
}
