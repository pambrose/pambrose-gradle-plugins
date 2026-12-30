package com.pambrose.advisories

import com.pambrose.advisories.Answer.NO
import com.pambrose.advisories.Answer.UNREADABLE
import com.pambrose.advisories.Answer.YES
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.inspectors.forAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

// The ranges and names are ones maintainers have published
class MatchingTest : StringSpec() {
  init {
    "reads one or two bounds" {
      check("2.21.7", ">= 2.19.0, <= 2.21.7", YES)
      check("2.21.8", ">= 2.19.0, <= 2.21.7", NO)
      check("2.18.9", ">= 2.19.0, <= 2.21.7", NO)
      check("1.330", "< 1.331", YES)
      check("1.331", "< 1.331", NO)
      check("4.2.16.Final", "<=4.1.136.Final", NO)
      check("4.2", "= 4.2.0", YES)
      check("4.2.1", "= 4.2.0", NO)
      check("2.0", "> 2.0", NO)
    }

    "reads signs and words" {
      check("4.4.0", "≥ 4.0.0 and ≤ 4.6.1", YES)
      check("4.6.2", "≥ 4.0.0 and ≤ 4.6.1", NO)
    }

    "reads intervals" {
      check("4.5.32", "[4.0.0,4.5.37]", YES)
      check("4.5.32", "[4.0.0,4.5.29],[5.0.0,5.1.4]", NO)
      check("5.0.11", "[4.3.4, 4.5.26] U [5.0.0, 5.0.11]", YES)
      check("5.0.0", "[4.0,5.0)", NO)
      check("4.0", "(4.0,5.0)", NO)
      check("1.0", "(,2.0]", YES)
      check("3.0", "[2.0,)", YES)
    }

    "doesn't guess at anything else" {
      // One limit per release line, which only a reader can tell apart
      check("4.2.1", "<= 4.2.12.Final, <=4.1.132.Final", UNREADABLE)
      check("2.18.0", "2.10.0 - 2.18.7", UNREADABLE)
      check("4.5.32", "[4.0.0,4.5.29] and more", UNREADABLE)
      check("4.5.32", "[4.0.0,latest]", UNREADABLE)
      check("4.5.32", "All", UNREADABLE)
      check("4.5.32", "", UNREADABLE)
      check("4.5.32", null, UNREADABLE)
      check("v1beta4-rev20261018-2.9.2", "< 2.0", UNREADABLE)
    }

    "doesn't take a range written with a hyphen, or a wildcard, for one version" {
      listOf("2.10.0-2.18.7", "10.0.0.alpha0-10.0.1", "<= 4.x", "1.2.*", "2.0+", "[4.0,4.x]", "<= 2.18.7 (LTS)")
        .forEach { check("2.15.0", it, UNREADABLE) }
    }

    "doesn't take a version with no sign for that one alone" {
      // GitHub's reviewers read these as 3.0.0 up to 3.1.0, and as everything before 4.1.136
      affects("3.0.0", "3.0.0", "3.1.0") shouldBe UNREADABLE
      affects("3.0.3", "3.0.0", "3.1.0") shouldBe UNREADABLE
      affects("3.1.0", "3.0.0", "3.1.0") shouldBe NO
      affects("4.1.134.Final", "4.1.135.Final", "4.1.136.Final") shouldBe UNREADABLE
      affects("4.1.136.Final", "4.1.135.Final", "4.1.136.Final") shouldBe NO
    }

    "doesn't take a version joined to words it doesn't know for one version" {
      listOf("4.2-and-later", "4.2-up", "4.2-upto-5", "4.2.upto.5.1", "4.2.Final-or-more", "<= 4.2-ish", "[4.0,4.2-up]")
        .forEach { check("4.5", it, UNREADABLE) }
      affects("4.5", "4.2-and-later", "4.3") shouldBe NO
      affects("4.5", "4.2-upto-5", "4.3") shouldBe UNREADABLE
      affects("4.5", "All", "4.2-or-later") shouldBe UNREADABLE
    }

    "reads the qualifiers versions really have, with a separator or without" {
      listOf(
        "2.0.0-incubating",
        "2.0.0.SP1",
        "2.0-SR3",
        "2.0.0.0-ee",
        "2.0b2",
        "2.0Final",
        "2.0-jre-SNAPSHOT",
        "2.0-ga4",
        "2.0.0.202401111512-r",
        // Jetty's end in the date of the build, and Jenkins plugins' in its commit
        "2.0.v20210224",
        "2.0.v3039470161a_d",
      ).forEach {
        check("1.9", "< $it", YES)
        check("2.1", "<= $it", NO)
      }
      check("2.0", "<= 2.0Final", YES)
    }

    "a pre-release comes before its release" {
      check("1.3.0-beta", "< 1.3.0", YES)
      check("1.3.0", "< 1.3.0", NO)
      check("2.0-rc.7", ">= 2.0.0-alpha-1, < 2.0-rc.8", YES)
      check("2.0-rc.8", ">= 2.0.0-alpha-1, < 2.0-rc.8", NO)
      check("2.0-rc.13", "< 2.0-rc.8", NO)
      check("10.0.0.beta2", "< 10.0.0", YES)
      check("2.0-alpha3", "< 2.0-beta1", YES)
      check("2.0-M5", "< 2.0-RC1", YES)
      check("2.0-CR2", "< 2.0-M7", NO)
      check("2.0-CR2", "< 2.0-RC3", YES)
      check("2.0-rc", "< 2.0-rc.1", YES)
    }

    "qualifiers that don't change a version's place are ignored, and others can't be compared" {
      check("4.2.22.Final", "< 4.2.22", NO)
      check("33.8.0-android", "< 33.8.0-jre", NO)
      check("9.4.38.v20210224", "<= 9.4.38", YES)
      check("1.0", "< 1.0.SP1", UNREADABLE)
      check("1.0-1", "<= 1.0", UNREADABLE)
      check("1.1", "< 1.0.SP1", NO)
      check("2.0-SNAPSHOT", "< 2.0-RC1", UNREADABLE)
      check("2.0-rc.1", "< 2.0-rc.1-hotfix", UNREADABLE)
    }

    "the fixed versions decide when the range has no upper limit or can't be read" {
      listOf(">= 2.0", "[2.0,)", "All", null).forAll { range ->
        affects("3.1", range, "2.8.4, 3.1") shouldBe NO
        affects("2.9", range, "2.8.4, 3.1") shouldNotBe NO
        affects("3.1", range, "") shouldNotBe NO
      }
      affects("4.2.23.Final", "<= 4.2.21.Final, <= 4.1.141.Final", ">= 4.2.22.Final, >) 4.1.142.Final") shouldBe NO
      affects("4.5.40", "[4.0.0,", "{4.5.30,5.1.5}") shouldBe UNREADABLE
    }

    "fixed versions don't settle a range that can't be read but mentions this version or a later one" {
      affects("4.2.5", "<= 4.2.12, <= 4.1.132", "4.1.133") shouldBe UNREADABLE
      affects("2.18.0", "2.10.0-2.18.7", "2.17.3") shouldBe UNREADABLE
      affects("2.18.7", "2.10.0-2.18.7", "2.17.3") shouldBe UNREADABLE
      affects("2.18.8", "2.10.0-2.18.7", "2.17.3, 2.18.8") shouldBe NO
      affects("2.18.8", "before 2.18.8", "2.18.8") shouldBe NO
      affects("9.4.40", "before 9.4.38.v20210224", "9.4.39") shouldBe NO
      listOf("4.x", "4.2.x", "4.2.*", "4.2.+", "<= 5, <= 4.1.132", "4.2+").forAll {
        affects("4.2.5", it, "4.1.133") shouldBe UNREADABLE
      }
      affects("5.0", "4.2+", "4.1.133") shouldBe UNREADABLE
    }

    "reads a pre-release in a range that can't be read, or written without a separator" {
      val range = "<=9.4.50, <=10.013, <=11.0.13, <=12.0.0.alpha3"
      val patched = "9.4.51, 10.0.14, 11.0.14, 12.0.0.beta0"
      affects("12.1.16", range, patched) shouldBe NO
      affects("12.0.0.beta0", range, patched) shouldBe NO
      affects("12.0.0.alpha2", range, patched) shouldBe UNREADABLE
      listOf("4.2to5.1", "4.2.to.5.1", "4.2-to-5.1", "4.2-through-5.1").forAll {
        affects("5.0", it, "4.3") shouldBe UNREADABLE
      }

      check("12.1.16", ">= 12.0.0alpha0, < 12.0.0.beta0", NO)
      check("12.0.0.alpha2", ">= 12.0.0alpha0, < 12.0.0.beta0", YES)
      check("4.2.5", "<= 4x", UNREADABLE)
    }

    "a fixed version before the start of a range isn't a fix for it" {
      affects("4.2.5", ">= 4.2.0", "4.1.133") shouldBe YES
      affects("4.2.5", "[4.2.0,)", "4.1.133") shouldBe YES
      affects("4.2.5", ">= 4.2.0", "4.1.133, 4.2.4") shouldBe NO
    }

    "a range that includes the version beats a fixed version below it, which is a typing mistake" {
      affects("4.5.20", ">= 4.3.4, <= 4.5.26", "4.5.7") shouldBe YES
      affects("5.2.0", "= 5.2.0", "5.1.9") shouldBe YES
    }

    "fixed versions that can't all be read, or compared, settle nothing" {
      listOf("None", "", null, "2.8.4, 3.x", "2.8.4 (3.2 later)", "2.8.4 or newer", "3.1.SP1").forAll { patched ->
        affects("3.1", "All", patched) shouldBe UNREADABLE
      }
      affects("4.2.0", "All", "4.1.140, 5") shouldBe UNREADABLE
      affects("1.3.0-beta", "All", "1.3.0") shouldBe UNREADABLE
      affects("v1beta4-rev20261018-2.9.2", "All", "1.0") shouldBe UNREADABLE
    }

    "suggests the lowest fixed version above this one" {
      fixedVersion("4.5.32", "{4.5.30,5.1.5}") shouldBe "5.1.5"
      fixedVersion("3.25.1", "4.28.2, 3.25.5, 4.27.5") shouldBe "3.25.5"
      fixedVersion("4.2.16.Final", " 4.2.22.Final") shouldBe "4.2.22.Final"
      fixedVersion("33.7.1-jre", ">= 33.8.0-jre") shouldBe "33.8.0-jre"
      fixedVersion("42.7.15", "") shouldBe null
      fixedVersion("42.7.15", null) shouldBe null
    }

    "suggests the lowest fixed version when this one can't be compared" {
      fixedVersion("v1beta4-rev20261018-2.9.2", "2.0, 1.5") shouldBe "1.5"
    }

    "finds a library by its coordinates, its name or its group" {
      checkName("org.postgresql:postgresql", YES)
      checkName("postgresql", YES)
      checkName("org.postgresql", YES)
      checkName("Org.PostgreSQL:PostgreSQL", YES)
      checkName("com.auth0:java-jwt, org.postgresql:postgresql  ", YES)
      checkName("com.auth0:java-jwt (all), org.postgresql:postgresql", YES)
    }

    "a multiplatform library's advisories are for its JVM module too" {
      val jvm = Library("io.ktor", "ktor-server-cio-jvm", "3.0.0")
      listOf("io.ktor:ktor-server-cio", "ktor-server-cio", "io.ktor:ktor-server-cio-jvm").forAll {
        names(it, jvm) shouldBe YES
      }
      names("io.ktor:ktor-server", jvm) shouldBe NO
    }

    "knows another library's name" {
      checkName("org.postgresql:other", NO)
      checkName("com.other:postgresql", NO)
      checkName("other-driver", NO)
    }

    "doesn't take a mistyped group for another library's" {
      val server = Library("org.eclipse.jetty", "jetty-server", "9.4.56")
      // As published
      names("org.eclipse.jetty.server:jetty-server", server) shouldBe UNREADABLE
      names("org.eclipse:jetty-server", server) shouldBe UNREADABLE
      names("org.eclipse.jetty.server:jetty-http", server) shouldBe NO
      names("org.eclipse.jettyish:jetty-server", server) shouldBe NO
      names("tools.jackson.core:jackson-core", Library("com.fasterxml.jackson.core", "jackson-core", "2.21.0")) shouldBe
        NO
    }

    "doesn't take a multiplatform library's JVM module for another library" {
      listOf("com.squareup.okhttp3:okhttp-jvm", "okhttp-jvm").forAll {
        names(it, Library("com.squareup.okhttp3", "okhttp", "5.3.0")) shouldBe UNREADABLE
      }
    }

    "doesn't guess at a name it can't read" {
      checkName(null, UNREADABLE)
      checkName("  ", UNREADABLE)
      checkName("io.modelcontextprotocol:kotlin-sdk-client (and umbrella kotlin-sdk)", UNREADABLE)
      checkName("org.postgresql:other, everything else", UNREADABLE)
      checkName("Postgres", UNREADABLE)
      checkName("org.postgresql.driver", UNREADABLE)
      // The repository's own name, which may mean everything the project publishes
      val oauth = Library("com.google.oauth-client", "google-oauth-client", "1.39.0")
      names("google-oauth-java-client", oauth, "googleapis/google-oauth-java-client") shouldBe UNREADABLE
      names("google-oauth-java-client", oauth, "googleapis/other") shouldBe NO
    }
  }

  private fun check(
    version: String,
    range: String?,
    expected: Answer,
  ) = withClue("$version in \"$range\"") { affects(version, range, null) shouldBe expected }

  private fun checkName(
    name: String?,
    expected: Answer,
  ) = withClue("\"$name\"") { names(name, Library("org.postgresql", "postgresql", "42.7.15")) shouldBe expected }
}
