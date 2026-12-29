package com.pambrose.advisories

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class GhCliTest : StringSpec() {
  init {
    "asks GitHub's database about 100 libraries at a time" {
      val calls = mutableListOf<List<String>>()
      val gh =
        GhCli { arguments ->
          calls += arguments
          ok("[]")
        }

      gh.databaseAdvisories((1..250).map { Library("g", "lib$it", "1.$it") }) shouldBe emptyList()

      calls shouldHaveSize 3
      calls[0].dropLast(1) shouldContainExactly
        listOf("api", "-X", "GET", "/advisories", "--paginate", "-f", "ecosystem=maven", "-f", "per_page=100", "-f")
      calls[0].last().split(",").run {
        first() shouldBe "affects=g:lib1@1.1"
        last() shouldBe "g:lib100@1.100"
      }
      calls[2].last().split(",").run {
        first() shouldBe "affects=g:lib201@1.201"
        last() shouldBe "g:lib250@1.250"
      }
    }

    "reads the database's advisories" {
      val json =
        """
        [{
          "ghsa_id": "GHSA-j78m-9g88-c867", "severity": "high", "summary": "JWT vulnerable to memory exhaustion",
          "html_url": "https://github.com/advisories/GHSA-j78m-9g88-c867", "type": "reviewed", "withdrawn_at": null,
          "vulnerabilities": [{
            "package": { "ecosystem": "maven", "name": "io.jsonwebtoken:jjwt-impl" },
            "vulnerable_version_range": "<= 0.13.0", "first_patched_version": null, "vulnerable_functions": []
          }]
        }, {
          "ghsa_id": "GHSA-642r-3gj9-2pj5", "severity": "high", "summary": "Duplicate", "html_url": "https://x",
          "type": "unreviewed", "withdrawn_at": "2026-10-01T00:00:00Z",
          "vulnerabilities": [{
            "package": { "ecosystem": "maven", "name": "a:b" },
            "vulnerable_version_range": "< 2.0", "first_patched_version": "2.0"
          }]
        }]
        """

      GhCli { ok(json) }.databaseAdvisories(listOf(LIBRARY)) shouldContainExactly
        listOf(
          Advisory(
            "GHSA-j78m-9g88-c867",
            Severity.HIGH,
            "JWT vulnerable to memory exhaustion",
            "https://github.com/advisories/GHSA-j78m-9g88-c867",
            listOf(AffectedPackage("io.jsonwebtoken:jjwt-impl", "<= 0.13.0", null)),
            reviewed = true,
          ),
          Advisory(
            "GHSA-642r-3gj9-2pj5",
            Severity.HIGH,
            "Duplicate",
            "https://x",
            listOf(AffectedPackage("a:b", "< 2.0", "2.0")),
            withdrawn = true,
          ),
        )
    }

    "reads a project's advisories" {
      var call = emptyList<String>()
      val json =
        """
        [{
          "ghsa_id": "GHSA-79c7-9m5j-vqqv", "severity": "low", "summary": "Crafted data", "html_url": "https://y",
          "state": "published", "withdrawn_at": null,
          "vulnerabilities": [{
            "package": { "ecosystem": "maven", "name": "org.postgresql:postgresql" },
            "vulnerable_version_range": "<=42.7.14", "patched_versions": "42.7.15"
          }]
        }]
        """
      val gh =
        GhCli { arguments ->
          call = arguments
          ok(json)
        }

      gh.projectAdvisories("pgjdbc/pgjdbc").single().run {
        severity shouldBe Severity.LOW
        packages shouldContainExactly listOf(AffectedPackage("org.postgresql:postgresql", "<=42.7.14", "42.7.15"))
        reviewed shouldBe false
      }
      call shouldContainExactly
        listOf("api", "repos/pgjdbc/pgjdbc/security-advisories?state=published&per_page=100", "--paginate")
    }

    "leaves out other languages' packages, and keeps an ecosystem it doesn't know" {
      fun entry(ecosystem: String) =
        """{ "package": { "ecosystem": $ecosystem, "name": "p" }, "vulnerable_version_range": "< 1" }"""
      val others = listOf("npm", "pip", "rubygems", "nuget", "composer", "go", "rust", "actions", "PECL", "c++")
      val kept = listOf("\"maven\"", "\"other\"", "\"\"", "null", "\"jetty\"")

      packages(others.map { entry("\"$it\"") }) shouldBe emptyList()
      packages(kept.map { entry(it) }) shouldHaveSize kept.size
    }

    "an advisory with nothing filled in is kept, to be looked at" {
      packages(emptyList()) shouldContainExactly listOf(AffectedPackage(null, null, null))
      packages(listOf("{}")) shouldContainExactly listOf(AffectedPackage(null, null, null))

      val json = """[{ "ghsa_id": "GHSA-1", "severity": null, "summary": null }]"""
      GhCli { ok(json) }.projectAdvisories("x/y").single().run {
        severity shouldBe Severity.UNKNOWN
        summary shouldBe ""
        url shouldBe ""
        packages shouldContainExactly listOf(AffectedPackage(null, null, null))
      }
    }

    "looks up one advisory, or finds that the database doesn't have it" {
      val json = """{ "ghsa_id": "GHSA-1", "severity": "moderate", "type": "reviewed", "vulnerabilities": [] }"""
      GhCli { ok(json) }.databaseAdvisory("GHSA-1")!!.run {
        reviewed shouldBe true
        severity shouldBe Severity.UNKNOWN
      }
      GhCli { arguments ->
        arguments shouldContainExactly listOf("api", "/advisories/GHSA-2")
        GhResult(1, """{"message":"Not Found"}""", "gh: Not Found (HTTP 404)")
      }.databaseAdvisory("GHSA-2") shouldBe null
    }

    "a call that fails, or whose reply isn't what it should be, leaves the check incomplete" {
      val failures =
        mapOf(
          GhResult(1, "", "gh: Not Found (HTTP 404)") to "HTTP 404",
          GhResult(1, "", "gh: API rate limit exceeded (HTTP 403)") to "HTTP 403",
          GhResult(1, "", "error connecting to api.github.com") to "error connecting",
          GhResult(4, "", "To get started with GitHub CLI, please run:  gh auth login") to "run gh auth login",
          GhResult(0, "not json", "") to "couldn't be read",
          GhResult(0, "", "") to "couldn't be read",
          GhResult(0, """{"message": "hello"}""", "") to "couldn't be read",
          GhResult(0, """[{"severity": "high"}]""", "") to "couldn't be read",
          GhResult(0, """["text"]""", "") to "couldn't be read",
          // Pages that weren't joined into one reply
          GhResult(0, """[{"ghsa_id": "GHSA-1"}][{"ghsa_id": "GHSA-2"}]""", "") to "couldn't be read",
        )
      failures.forEach { (result, expected) ->
        withClue(result) {
          shouldThrow<IncompleteCheckException> { GhCli { result }.projectAdvisories("x/y") }.message!!.run {
            this shouldContain "repos/x/y/security-advisories"
            this shouldContain expected
          }
          shouldThrow<IncompleteCheckException> {
            GhCli { result }.databaseAdvisories(listOf(LIBRARY))
          }.message shouldContain expected
        }
      }
      shouldThrow<IncompleteCheckException> {
        GhCli { GhResult(1, "", "gh: Server Error (HTTP 500)") }.databaseAdvisory("GHSA-1")
      }.message shouldContain "HTTP 500"
    }
  }

  private fun ok(output: String) = GhResult(0, output, "")

  private fun packages(vulnerabilities: List<String>) =
    GhCli { ok("""[{ "ghsa_id": "GHSA-1", "vulnerabilities": [${vulnerabilities.joinToString()}] }]""") }
      .projectAdvisories("x/y")
      .single()
      .packages

  private companion object {
    val LIBRARY = Library("a", "b", "1.0")
  }
}
