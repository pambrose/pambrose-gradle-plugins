package com.pambrose.advisories

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.inspectors.forAll
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS

class AdvisoryCheckTest : StringSpec() {
  init {
    "the database's advisory for a shipped version applies, though its project lists nothing" {
      val github = github(database = listOf(advisory("GHSA-j78m-9g88-c867", JJWT.id, "<= 0.13.0")))

      check(github, JJWT).failing.single().run {
        library shouldBe JJWT
        advisory.id shouldBe "GHSA-j78m-9g88-c867"
        modules shouldBe setOf(":app")
        fixedIn shouldBe null
        note shouldBe null
      }
    }

    "a project's own advisory applies when the database doesn't have it" {
      val github =
        github(
          project =
            listOf(
              Advisory(
                "GHSA-m8xf-2cr7-77ph",
                Severity.CRITICAL,
                "PolymorphicTypeValidator bypass",
                "https://x",
                listOf(
                  AffectedPackage(DATABIND.id, ">= 2.10.0, <= 2.18.11", "2.18.12"),
                  AffectedPackage("tools.jackson.core:jackson-databind", ">= 3.0.0, <= 3.1.7", "3.1.8"),
                  AffectedPackage(DATABIND.id, ">= 2.19.0, <= 2.21.7", "2.21.8"),
                ),
              ),
            ),
        )

      check(github, DATABIND).failing.single().run {
        library shouldBe DATABIND
        fixedIn shouldBe "2.21.8"
      }
    }

    "a match is dropped when the database's reviewed entry covers the library but not this version" {
      val github = github(project = listOf(advisory("GHSA-735f-pc8j-v9w8", PROTOBUF.id, "<4.28.2", "3.25.5, 4.28.2")))
      every { github.databaseAdvisory("GHSA-735f-pc8j-v9w8") } returns
        advisory("GHSA-735f-pc8j-v9w8", PROTOBUF.id, "< 3.25.5", "3.25.5").copy(reviewed = true)

      check(github, PROTOBUF).failing.shouldBeEmpty()
    }

    "a match stands when the database's entry leaves the library out or isn't reviewed" {
      val project = advisory("GHSA-2m67-wjpj-xhg9", JACKSON.id, ">= 2.19.0, < 2.21.2", "2.21.2")
      listOf(
        advisory(project.id, "tools.jackson.core:jackson-core", "< 3.1.1").copy(reviewed = true),
        advisory(project.id, JACKSON.id, "< 2.0"),
      ).forEach { entry ->
        val github = github(project = listOf(project))
        every { github.databaseAdvisory(project.id) } returns entry

        check(github, JACKSON).failing.map { it.advisory.id } shouldBe listOf(project.id)
      }
    }

    "one advisory from both sources is one match, with the higher severity and what either says fixes it" {
      val github =
        github(
          database = listOf(advisory("GHSA-1", JACKSON.id, "< 2.22", severity = Severity.HIGH)),
          project = listOf(advisory("GHSA-1", JACKSON.id, "< 2.22", "2.22", Severity.CRITICAL)),
        )

      check(github, JACKSON).failing.single().run {
        advisory.severity shouldBe Severity.CRITICAL
        fixedIn shouldBe "2.22"
      }
      verify(exactly = 0) { github.databaseAdvisory(any()) }
    }

    "the database's severity counts even when its entry is for another library" {
      val github = github(project = listOf(advisory("GHSA-1", JACKSON.id, "< 99", severity = Severity.LOW)))
      every { github.databaseAdvisory("GHSA-1") } returns
        advisory("GHSA-1", "tools.jackson.core:jackson-core", "< 3.1").copy(reviewed = true)

      check(github, JACKSON).failing.map { it.advisory.severity } shouldBe listOf(Severity.HIGH)
    }

    "asks the database about a multiplatform library by both its names" {
      val jvm = Library("com.fasterxml.jackson.core", "thing-jvm", "1.0")
      val root = jvm.copy(name = "thing")
      val github = github()
      every { github.databaseAdvisories(match { it.containsAll(listOf(jvm, root)) }) } returns
        listOf(advisory("GHSA-1", root.id, "< 2"))

      check(github, jvm).run {
        failing.map { it.library } shouldBe listOf(jvm)
        this.libraries shouldBe 1
      }
    }

    "a low or medium advisory with no fixed version is listed, and any other fails" {
      listOf(Severity.LOW, Severity.MEDIUM).forEach {
        fixedIn("", it).run {
          failing.shouldBeEmpty()
          listed.map { match -> match.library } shouldBe listOf(POSTGRES)
        }
        fixedIn("42.7.16", it).failing.map { match -> match.fixedIn } shouldBe listOf("42.7.16")
      }
      listOf(Severity.HIGH, Severity.CRITICAL, Severity.UNKNOWN).forEach {
        fixedIn("", it).failing.map { match -> match.library } shouldBe listOf(POSTGRES)
      }
    }

    "a fixed version that can't be read is still a fix, so a low advisory with one fails" {
      listOf("42.7.x", "42.7.2").forEach {
        fixedIn(it, Severity.LOW).failing.map { match -> match.fixedIn } shouldBe listOf(it)
      }
      fixedIn("None", Severity.LOW).listed.map { match -> match.fixedIn } shouldBe listOf(null)
    }

    "an ignored advisory doesn't fail, and an ignore that matches nothing is reported" {
      val github = github(database = listOf(advisory("GHSA-1", JACKSON.id, "< 99")))

      check(github, JACKSON, ignored = mapOf("GHSA-1" to "why", "GHSA-2" to "gone")).run {
        failing.shouldBeEmpty()
        ignored.map { it.advisory.id } shouldBe listOf("GHSA-1")
        unusedIgnores shouldBe setOf("GHSA-2")
      }
    }

    "a library shipped at two versions matches only at the affected one, with its modules" {
      val old = Library("a", "b", "1.0")
      val new = Library("a", "b", "2.0")
      val affected = advisory("GHSA-1", "a:b", "< 2.0", "2.0")
      val shipped = mapOf(old to setOf(":old", ":older"), new to setOf(":new"))

      listOf(github(database = listOf(affected)), github(project = listOf(affected))).forEach { github ->
        AdvisoryCheck(github, LIST, emptyMap()).run(shipped).failing.single().run {
          library shouldBe old
          modules shouldBe setOf(":old", ":older")
        }
      }
    }

    "an advisory whose range or name can't be read is a match that says so" {
      check(github(project = listOf(advisory("GHSA-1", JACKSON.id, "All"))), JACKSON).failing.single().note shouldBe
        "its version range couldn't be read"
      check(github(project = listOf(advisory("GHSA-1", null, "< 99"))), JACKSON).failing.single().note shouldBe
        "its library name couldn't be read"
      check(github(project = listOf(advisory("GHSA-1", null, "< 1"))), JACKSON).failing.shouldBeEmpty()
      check(github(project = listOf(advisory("GHSA-1", "x:y", "All"))), JACKSON).failing.shouldBeEmpty()
    }

    "an entry that is only a version doesn't reach back over the releases of another entry" {
      fun affected(
        version: String,
        vararg entries: Pair<String, String>,
      ): Boolean {
        val library = JACKSON.copy(version = version)
        val packages = entries.map { (range, patched) -> AffectedPackage(library.id, range, patched) }
        return check(github(project = listOf(advisory("GHSA-1", null, "").copy(packages = packages))), library)
          .failing.isNotEmpty()
      }

      // Vert.x's GHSA-2vhw-4xwj-r38v, which isn't about 4.x
      val vertx = arrayOf(">= 5.0.0, <= 5.1.8" to "5.1.10", "5.2.0" to "5.2.1")
      listOf("4.5.32", "5.1.10", "5.2.1").forAll { affected(it, *vertx) shouldBe false }
      listOf("5.1.8", "5.2.0").forAll { affected(it, *vertx) shouldBe true }

      // Netty's GHSA-p9jm-q85p-7mcp
      val netty = arrayOf("4.1.135.Final" to "4.1.136.Final", "4.2.15.Final" to "4.2.16.Final")
      listOf("4.1.136.Final", "4.2.16.Final").forAll { affected(it, *netty) shouldBe false }
      listOf("4.1.134.Final", "4.2.14.Final").forAll { affected(it, *netty) shouldBe true }

      // Its own fixed version, mistyped, isn't another entry
      affected("2.21.0", "2.22.0" to "2.21.1") shouldBe true
    }

    "the database's word that a version is affected is taken when its range can't be read here" {
      check(github(database = listOf(advisory("GHSA-1", JACKSON.id, "All"))), JACKSON).failing.single().note shouldBe
        "its version range couldn't be read"
    }

    "a library whose range can be read doesn't hide another whose range can't" {
      val both =
        advisory("GHSA-1", JACKSON.id, "< 99").run {
          copy(packages = packages + AffectedPackage(DATABIND.id, "All", null))
        }

      check(github(database = listOf(both)), JACKSON, DATABIND, POSTGRES).failing.map { it.library to it.note } shouldBe
        listOf(JACKSON to null, DATABIND to "its version range couldn't be read")
    }

    "a project's match stands when the database's own range includes the version" {
      val project = advisory("GHSA-1", JACKSON.id, "< 99")
      val github = github(project = listOf(project))
      every { github.databaseAdvisory("GHSA-1") } returns project.copy(reviewed = true)

      check(github, JACKSON).failing.map { it.advisory.id } shouldBe listOf("GHSA-1")
    }

    "looks an advisory up once, however many libraries it covers" {
      val both =
        advisory("GHSA-1", JACKSON.id, "< 99").run {
          copy(packages = packages + AffectedPackage(DATABIND.id, "< 99", null))
        }
      val github = github(project = listOf(both))

      check(github, JACKSON, DATABIND).failing.map { it.library } shouldBe listOf(JACKSON, DATABIND)
      verify(exactly = 1) { github.databaseAdvisory("GHSA-1") }
    }

    "an advisory that names none of the libraries asked about leaves the check incomplete" {
      shouldThrow<IncompleteCheckException> {
        check(github(database = listOf(advisory("GHSA-1", "x:y", "< 1"))), JACKSON)
      }.message shouldContain "GHSA-1"
    }

    "libraries that aren't listed stop the check before GitHub is asked anything" {
      val github = github()

      shouldThrow<IncompleteCheckException> {
        check(github, JACKSON, Library("new.one", "x", "1"), Library("new.two", "y", "2"))
      }.message!!.run {
        this shouldContain "new.one:x"
        this shouldContain "new.two:y"
        this shouldContain "repository(\"new.one:x\", "
      }
      verify(exactly = 0) { github.databaseAdvisories(any()) }
      verify(exactly = 0) { github.projectAdvisories(any()) }
    }

    "a call that fails leaves the check incomplete" {
      val github = github()
      every { github.projectAdvisories("x/shared") } throws IncompleteCheckException("no network")

      shouldThrow<IncompleteCheckException> { check(github, JACKSON) }.message shouldContain "no network"
    }

    "asks the database and the repositories at the same time" {
      val github = github()
      val repositoryAsked = CountDownLatch(1)
      every { github.projectAdvisories("x/shared") } answers {
        repositoryAsked.countDown()
        emptyList()
      }
      every { github.databaseAdvisories(any()) } answers {
        if (!repositoryAsked.await(5, SECONDS)) throw IncompleteCheckException("the repository wasn't asked meanwhile")
        emptyList()
      }

      check(github, JACKSON) shouldBe nothing()
    }

    "reads each repository once, and counts what it read" {
      val github = github(project = listOf(advisory("GHSA-1", "x:y", "< 1"), advisory("GHSA-2", "x:y", "< 1")))

      check(github, JACKSON, DATABIND, Library("none", "a", "1")) shouldBe
        nothing().copy(libraries = 3, repositories = 1, advisories = 2)
      verify(exactly = 1) { github.projectAdvisories("x/shared") }
    }

    "matches come worst first" {
      val github =
        github(
          project =
            listOf(
              advisory("GHSA-1", POSTGRES.id, "< 99", "99", Severity.LOW),
              advisory("GHSA-2", JACKSON.id, "< 99", "99", Severity.CRITICAL),
              advisory("GHSA-3", DATABIND.id, "< 99", "99", Severity.LOW),
            ),
        )

      check(github, POSTGRES, JACKSON, DATABIND).failing.map { it.advisory.id } shouldContainExactly
        listOf("GHSA-2", "GHSA-3", "GHSA-1")
    }
  }

