# Release Notes

Narrative notes for each released version. For a compact log of all changes,
see [CHANGELOG.md](CHANGELOG.md).

---

## v1.3.0 — 2026-12-30

A new plugin and a dependency refresh. The existing plugins no longer change a
build's Kotlin version. `com.pambrose.testing` moves consuming projects to
Kotest 6.3.0, which can make some tests that passed on 6.2.x fail.

**Highlights**

- A new plugin, `com.pambrose.advisories`, checks the libraries a build ships
  against security advisories. Apply it once in the root project and run
  `./gradlew advisories`. It reads both GitHub's advisory database and the
  advisories each library's own repository publishes, because many of those
  never reach the database.
- It comes in its own artifact, `com.pambrose:pambrose-advisories-plugin`,
  which has no dependencies, so applying it doesn't change the version of
  anything else in the build.
- The existing plugins leave a build on the Kotlin version it asks for. Their
  artifact depended on the Kotlin Gradle Plugin, which silently raised a build
  behind it: on 1.2.0, a build that asked for Kotlin 2.4.21 got 2.5.0.
- Kotest bumped to 6.3.0 (was 6.2.7) and logback to 1.6.10 (was 1.6.8).
- The workflows moved to `gradle/actions/setup-gradle` 6.5.0 (was 6.4.1) and
  `actions/upload-pages-artifact` 5.0.1 (was 5.0.0).
- Pull requests now go to a `develop` branch, and `master` holds the last
  release. `make release` fast-forwards `master` to each release.

**Upgrade notes**

- The new plugin needs the GitHub CLI, `gh`, logged in or with a `GH_TOKEN`.
  Builds that don't apply it aren't affected by it.
- A build that these plugins had raised to Kotlin 2.5.0 goes back to the
  version it asks for. To stay on 2.5.0, ask for it.
- If the root project loads these plugins and the modules apply `kotlin("jvm")`
  without a version, that version came from this artifact. Add
  `kotlin("jvm") version "..." apply false` to the root project's `plugins`
  block.
- Consuming projects that apply the Kotlin JVM plugin now get
  `kotest-runner-junit5` 6.3.0 by default. Set
  `pambroseTesting.kotestVersion = "6.2.7"` to keep the previous version.
