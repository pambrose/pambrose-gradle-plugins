# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and this project
adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.3.0] - 2026-12-30

### Added
- `com.pambrose.advisories`, a plugin that checks the libraries a build ships against security advisories. Applied once in the root project, it adds an `advisories` task that reads GitHub's advisory database and the advisories each library's own repository publishes, through `gh`. The task fails when an advisory applies, unless it is low or medium and has no fixed version, and when the check can't be completed. The `advisories` extension ignores an advisory with a reason, names the repository of a library the plugin doesn't know, leaves out a project, or adds a library to check.
- `com.pambrose:pambrose-advisories-plugin`, the artifact with that plugin. It is separate and has no dependencies, so applying the plugin doesn't change the version of anything else in the build. Both artifacts are released together at the same version.

### Changed
- `com.pambrose:pambrose-gradle-plugins` no longer depends on the Kotlin Gradle Plugin, so applying its plugins leaves a build on the Kotlin version it asks for. Before, a build behind the artifact's Kotlin version was silently raised to it. A build whose root project loads these plugins, and whose modules apply `kotlin("jvm")` without a version, got Kotlin from this artifact; it now needs `kotlin("jvm") version "..." apply false` in the root project's `plugins` block.
- Upgraded Kotest to 6.3.0 and logback to 1.6.10 (#53).
- The default `kotest-runner-junit5` and `logback-classic` versions that `TestingPlugin` injects now track the bumps above (6.3.0 and 1.6.10). Override with `pambroseTesting.kotestVersion` or `pambroseTesting.logbackVersion` to pin the previous values (6.2.7 and 1.6.8). Kotest 6.3.0 changes behavior that can make a test that passed on 6.2.x fail: concurrent specs and tests now run on multiple threads, `runInParallel` rethrows task failures it used to swallow, `afterSpec` runs even when `beforeSpec` fails, and several assertions are stricter. See the [Kotest 6.3.0 release notes](https://github.com/kotest/kotest/releases/tag/v6.3.0).
- Bumped `gradle/actions/setup-gradle` to 6.5.0 in the Tests and Dokka workflows (#51), and `actions/upload-pages-artifact` to 5.0.1 in the Dokka workflow (#52).
- Pull requests now go to a `develop` branch, and `master` holds the last release. `make release` cuts releases from `develop` and then fast-forwards `master` to the release with the new `make release-promote`, and `make release-check` refuses a release that `master` couldn't fast-forward to. A new Base Branch workflow fails a pull request into `master` unless its branch is a `hotfix/` one, and Dependabot's version updates go to `develop`.
- `make release-check` refuses a version that either artifact already has on Maven Central, and `make release` names both before it publishes.

## [1.2.0] - 2026-12-15

### Added
- A `make release` target that gates, builds, tests, publishes the version in `gradle.properties` to Maven Central after asking, then tags HEAD with it and pushes the tag. It ends by printing the `gh release create` command for the GitHub release (#45).
- A `make release-check` target, the gate `make release` runs first, which publishes nothing. It fails unless the checkout is a clean `master` that matches `origin/master` and every CI check and required job passed for HEAD. The version must be final and not yet on Maven Central, and CHANGELOG.md and RELEASE_NOTES.md must have dated sections for it. README.md and llms.txt must name it and no longer name the previous version where the release steps bump it (#45).
- A `make release-tag` target that tags HEAD with the version and pushes the tag. `make release` runs it after publishing (#45).

### Changed
- `com.pambrose.kotlinter` now applies kotlinter 6.0.0 (1.1.10 applied 5.7.0), the first kotlinter release built on ktlint 2.0. ktlint 2.0 adds rules, among them KDoc comment formatting and `call-expression-wrapping`, so `lintKotlin` can report violations that ktlint 1.x passed; `formatKotlin` corrects most of them. The `plain` report's summary is now a table; the `checkstyle` report's format is unchanged. #48 bumped kotlinter to 5.7.1 before 6.0.0 was released.
- All four plugins ship in one artifact, so applying any `com.pambrose.*` plugin puts kotlinter 6.0.0 and the Kotlin Gradle Plugin 2.5.0 on the build classpath. Gradle resolves an older `org.jmailen.kotlinter` or `kotlin("jvm")` version that the same `plugins {}` block requests up to these.
- Upgraded the Gradle wrapper to 9.9.4, the Kotlin Gradle Plugin to 2.5.0, and Dokka to 2.3.1 (#45, #47). The `kotest-runner-junit5` and `logback-classic` defaults that `TestingPlugin` injects are unchanged at 6.2.7 and 1.6.8.
- Every `kotlin("jvm")` GradleRunner fixture in `TestingPluginTest` and `KotlinterPluginTest` now applies 2.5.0, so the functional tests exercise the Kotlin version the project builds with (#47).
- Bumped `zizmorcore/zizmor-action` to 0.9.2 in the zizmor workflow, which now runs zizmor 1.33.1 (#46).

## [1.1.10] - 2026-11-23

### Changed
- `make publish-maven-central` and `make publish-snapshot` now read the Maven Central user token from the macOS keychain (`maven-central-username` and `maven-central-password`, account `maven-central`), as they already read the signing passphrase. They pass it to that Gradle command alone as `mavenCentralUsername` and `mavenCentralPassword`, where before it had to come from outside the Makefile, such as `~/.gradle/gradle.properties`. A new `_check-maven-central-env` step stops either target before Gradle runs if an entry is missing or empty, naming the entry without printing its value (#39).
- README, `AGENTS.md`, and `llms.txt` document the publishing targets and the keychain entries they need (#39).
- Upgraded the Gradle wrapper to 9.9.2, Kotest to 6.2.7, and logback to 1.6.8 (#42, #43). #42 bumped logback to 1.6.7; 1.6.8 was still inside Dependabot's 7-day cooldown.
- The default `kotest-runner-junit5` and `logback-classic` versions that `TestingPlugin` injects now track the bumps above (6.2.7 and 1.6.8). Override with `pambroseTesting.kotestVersion` or `pambroseTesting.logbackVersion` to pin the previous values (6.2.6 and 1.6.6).
- Bumped `actions/setup-java` to 6.3.0 (#40, #41) and `gradle/actions/setup-gradle` to 6.4.1 (#38) in the Tests and Dokka workflows, and `zizmorcore/zizmor-action` to 0.8.1 in the zizmor workflow (#38). setup-java 6.3.0 stops registering the Java problem matcher by default, which changes nothing here: the matcher reads javac output, and this build compiles Kotlin.

### Fixed
- Dokka workflow runs no longer cancel runs from other branches. Every run shared one `pages` concurrency group with `cancel-in-progress: true`, so when Dependabot opened two PRs together one PR's docs build was always cancelled, and a PR opened during a `master` deploy cancelled the deploy. Each ref now has its own group: a PR's newer run still cancels its older one, while `master` runs queue so a deploy that has started finishes (#43).

## [1.1.9] - 2026-11-06

### Changed
- Upgraded the Gradle wrapper to 9.9.0, Dokka to 2.3.0, and the ben-manes versions plugin to 0.67.0 (#36). These are build tooling only: the `kotest-runner-junit5` and `logback-classic` defaults that `TestingPlugin` injects are unchanged at 6.2.6 and 1.6.6.
- Bumped `actions/setup-java` to 6.1.0 in the Tests and Dokka workflows, and `zizmorcore/zizmor-action` to 0.8.0 in the zizmor workflow (#34, #35).

## [1.1.8] - 2026-10-25

### Changed
- Upgraded the Gradle wrapper to 9.8.2, Kotest to 6.2.6, logback to 1.6.6, and the ben-manes versions plugin to 0.66.0.
- The default `kotest-runner-junit5` and `logback-classic` versions that `TestingPlugin` injects now track the bumps above (6.2.6 and 1.6.6). Override with `pambroseTesting.kotestVersion` or `pambroseTesting.logbackVersion` to pin the previous values (6.2.5 and 1.6.5).
- `make versions` (`dependencyUpdates`) now prints only the dependencies with newer versions, plus any it could not check and any Gradle update, instead of the versions plugin's full report.
- Renamed `CLAUDE.md` to `AGENTS.md`, which now addresses AI coding agents generally rather than Claude Code alone.
- Moved `CODE_REVIEW.md` to `docs/CODE_REVIEW.md`.

### Added
- A `make versions-all` target that prints the versions plugin's full plain report, up-to-date dependencies included.

## [1.1.7] - 2026-10-08

### Changed
- Upgraded the Gradle wrapper to 9.8.1, the Kotlin Gradle Plugin to 2.4.21, logback to 1.6.5, and the ben-manes versions plugin to 0.65.0.
- The default `logback-classic` version that `TestingPlugin` injects now tracks the bump above (1.6.5). Override with `pambroseTesting.logbackVersion` to pin the previous value (1.6.4). The injected `kotest-runner-junit5` default is unchanged at 6.2.5.
- Every `kotlin("jvm")` GradleRunner fixture in `TestingPluginTest` and `KotlinterPluginTest` now applies 2.4.21. Three still applied 2.3.10, which the 1.1.4 fixture update missed.
- Bumped the Dokka workflow's actions to their latest major versions: `actions/checkout` v7, `actions/setup-java` v6, `gradle/actions/setup-gradle` v6, `actions/upload-pages-artifact` v5, and `actions/deploy-pages` v5 (#28).
- Hardened the Dokka workflow: actions are pinned to commit SHAs, `pages: write` and `id-token: write` are granted only to the deploy job, and checkout no longer persists credentials. Dependabot now waits 7 days after a release before proposing it.
- README gains a Tests badge and documents `make ci`, `make tests`, `make versions`, and `make zizmor`. `CLAUDE.md` and `llms.txt` describe the CI workflows and their hardening rules, and `CLAUDE.md` adds the `injectedDefaults` step for new injected versions.

### Added
- A `Tests` GitHub Actions workflow that runs `./gradlew test` on pushes and pull requests to `master`.
- A `zizmor` GitHub Actions workflow and a `make zizmor` target that audit the workflows and Dependabot config. The workflow uploads findings to the repository's Security tab.
- A `make ci` target that runs the GitHub Actions checks locally: zizmor (with online audits when `GH_TOKEN` is set or `gh` is logged in), then a clean `test` and Dokka HTML build.

### Fixed
- `make versions` (`dependencyUpdates`) now reports the `logback-classic` and `kotest-runner-junit5` versions that `TestingPlugin` injects. The versions plugin only checks resolvable configurations, and logback was declared nowhere but the version catalog, so its 1.6.5 release went unreported. Both are now declared on an `injectedDefaults` configuration that nothing in the build resolves.

## [1.1.6] - 2026-09-24

### Changed
- Upgraded the Gradle wrapper to 9.8.0, logback to 1.6.4, and the ben-manes versions plugin to 0.64.0.
- The default `logback-classic` version that `TestingPlugin` injects now tracks the bump above (1.6.4), which has since been published to Maven Central. Override with `pambroseTesting.logbackVersion` to pin the previous value (1.6.3). The injected `kotest-runner-junit5` default is unchanged at 6.2.5.

## [1.1.5] - 2026-09-13

### Changed
- Upgraded Kotest to 6.2.5 and the ben-manes versions plugin to 0.62.0.
- The default `kotest-runner-junit5` version that `TestingPlugin` injects now tracks the bump above (6.2.5). Override with `pambroseTesting.kotestVersion` to pin the previous value. The injected `logback-classic` default is unchanged at 1.6.3.

## [1.1.4] - 2026-09-07

### Changed
- Upgraded the Kotlin Gradle Plugin to 2.4.20. This is the version the plugins themselves are compiled with; it does not change any version injected into consuming projects.
- The `TestingPluginTest` GradleRunner fixtures now apply `kotlin("jvm") version "2.4.20"` instead of the stale `2.4.0`, so the functional tests exercise the same Kotlin version the project builds with.

## [1.1.3] - 2026-09-02

### Fixed
- **`TestingPlugin`'s default `logback-classic` version no longer points at a nonexistent release.** 1.1.2 shipped `1.6.4`, which was never published to Maven Central, so every consuming project that applied `com.pambrose.testing` without overriding `pambroseTesting.logbackVersion` failed at dependency resolution. The default is now `1.6.3`, the current release.

### Added
- A regression test that resolves `testRuntimeClasspath` and `testCompileClasspath` against Maven Central rather than only asserting the dependency is declared. The pre-existing tests passed with the broken 1.6.4 default; this one fails on any injected version that does not resolve.

### Changed
- Trimmed the `Build Commands` and `Tech Stack` sections from `CLAUDE.md`. Both were reconstructible from `gradle/libs.versions.toml`, `gradle.properties`, and `build.gradle.kts`, and the Tech Stack block had already drifted out of date twice.

## [1.1.2] - 2026-09-02

### Added
- `.gitattributes` normalizing all text files to LF in the repository, forcing CRLF in the working tree for `*.bat` / `*.cmd` so `gradlew.bat` behaves on Windows, pinning `gradlew` and `*.sh` to LF, marking binary file types so Git never normalizes them, and flagging the Gradle wrapper files as `linguist-generated` to reduce diff noise on GitHub. Repository hygiene only; not part of any published artifact.

### Changed
- Upgraded the Gradle wrapper to 9.7.1, Kotest to 6.2.4, Kotlinter to 5.7.0, logback to 1.6.4, and the ben-manes versions plugin to 0.61.0.
- The default `logback-classic` and `kotest-runner-junit5` versions that `TestingPlugin` injects now track the bumps above (1.6.4 and 6.2.4). Override with `pambroseTesting.logbackVersion` / `pambroseTesting.kotestVersion` to pin the previous values.
- `KotlinterPlugin` now applies kotlinter 5.7.0.

## [1.1.1] - 2026-07-30

### Changed
- Upgraded Kotlin to 2.4.10, Kotest to 6.2.3, Kotlinter to 5.6.0, logback to 1.6.1, and the ben-manes versions plugin to 0.57.0.
- The default `logback-classic` and `kotest-runner-junit5` versions that `TestingPlugin` injects now track the bumps above (1.6.1 and 6.2.3). Override with `pambroseTesting.logbackVersion` / `pambroseTesting.kotestVersion` to pin the previous values.
- The ben-manes versions plugin is now applied under its current ID, `io.github.ben-manes.versions`, instead of the legacy `com.github.ben-manes.versions`. This affects the root build only; it is not part of any published plugin.

### Fixed
- Removed the Gradle 9.6 deprecation warnings emitted while configuring the root build. The `generateBuildConfig` task now uses `tasks.register(name)` instead of the deprecated `by tasks.registering` delegate, and the vanniktech `GradlePlugin` publication is configured with `sourcesJar = SourcesJar.Sources()` instead of the deprecated `Boolean` overload. No behavior change.

## [1.1.0] - 2026-07-02

### Removed
- `StableVersionsPlugin` and the `com.pambrose.stable-versions` plugin, along with its test and the now-unused `gradle-versions-plugin` dependency. **Breaking change:** consumers applying `com.pambrose.stable-versions` must remove it and apply `com.github.ben-manes.versions` directly if they still need dependency-update reporting. The root project retains its own `dependencyUpdates` configuration.

### Changed
- Upgraded the Gradle wrapper to 9.6.1, Kotest to 6.2.1, and the vanniktech `maven-publish` plugin to 0.37.0.

## [1.0.15] - 2026-06-05

### Added
- `TestingPlugin` now includes `TestLogEvent.STANDARD_ERROR` in its default test logging events (#19), so test stderr is surfaced in the build log even with `showStandardStreams = false`.
- The root project's own test logging mirrors the same `STANDARD_ERROR` event.

### Changed
- Upgraded Kotlin to 2.4.0 and the Gradle wrapper to 9.5.1.
- Bumped Kotest to 6.1.11 and Kotlinter to 5.5.0.
- Centralized versions in `gradle/libs.versions.toml` and consolidated build / Makefile configuration (#18).
- Renamed the `gradle` entry in `libs.versions.toml` to `gradle-wrapper` to make its purpose explicit; the Makefile's `GRADLE_VERSION` extraction was updated accordingly.

### Fixed
- Makefile `.PHONY` now declares the helper targets (`_check-gpg-env`, `_require-version`, `_require-gradle-version`) and drops the stale `depends` entry.
- Publish targets now depend on `_require-version` so a missing `version=` in `gradle.properties` fails fast instead of silently publishing a bogus artifact.

## [1.0.14] - 2026-04-22

### Added
- `TestingPlugin` adds `io.kotest:kotest-runner-junit5` to `testImplementation` by default when the `org.jetbrains.kotlin.jvm` plugin is applied. Configurable via `pambroseTesting.addKotest` and `pambroseTesting.kotestVersion`.
- `TestingPlugin` adds `org.jetbrains.kotlin:kotlin-test` (unversioned, resolves to the Kotlin plugin's version) to `testImplementation` by default when the `org.jetbrains.kotlin.jvm` plugin is applied. Configurable via `pambroseTesting.addKotlinTest`.
- Kotest version exposed on the generated `BuildConfig` object as `DEFAULT_KOTEST_VERSION` so `dependencyUpdates` can track it.

## [1.0.13] - 2026-04-22

### Added
- `TestingPlugin` adds `ch.qos.logback:logback-classic` to `testRuntimeOnly` by default.
- Generated internal `com.pambrose.BuildConfig` object exposes versions from `gradle/libs.versions.toml` (e.g. logback) to plugin code so `dependencyUpdates` can track them.
- Dokka documentation support and GitHub Actions workflow (#15).
- README badges and updated title (#14).

### Changed
- Signing configuration fixed for local publishing; `GPG_ENV` extracted in the Makefile (#12).

### Fixed
- Duplicate publication warning; JVM memory bumped for the build (#13).

## [1.0.12] - 2026-04-03

### Added
- Maven Central distribution via the vanniktech `maven-publish` plugin.
- Dokka-generated javadoc JAR and GPG signing for releases.

### Removed
- `ReposPlugin` and `SnapshotPlugin` (and their tests).
- JitPack distribution; Maven Central is now the primary channel.

### Changed
- All documentation updated to reflect Maven Central publishing.

## [1.0.11] - 2026-03-30

### Changed
- Upgraded Gradle wrapper to 9.4.1.
- Bumped Kotest to 6.1.10.

## [1.0.10] - 2026-03-15

### Changed
- Upgraded Gradle wrapper to 9.4.0.
- Bumped Kotest to 6.1.7.

## [1.0.9] - 2026-03-04

### Changed
- Version and documentation housekeeping.

## [1.0.8] - 2026-03-01

### Added
- `CODE_REVIEW.md` and `llms.txt`.
- Missing `ReposPlugin` and `KotlinterPlugin` entries in `CLAUDE.md` plugins table.
- Explicit `showStandardStreams = false` in `TestingPlugin` with a matching test.

### Changed
- `EnvVarPlugin` trims env var keys and values after splitting on `=`.
- Simplified `StableVersionsPlugin.isNonStable` double negation.
- `SnapshotPlugin` uses `configurations.configureEach` instead of `configurations.all`.
- Makefile derives `VERSION` from `build.gradle.kts` instead of hardcoding it.
- Bumped Kotest to 6.1.4.

### Fixed
- "testinging" typo in the README plugin IDs and examples.
- Removed unnecessary `afterEvaluate` in `PublishingPlugin`.

## [1.0.7] - 2026-02-24

### Changed
- Disabled standard output streams in test logging configuration.

## [1.0.6] - 2026-02-21

### Added
- Build trigger and view commands in the Makefile.

### Changed
- Cleaned up test logging configuration in `TestingPlugin`.
- Formatting fixes in `misc.xml`.

## [1.0.5] - 2026-02-21

### Added
- `vars` property on `EnvVarExtension` exposing accessible environment variables.
- Environment variables wired into `JavaExec` and `Test` tasks.
- Apache 2.0 license file.

### Changed
- Project renamed to `pambrose-gradle-plugins`.
- Test logging events updated in `TestingPlugin`.

## [1.0.4] - 2026-02-19

### Added
- `envvar` extension allowing customization of the environment variable file path.

### Changed
- Enhanced dependency updates configuration.

## [1.0.3] - 2026-02-18

### Fixed
- Marked the dependency updates plugin as incompatible with the configuration cache.

## [1.0.2] - 2026-02-18

### Added
- `TestingPlugin` for JUnit Platform configuration.

### Changed
- Renamed `ExcludeBetasPlugin` to `StableVersionsPlugin`.
- Refactored dependency management to use the Gradle version catalog.

## [1.0.1] - 2026-02-17

### Added
- `ReposPlugin` for repository management.
- `KotlinterPlugin` for kotlinter integration.
- Java Gradle Plugin setup.
- Maven Central usage instructions in README.

### Changed
- Group ID updated to `com.pambrose.gradle-plugins`.
- Refactored package name variable for clarity.

## [1.0.0] - 2026-02-17

### Added
- Initial Gradle plugin project structure with multiple plugins and configuration files.
- Project renamed from `common-gradle` to `gradle-plugins`.

[Unreleased]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.3.0...HEAD
[1.3.0]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.2.0...1.3.0
[1.2.0]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.1.10...1.2.0
[1.1.10]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.1.9...1.1.10
[1.1.9]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.1.8...1.1.9
[1.1.8]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.1.7...1.1.8
[1.1.7]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.1.6...1.1.7
[1.1.6]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.1.5...1.1.6
[1.1.5]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.1.4...1.1.5
[1.1.4]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.1.3...1.1.4
[1.1.3]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.1.2...1.1.3
[1.1.2]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.1.1...1.1.2
[1.1.1]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.1.0...1.1.1
[1.1.0]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.15...1.1.0
[1.0.15]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.14...1.0.15
[1.0.14]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.13...1.0.14
[1.0.13]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.12...1.0.13
[1.0.12]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.11...1.0.12
[1.0.11]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.10...1.0.11
[1.0.10]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.9...1.0.10
[1.0.9]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.8...1.0.9
[1.0.8]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.7...1.0.8
[1.0.7]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.6...1.0.7
[1.0.6]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.5...1.0.6
[1.0.5]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.4...1.0.5
[1.0.4]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.3...1.0.4
[1.0.3]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.2...1.0.3
[1.0.2]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.1...1.0.2
[1.0.1]: https://github.com/pambrose/pambrose-gradle-plugins/compare/1.0.0...1.0.1
[1.0.0]: https://github.com/pambrose/pambrose-gradle-plugins/releases/tag/1.0.0
