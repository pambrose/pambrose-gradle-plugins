package com.pambrose.advisories

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.inspectors.forAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class RepositoryListTest : StringSpec() {
  init {
    "a library's own entry comes before its group's" {
      val list = RepositoryList.parse("a = x/group\na:special = x/special, y/other")

      list.repositoriesFor(Library("a", "special", "1")) shouldBe listOf("x/special", "y/other")
      list.repositoriesFor(Library("a", "plain", "1")) shouldBe listOf("x/group")
    }

    "a multiplatform library's entry covers its JVM module, unless that has its own" {
      val list = RepositoryList.parse("a = x/group\na:multi = x/multi\na:own = x/own\na:own-jvm = x/jvm")

      list.repositoriesFor(Library("a", "multi-jvm", "1")) shouldBe listOf("x/multi")
      list.repositoriesFor(Library("a", "own-jvm", "1")) shouldBe listOf("x/jvm")
      list.repositoriesFor(Library("a", "other-jvm", "1")) shouldBe listOf("x/group")
      list.repositoriesFor(Library("b", "multi-jvm", "1")) shouldBe null
    }

    "tells a library that isn't listed from one that has no repository" {
      val list = RepositoryList.parse("listed =\nother:one = x/y")

      list.repositoriesFor(Library("listed", "a", "1")) shouldBe emptyList()
      list.repositoriesFor(Library("other", "two", "1")) shouldBe null
      list.repositoriesFor(Library("unknown", "a", "1")) shouldBe null
    }

    "skips comments and blank lines" {
      RepositoryList.parse("# a = x/y\n\n  \nb = x/z\n").run {
        repositoriesFor(Library("a", "a", "1")) shouldBe null
        repositoriesFor(Library("b", "a", "1")) shouldBe listOf("x/z")
      }
    }

    "rejects a line it can't read, saying which" {
      listOf("a", "a = x", "a = x/y z/w", "= x/y", "a:b:c = x/y", "a = x/y,").forEach { line ->
        shouldThrow<IllegalArgumentException> { RepositoryList.parse("ok = x/y\n$line") }.message shouldContain "line 2"
      }
    }

    "rejects a repeated entry" {
      shouldThrow<IllegalArgumentException> { RepositoryList.parse("a = x/y\n\na = x/z") }.message shouldContain
        "line 3"
    }

    "a build's own entries are added and win" {
      val list = RepositoryList.parse("a = x/y\nb = x/z") + mapOf("a" to emptyList(), "c:d" to listOf("p/q"))

      list.repositoriesFor(Library("a", "a", "1")) shouldBe emptyList()
      list.repositoriesFor(Library("b", "a", "1")) shouldBe listOf("x/z")
      list.repositoriesFor(Library("c", "d", "1")) shouldBe listOf("p/q")
    }

    "the bundled list names the project that publishes each library, not just its group" {
      val list = RepositoryList.bundled()

      list.repositoriesFor(Library("org.apache.commons", "commons-lang3", "3")) shouldBe listOf("apache/commons-lang")
      list.repositoriesFor(Library("org.apache.commons", "commons-new", "1")) shouldBe null
      list.repositoriesFor(Library("io.netty", "netty-handler", "4")) shouldBe
        listOf("netty/netty", "netty/netty-tcnative")
      list.repositoriesFor(Library("org.ow2.asm", "asm", "9")) shouldBe emptyList()
    }

    "the bundled list has no entry for a group that several projects publish, so its other libraries stop the check" {
      val list = RepositoryList.bundled()
      fun lookUp(id: String) = list.repositoriesFor(Library.parse("$id:1"))

      lookUp("com.fasterxml.jackson.dataformat:jackson-dataformat-xml") shouldBe
        listOf("FasterXML/jackson-dataformat-xml")
      lookUp("commons-logging:commons-logging") shouldBe listOf("apache/commons-logging")
      listOf(
        "com.fasterxml.jackson.dataformat:jackson-dataformat-cbor",
        "com.fasterxml.jackson.module:jackson-module-scala_3",
        "com.auth0:jwks-rsa",
        "com.helger:ph-css",
        "io.micrometer:micrometer-tracing",
        "org.kohsuke:libpam4j",
        "org.webjars.npm:react",
      ).forAll { lookUp(it) shouldBe null }
    }
  }
}