- Kotest 6.3.0 changes some test behavior. The changes most likely to matter:
  - Projects that opt in to concurrent specs or tests now run them on multiple
    threads, so shared mutable state can race. Sequential execution, the
    default, is unchanged.
  - `runInParallel` now fails the test when a task throws. Before, the
    failure was printed and swallowed.
  - `afterSpec` now runs even when `beforeSpec` fails.
  - Several assertions are stricter, among them `shouldBeUUID` and the range
    intersection matchers. `BigDecimal` percentage tolerances are no longer
    rounded, so they can be wider or narrower than before.
  - Libraries and extensions compiled against Kotest 6.2.x that call its
    `config(...)` builders or `TestConfig` need to be recompiled.

  The [Kotest 6.3.0 release notes](https://github.com/kotest/kotest/releases/tag/v6.3.0)
  have the full list.
- Consuming projects that apply the `java` plugin now get `logback-classic`
  1.6.10 by default. Set `pambroseTesting.logbackVersion = "1.6.8"` to keep the
  previous version.
- No API changes to the existing plugins.

---

## v1.2.0 — 2026-12-15

A ktlint 2.0 release. `com.pambrose.kotlinter` moves to kotlinter 6.0.0, the
first kotlinter built on ktlint 2.0, and the build moves to Kotlin 2.5.0 and
Gradle 9.9.4.

**Highlights**

- `com.pambrose.kotlinter` applies kotlinter 6.0.0 (was 5.7.0), and with it
  ktlint 2.0.
- The Kotlin Gradle Plugin bumped to 2.5.0 (was 2.4.21), the Gradle wrapper
  to 9.9.4 (was 9.9.2), and Dokka to 2.3.1 (was 2.3.0).
- `make release` gates, builds, tests, and publishes the version in
  `gradle.properties` to Maven Central after asking, then tags HEAD and pushes
  the tag. Its gate, `make release-check`, publishes nothing and can be run on
  its own.
- The zizmor workflow moved to `zizmorcore/zizmor-action` 0.9.2 (was 0.8.1),
  which runs zizmor 1.33.1.

**Upgrade notes**

- `KotlinterPlugin` now brings in ktlint 2.0, which adds rules such as KDoc
  comment formatting and `call-expression-wrapping`. If `lintKotlin` starts
  failing after the upgrade, run `./gradlew formatKotlin`. On this
  repository's own sources, ktlint 2.0 reported the same violations as
  ktlint 1.x. To stay on ktlint 1.x, keep these plugins at 1.1.10.
- The `plain` lint report's summary is now a table, so a script that parses
  it may need updating. The `checkstyle` report's format is unchanged.
- Applying any `com.pambrose.*` plugin puts kotlinter 6.0.0 and the Kotlin
  Gradle Plugin 2.5.0 on the build classpath, because all four plugins ship
  in one artifact. Gradle resolves an older `org.jmailen.kotlinter` or
  `kotlin("jvm")` version requested in the same `plugins {}` block up to
  these.
- The `kotest-runner-junit5` and `logback-classic` defaults that
  `TestingPlugin` injects are unchanged at 6.2.7 and 1.6.8.

---

## v1.1.10 — 2026-11-23

A dependency-refresh and build-tooling release.

**Highlights**

- Kotest bumped to 6.2.7 (was 6.2.6), logback to 1.6.8 (was 1.6.6), and the
  Gradle wrapper to 9.9.2 (was 9.9.0).
- `make publish-maven-central` and `make publish-snapshot` read the Maven
  Central user token from the macOS keychain, as they already read the signing
  passphrase. README's "Publishing to Maven Central" section lists the
  keychain entries and the commands that create them.
- The workflows moved to `actions/setup-java` 6.3.0 (was 6.1.0),
  `gradle/actions/setup-gradle` 6.4.1 (was 6.4.0), and
  `zizmorcore/zizmor-action` 0.8.1 (was 0.8.0).
- Dokka runs on different branches no longer cancel each other or a `master`
  deploy.

**Upgrade notes**

- Consuming projects that apply the Kotlin JVM plugin now get
  `kotest-runner-junit5` 6.2.7 by default. Set
  `pambroseTesting.kotestVersion = "6.2.6"` to keep the previous version.
- Consuming projects that apply the `java` plugin now get `logback-classic`
  1.6.8 by default. Set `pambroseTesting.logbackVersion = "1.6.6"` to keep the
  previous version.
- No API changes.

---

## v1.1.9 — 2026-11-06

A build-tooling maintenance release.

**Highlights**

- The Gradle wrapper bumped to 9.9.0 (was 9.8.2), Dokka to 2.3.0 (was
  2.2.0), and the ben-manes versions plugin to 0.67.0 (was 0.66.0).
- The workflows moved to `actions/setup-java` 6.1.0 (was 6.0.1) and
  `zizmorcore/zizmor-action` 0.8.0 (was 0.6.4).

**Upgrade notes**

- Nothing changes for consuming projects: `TestingPlugin` still injects
  `kotest-runner-junit5` 6.2.6 and `logback-classic` 1.6.6 by default. No API
  changes.

---

## v1.1.8 — 2026-10-25

A dependency-refresh maintenance release.

**Highlights**

- Kotest bumped to 6.2.6 (was 6.2.5), logback to 1.6.6 (was 1.6.5), the
  Gradle wrapper to 9.8.2 (was 9.8.1), and the ben-manes versions plugin to
  0.66.0 (was 0.65.0).
- `make versions` now lists only what is out of date, plus anything it could
  not check. The new `make versions-all` prints the versions plugin's full
  report, up-to-date dependencies included.
- The agent guidance file is now `AGENTS.md` (was `CLAUDE.md`), and
  `CODE_REVIEW.md` moved to `docs/`.

**Upgrade notes**

- Consuming projects that apply the Kotlin JVM plugin now get
  `kotest-runner-junit5` 6.2.6 by default. Set
  `pambroseTesting.kotestVersion = "6.2.5"` to keep the previous version.
- Consuming projects that apply the `java` plugin now get `logback-classic`
  1.6.6 by default. Set `pambroseTesting.logbackVersion = "1.6.5"` to keep the
  previous version.
- No API changes.

---

## v1.1.7 — 2026-10-08

A dependency-refresh and CI release.

**Highlights**

- logback bumped to 1.6.5 (was 1.6.4), the Kotlin Gradle Plugin to 2.4.21
  (was 2.4.20), the Gradle wrapper to 9.8.1 (was 9.8.0), and the ben-manes
  versions plugin to 0.65.0 (was 0.64.0).
- Tests now run in GitHub Actions on every push and pull request to
  `master`, and a zizmor workflow (also runnable as `make zizmor`) audits the
  workflows and Dependabot config. `make ci` runs the same checks locally.
- The Dokka workflow moved to the latest major versions of its actions, and
  every workflow now pins its actions to commit SHAs and grants each job only
  the permissions it needs. Dependabot waits 7 days before proposing a new
  release.
- `make versions` now reports the `logback-classic` and
  `kotest-runner-junit5` versions that `TestingPlugin` injects. New logback
  releases were previously invisible to it.

**Upgrade notes**

- Consuming projects that apply the `java` plugin now get `logback-classic`
  1.6.5 by default. Set `pambroseTesting.logbackVersion = "1.6.4"` to keep the
  previous version.
- The injected `kotest-runner-junit5` default is unchanged at 6.2.5. No API
  changes.

---

## v1.1.6 — 2026-09-24

A dependency-refresh maintenance release.

**Highlights**

- Gradle wrapper bumped to 9.8.0 (was 9.7.1), logback to 1.6.4 (was 1.6.3),
  and the ben-manes versions plugin to 0.64.0 (was 0.62.0).

**Upgrade notes**

- Consuming projects that apply the `java` plugin now get `logback-classic`
  1.6.4 by default. Unlike the 1.1.2 release, this version is published on
  Maven Central. Set `pambroseTesting.logbackVersion = "1.6.3"` to keep the
  previous version.
- The injected `kotest-runner-junit5` default is unchanged at 6.2.5. No API
  changes.

---

## v1.1.5 — 2026-09-13

A dependency-refresh maintenance release.

**Highlights**

- Kotest bumped to 6.2.5 (was 6.2.4), and the ben-manes versions plugin to
  0.62.0 (was 0.61.0).

**Upgrade notes**

- Consuming Kotlin JVM projects now get `kotest-runner-junit5` 6.2.5 by
  default. Set `pambroseTesting.kotestVersion = "6.2.4"` to keep the previous
  version.
- The injected `logback-classic` default is unchanged at 1.6.3. No API
  changes.

---

## v1.1.4 — 2026-09-07

A toolchain-only maintenance release.

**Highlights**

- The Kotlin Gradle Plugin used to build these plugins is now 2.4.20 (was
  2.4.10).
- The GradleRunner fixtures in `TestingPluginTest` apply
  `kotlin("jvm") version "2.4.20"` instead of the stale `2.4.0`, so the
  functional tests build against the same Kotlin version as the project.

**Upgrade notes**

- No API changes, and no change to the `logback-classic` or
  `kotest-runner-junit5` versions `TestingPlugin` injects. 1.1.4 is otherwise
  identical to 1.1.3.

---

## v1.1.3 — 2026-09-02

A hotfix for a broken default shipped in 1.1.2. **Upgrade from 1.1.2.**

**The problem**

1.1.2 set `TestingPlugin`'s default `logback-classic` version to `1.6.4`, which
was never published to Maven Central — the latest release is `1.6.3`. Any
project applying `com.pambrose.testing` alongside the `java` plugin, without
overriding `pambroseTesting.logbackVersion`, got
`testRuntimeOnly("ch.qos.logback:logback-classic:1.6.4")` and failed at
dependency resolution.

The plugin's own test suite did not catch it: the existing tests assert only
that the dependency is *declared*, never that it *resolves*, so a nonexistent
version passed a green build.

**The fix**

- The default `logback-classic` version is now `1.6.3`.
- Added a regression test that resolves `testRuntimeClasspath` and
  `testCompileClasspath` against Maven Central. A default version that does
  not exist now fails the build instead of shipping.

**Upgrade notes**

- If you are on 1.1.2 and pinned `pambroseTesting.logbackVersion` to work
  around the failure, you can drop the override after upgrading.
- No API changes. 1.1.3 is otherwise identical to 1.1.2.

---

## v1.1.2 — 2026-09-02

A maintenance release: repository line-ending hygiene plus a toolchain
refresh.

**Highlights**

- Added a `.gitattributes`. All text files are now normalized to LF in the
  repository regardless of each contributor's `core.autocrlf` / `core.eol`
  settings, `*.bat` and `*.cmd` are checked out with CRLF so `gradlew.bat`
  behaves on Windows, `gradlew` and `*.sh` are pinned to LF, and binary file
  types are marked so Git never normalizes them. The Gradle wrapper files are
  flagged `linguist-generated` to keep them out of GitHub's language
  statistics and reduce diff noise.
- Gradle wrapper bumped to 9.7.1, Kotest to 6.2.4, Kotlinter to 5.7.0,
  logback to 1.6.4, and the ben-manes versions plugin to 0.61.0. Kotlin stays
  at 2.4.10.

**Upgrade notes**

- No API or behavior changes in any published plugin; this should be a
  drop-in upgrade from 1.1.1.
- `TestingPlugin`'s injected defaults moved with the toolchain: consuming
  projects now get `logback-classic` 1.6.4 and `kotest-runner-junit5` 6.2.4
  unless they override `pambroseTesting.logbackVersion` or
  `pambroseTesting.kotestVersion`. If you need the previous versions, pin
  them explicitly in that extension.
- `KotlinterPlugin` now brings in kotlinter 5.7.0. A minor kotlinter bump can
  change which formatting rules fire, so if `lintKotlin` starts failing after
  the upgrade, run `./gradlew formatKotlin`.
- The `.gitattributes` affects this repository only. It changes nothing for
  consumers of the published plugins.

---

## v1.1.1 — 2026-07-30

A maintenance release: toolchain refresh and a clean, warning-free build on
Gradle 9.6.

**Highlights**

- Kotlin bumped to 2.4.10, Kotest to 6.2.3, Kotlinter to 5.6.0, logback to
  1.6.1, and the ben-manes versions plugin to 0.57.0.
- Configuring the root build no longer emits Gradle 9.6 deprecation
  warnings. The `generateBuildConfig` task moved off the deprecated
  `by tasks.registering` property delegate to `tasks.register(name)`, and
  the vanniktech `GradlePlugin` publication now uses
  `sourcesJar = SourcesJar.Sources()` rather than the deprecated `Boolean`
  overload. Both are mechanical API migrations with no behavior change.
- The ben-manes versions plugin is applied under its current ID,
  `io.github.ben-manes.versions`. The old `com.github.ben-manes.versions`
  coordinate is a legacy alias.

**Upgrade notes**

- No API or behavior changes in any published plugin; this should be a drop-in
  upgrade from 1.1.0.
- `TestingPlugin`'s injected defaults moved with the toolchain: consuming
  projects now get `logback-classic` 1.6.1 and `kotest-runner-junit5` 6.2.3
  unless they override `pambroseTesting.logbackVersion` or
  `pambroseTesting.kotestVersion`. If you need the previous versions, pin them
  explicitly in that extension.
- If you followed the v1.1.0 upgrade note and applied
  `com.github.ben-manes.versions` directly, consider switching to
  `io.github.ben-manes.versions`.

---

## v1.1.0 — 2026-07-02

Drops the stable-versions plugin and refreshes the toolchain.

**Highlights**

- Removed the `com.pambrose.stable-versions` plugin (`StableVersionsPlugin`)
  and its test. The plugin applied the ben-manes `versions` plugin and
  filtered RC/beta/alpha/milestone candidates out of `dependencyUpdates`;
  it is no longer published. The now-unused `gradle-versions-plugin`
  dependency was dropped from the build as well.
- Gradle wrapper bumped to 9.6.1, Kotest to 6.2.1, and the vanniktech
  `maven-publish` plugin to 0.37.0.

**Upgrade notes**

- This is a **breaking change**. If your build applies
  `com.pambrose.stable-versions`, remove it. To keep filtering non-stable
  dependency updates, apply `com.github.ben-manes.versions` directly and
  reject non-stable candidates in your own `dependencyUpdates`
  configuration.

---

## v1.0.15 — 2026-06-05

Toolchain refresh, build-config consolidation, and louder test failures.

**Highlights**

- `TestingPlugin` now includes `TestLogEvent.STANDARD_ERROR` in its default
  test logging events (#19). With `showStandardStreams = false` Gradle keeps
  per-test capture quiet, but stderr written during a failing test is now
  routed into the build log so failures are easier to diagnose. The root
  build's own test logging mirrors the same event.
- Kotlin bumped to 2.4.0 and the Gradle wrapper to 9.5.1. Kotest bumped to
  6.1.11 and Kotlinter to 5.5.0.
- Versions consolidated into `gradle/libs.versions.toml` and the build /
  Makefile configuration cleaned up (#18).
- The `gradle` key in `libs.versions.toml` was renamed to `gradle-wrapper`
  so its purpose (driving `make upgrade-wrapper`) is obvious; the Makefile
  was updated to read the new key.

**Makefile cleanup**

- `.PHONY` now declares the helper targets (`_check-gpg-env`,
  `_require-version`, `_require-gradle-version`) and drops the stale
  `depends` entry.
- All publish targets now depend on `_require-version`, so a missing
  `version=` in `gradle.properties` fails fast instead of silently
  publishing a bogus `…-SNAPSHOT` artifact.

---

## v1.0.14 — 2026-04-22

More batteries-included defaults for Kotlin projects using `TestingPlugin`.

**Highlights**

- When the `org.jetbrains.kotlin.jvm` plugin is applied, `TestingPlugin` now
  adds `io.kotest:kotest-runner-junit5` and `org.jetbrains.kotlin:kotlin-test`
  to `testImplementation` automatically. Consumers get a working Kotest +
  kotlin-test setup without having to wire either dependency themselves.
- `kotlin-test` is declared without a version so it resolves to the version
  supplied by the Kotlin plugin already applied to the project.
- The Kotest version is sourced from `gradle/libs.versions.toml` via the
  generated `com.pambrose.BuildConfig` object (new `DEFAULT_KOTEST_VERSION`
  constant), so `dependencyUpdates` continues to track it.
- Both defaults are opt-out via the `pambroseTesting` extension:
  `addKotest`, `kotestVersion`, and `addKotlinTest`.

**Upgrade notes**

- If your Kotlin project already declares `kotest-runner-junit5` or
  `kotlin-test` explicitly, either remove those declarations or disable
  the defaults:

  ```kotlin
  pambroseTesting {
    addKotest.set(false)
    addKotlinTest.set(false)
  }
  ```

---

## v1.0.13 — 2026-04-22

Convenience and tooling improvements for test setup and documentation.

**Highlights**

- `TestingPlugin` now adds `ch.qos.logback:logback-classic` to `testRuntimeOnly`
  automatically, so consumers get a working SLF4J backend for tests without
  extra configuration.
- The logback version is sourced from `gradle/libs.versions.toml` via a
  generated `com.pambrose.BuildConfig` object, keeping it visible to
  `dependencyUpdates` while still usable from plugin code at runtime.
- Dokka documentation and a GitHub Actions workflow have been added (#15).
- README polished with badges and an updated title (#14).
- Duplicate publication warning resolved and JVM memory raised for the build (#13).
- Signing is now functional for local publishing, and the Makefile extracts a
  shared `GPG_ENV` block (#12).

---

## v1.0.12 — 2026-04-03

Major distribution change: this release moves publishing from JitPack to
Maven Central.

**Highlights**

- Published through the vanniktech `maven-publish` plugin to Maven Central.
- Dokka-generated javadoc JAR and GPG signing are wired into the release flow.
- `ReposPlugin` and `SnapshotPlugin` have been removed along with their tests —
  they were tied to the old distribution model.

**Upgrade notes**

- Consumers should resolve the plugins from Maven Central. See the README for
  the updated coordinates and `pluginManagement` snippet.
- If you were relying on `ReposPlugin` or `SnapshotPlugin`, configure the
  equivalent repositories directly in your own build.

---

## v1.0.11 — 2026-03-30

Toolchain refresh.

- Gradle wrapper bumped to 9.4.1.
- Kotest bumped to 6.1.10.

---

## v1.0.10 — 2026-03-15

Toolchain refresh.

- Gradle wrapper bumped to 9.4.0.
- Kotest bumped to 6.1.7.

---

## v1.0.9 — 2026-03-04

Version and documentation housekeeping release; no behavioral changes.

---

## v1.0.8 — 2026-03-01

Quality pass across the plugins with small but meaningful fixes.

**Highlights**

- `TestingPlugin` now sets `showStandardStreams = false` explicitly, with a
  test to lock the behavior in.
- `EnvVarPlugin` trims keys and values after splitting on `=`, so stray
  whitespace in `.env` files no longer leaks into process environments.
- `StableVersionsPlugin.isNonStable` simplified (removed double negation).
- `PublishingPlugin` no longer uses an unnecessary `afterEvaluate`.
- `SnapshotPlugin` switched to `configurations.configureEach` for lazy,
  correct iteration.
- Makefile derives `VERSION` from `build.gradle.kts` rather than hardcoding.
- Kotest bumped to 6.1.4.
- Added `CODE_REVIEW.md` and `llms.txt`; filled in missing `ReposPlugin` and
  `KotlinterPlugin` entries in `CLAUDE.md`.

**Fixed**

- "testinging" typo in README plugin IDs and examples.

---

## v1.0.7 — 2026-02-24

Small test-logging tweak.

- Standard output streams are now disabled in the test logging configuration
  for a quieter default.

---

## v1.0.6 — 2026-02-21

Minor housekeeping release.

- Added build-trigger and view commands to the Makefile.
- Cleaned up test logging configuration in `TestingPlugin`.
- Assorted formatting fixes in `misc.xml`.

---

## v1.0.5 — 2026-02-21

Environment variable ergonomics and licensing.

**Highlights**

- New `vars` property on `EnvVarExtension` exposes the resolved environment
  map for programmatic access.
- Environment variables are applied to both `JavaExec` and `Test` tasks.
- Added the Apache 2.0 license file.
- Project renamed to `pambrose-gradle-plugins` for clarity.

---

## v1.0.4 — 2026-02-19

`EnvVarPlugin` becomes configurable.

- New `envvar` extension lets consumers customize the path of the env var file.
- Dependency-updates configuration enhanced.

---

## v1.0.3 — 2026-02-18

Configuration-cache hygiene.

- Dependency updates plugin marked as incompatible with the configuration
  cache to avoid misleading failures.

---

## v1.0.2 — 2026-02-18

New plugin plus catalog adoption.

**Highlights**

- New `TestingPlugin` for JUnit Platform configuration.
- Renamed `ExcludeBetasPlugin` → `StableVersionsPlugin` (more descriptive).
- Migrated dependency management to the Gradle version catalog.

---

## v1.0.1 — 2026-02-17

First iteration after the initial release; rounds out the plugin set.

**Highlights**

- Added `ReposPlugin` for repository management.
- Added `KotlinterPlugin` to apply kotlinter with sensible reporters.
- Integrated the Java Gradle Plugin.
- README updated with Maven Central usage instructions.
- Group ID updated to `com.pambrose.gradle-plugins`.

---

## v1.0.0 — 2026-02-17

Initial public release.

- First publication of the multi-plugin convention plugin project.
- Project renamed from `common-gradle` to `gradle-plugins`.
- Initial plugin set and project scaffolding in place.