  private fun check(
    github: GitHub,
    vararg libraries: Library,
    ignored: Map<String, String> = emptyMap(),
  ) = AdvisoryCheck(github, LIST, ignored).run(libraries.associateWith { setOf(":app") })

  // The result for a library with one advisory, of this severity and with these fixed versions
  private fun fixedIn(
    patched: String,
    severity: Severity,
  ) = check(github(project = listOf(advisory("GHSA-1", POSTGRES.id, "<=42.7.15", patched, severity))), POSTGRES)

  // A GitHub whose database returns the same for any libraries, and that has one repository
  private fun github(
    database: List<Advisory> = emptyList(),
    project: List<Advisory> = emptyList(),
  ) = mockk<GitHub> {
    every { databaseAdvisories(any()) } returns database
    every { databaseAdvisory(any()) } returns null
    every { projectAdvisories("x/shared") } returns project
  }

  private fun advisory(
    id: String,
    library: String?,
    range: String,
    patched: String? = null,
    severity: Severity = Severity.HIGH,
  ) = Advisory(id, severity, "Summary", "https://x/$id", listOf(AffectedPackage(library, range, patched)))

  private fun nothing() = CheckResult(emptyList(), emptyList(), emptyList(), emptySet(), 1, 1, 0)

  private companion object {
    val JJWT = Library("io.jsonwebtoken", "jjwt-impl", "0.12.6")
    val JACKSON = Library("com.fasterxml.jackson.core", "jackson-core", "2.21.1")
    val DATABIND = Library("com.fasterxml.jackson.core", "jackson-databind", "2.21.7")
    val PROTOBUF = Library("com.google.protobuf", "protobuf-java", "3.25.9")
    val POSTGRES = Library("org.postgresql", "postgresql", "42.7.15")
    val LIST =
      RepositoryList(
        listOf(JJWT, JACKSON, PROTOBUF, POSTGRES).associate { it.group to listOf("x/shared") } +
          mapOf("a" to listOf("x/shared"), "none" to emptyList()),
      )
  }
}
