# AGENTS.md

This file provides guidance to AI coding agents when working with code in this repository.

## Project Overview

A multi-plugin Gradle convention plugin project built with Kotlin DSL. These plugins are consumed by other
Gradle projects to share common build configuration. Distributed via Maven Central in two artifacts,
`com.pambrose:pambrose-gradle-plugins` and `com.pambrose:pambrose-advisories-plugin`.

## Architecture

All plugins but `com.pambrose.advisories` live in `src/main/kotlin/com/pambrose/`, each implementing
`Plugin<Project>`. Plugins are registered in the `gradlePlugin` block of `build.gradle.kts` using a `plugin()` helper function that
auto-derives the plugin ID (`com.pambrose.<id>`) and implementation class (`com.pambrose.<Name>`) from
the arguments.

### Plugins

| Plugin ID                      | Class                  | Purpose                                                                    |
|--------------------------------|------------------------|----------------------------------------------------------------------------|
| `com.pambrose.testing`         | `TestingPlugin`        | Configures JUnit Platform with verbose test logging; adds logback-classic to `testRuntimeOnly`, and kotest-runner-junit5 + kotlin-test to `testImplementation` (Kotlin JVM projects) by default |
| `com.pambrose.publishing`      | `PublishingPlugin`     | Sets up `maven-publish` with sources JAR and a Maven publication           |
| `com.pambrose.envvar`          | `EnvVarPlugin`         | Loads env vars from `.env` into `JavaExec` and `Test` tasks |
| `com.pambrose.kotlinter`       | `KotlinterPlugin`      | Applies kotlinter with checkstyle and plain reporters                      |
| `com.pambrose.advisories`      | `AdvisoriesPlugin`     | Checks the libraries a build ships against GitHub's security advisories; in the `advisories` module |

### The `advisories` Module

`com.pambrose.advisories` is a module and an artifact of its own, with no runtime dependencies. **Don't add any**, and
don't move it into the root project: every build that applies a plugin gets the dependencies of its artifact on the build
classpath, and the root artifact's Kotlinter silently raises the version of a build that is behind it.
It parses JSON with the Groovy that Gradle includes and calls GitHub through `gh`.

| File                       | Purpose                                                                                  |
|----------------------------|------------------------------------------------------------------------------------------|
| `ShippedLibrariesTask.kt`  | Lists the external libraries in one project's runtime classpath                          |
| `RepositoryList.kt`        | Reads `repositories.txt`, the repositories that publish each library's advisories        |
| `GitHub.kt`                | Reads advisories through `gh`                                                            |
| `Version.kt`, `Matching.kt`| Compares versions, and reads the ranges and library names maintainers type by hand       |
| `AdvisoryCheck.kt`         | Decides which advisories apply and which fail the build                                  |
| `AdvisoriesTask.kt`        | The `advisories` task: runs the check and prints the result                              |

The check passes only when it was completed. Text that can't be read is `Answer.UNREADABLE`, not `NO`, and counts as
applying. That includes a version with a qualifier `Version.kt` doesn't list, because `4.2-and-later` looks like one,
and a range that is only a version, because maintainers write `3.0.0` for every release up to the fix. That one doesn't
reach back over the releases that another of the advisory's entries is about. The exception is coordinates or a
hyphenated name that aren't the library's, which are taken for another library's unless only the end of the group or a
`-jvm` differs. A call that fails, a reply that isn't what it should be, or a library that isn't in the list throws
`IncompleteCheckException`.

The tests don't call GitHub. The unit tests use a MockK `GitHub`, and the functional ones a script in place of `gh`, which
the `advisories.gh` Gradle property names.

To add a library to the list, put its line in
`advisories/src/main/resources/com/pambrose/advisories/repositories.txt`, whose header describes the format. Check that the
repository is the one that really publishes the library's advisories. Use a group's entry only when all of the group's
libraries come from the repositories it names, because the others would be checked against the wrong project and pass.

### Adding a New Plugin

1. Create a new `Plugin<Project>` class in `src/main/kotlin/com/pambrose/`
2. Register it in the `gradlePlugin.plugins` block in `build.gradle.kts` using `plugin("ClassName", "id-suffix")`

### Versions Referenced From Plugin Code

Runtime-injected dependency versions (e.g. logback-classic and kotest in `TestingPlugin`) are declared in
`gradle/libs.versions.toml` so Dependabot can track them, and on the `injectedDefaults` configuration so
`dependencyUpdates` (`make versions`) can. The `generateBuildConfig` task
writes an internal `com.pambrose.BuildConfig` object into `build/generated/sources/buildconfig/`
that exposes these as Kotlin constants. To add another such version:

1. Add the entry to `[versions]` in `libs.versions.toml`, plus a `[libraries]` entry that references it
   via `version.ref`. Dependabot ignores `[versions]` entries no library or plugin references, even if
   nothing in the build uses the library.
2. Declare the library on the `injectedDefaults` configuration in `build.gradle.kts`. `dependencyUpdates`
   only checks dependencies declared on a resolvable configuration, so a catalog entry alone is invisible
   to `make versions`.
3. Add a `const val` to the `generateBuildConfig` task's generated file in `build.gradle.kts`.
4. Reference it from the plugin as `BuildConfig.<NAME>`.

### The Kotlin Gradle Plugin

**Don't make the Kotlin Gradle Plugin a dependency of the root artifact.** None of the plugins use it, and it would raise
the Kotlin version of every build that applies one of them and is behind it. `ArtifactTest` checks the dependencies the
artifact is published with. The functional tests get it through `functionalTestPlugins` in `build.gradle.kts`, because
TestKit loads the plugins under test where Kotlinter can't see the Kotlin plugin that a test's build applies.

## Branches

Pull requests go to `develop`, never `master`: open them with `gh pr create --base develop`, since GitHub offers
`master`, the default branch, as the base. Branch from, plan against, and rebase onto `origin/develop`. `master` holds
the last release, which GitHub shows visitors and whose KDocs GitHub Pages serves. Only `make release` moves it,
fast-forwarding it to the release commit on `develop` (`make release-promote`), so never squash, merge, or rebase
`develop` into it, which would leave the two histories apart. The `Base Branch` workflow fails a pull request into
`master` from any branch but a `hotfix/` one, and `master`'s branch protection requires it. Both branches' protection
requires the CI checks, strictly, so a pull request goes behind when its base moves.

A fix the last release can't wait for goes to `master` from a `hotfix/` branch (see Hotfixes). `master` is then merged
into `develop`, so `develop` again holds everything `master` does and the next release can fast-forward it.
`make release-check` fails a release that couldn't.

## Dependency Updates

`.github/dependabot.yml` opens weekly PRs for the version catalog and GitHub Actions, grouping minor and
patch bumps, and waits 7 days after a release before proposing it. Actions are pinned to commit SHAs;
Dependabot updates each SHA together with its `# vX.Y.Z` comment. Dependabot only edits the catalog and
the workflows, so a PR that bumps an injected default (logback, kotest)
or Kotlin still needs by hand: the `llms.txt` Tech Stack, the hardcoded `kotlin("jvm") version` in the
test fixtures, and the CHANGELOG/RELEASE_NOTES entries. The Gradle wrapper is excluded from Dependabot;
bump `gradle-wrapper` in `libs.versions.toml` and run `make upgrade-wrapper`.

Version updates go to `develop` (`target-branch`), but security updates always open against `master`, whatever the
config says: retarget each with `gh pr edit <number> --base develop`. Dependabot reads the config from `master`, so a
change to it takes effect at the next release.

## CI

Each workflow in `.github/workflows/` runs on pull requests to `develop` and `master`, and all but `base-branch.yml` on
pushes to them:

| Workflow          | Purpose                                                                                 |
|-------------------|-----------------------------------------------------------------------------------------|
| `tests.yml`       | Runs `./gradlew test` on JDK 17                                                         |
| `zizmor.yml`      | Audits the workflows and `dependabot.yml` with zizmor; findings go to the Security tab and do not fail the job |
| `dokka.yml`       | Builds the KDoc HTML and, on pushes to `master`, deploys it to GitHub Pages             |
| `base-branch.yml` | Fails a pull request into `master` from any branch but a `hotfix/` one                  |

`make ci` runs the first three's checks locally: zizmor, then `./gradlew clean test dokkaGeneratePublicationHtml`.
Unlike the workflow, it fails on zizmor findings.

Keep `make zizmor` free of findings when editing workflows. It runs offline unless `GH_TOKEN` is set, while
CI also runs the online audits (`make ci` also uses the `gh` login). The workflows follow zizmor's hardening
rules:

- Pin every action to a full commit SHA with a `# vX.Y.Z` comment.
- Set `permissions: { }` at the workflow level and grant each job only what it needs, with a comment on
  each grant.
- Check out with `persist-credentials: false`.

## Releasing

The version lives in `gradle.properties` (`version=`). Everything else that names it must be
bumped by hand in the same commit — nothing derives it:

1. `gradle.properties` -- `version=<new>`
2. `README.md` -- plugin `version "<new>"` snippets, the `pambrose-plugins` and `pambrose-advisories`
   catalog entries, and the Kotlin badge if the Kotlin version changed
3. `llms.txt` -- the `Group/artifact:` lines, the usage snippet, and the `Tech Stack` versions
4. `CHANGELOG.md` -- a new `## [<new>] - YYYY-MM-DD` section plus a `[<new>]:` compare link at the
   bottom
5. `RELEASE_NOTES.md` -- a new `## v<new> — YYYY-MM-DD` narrative section at the top

`AGENTS.md` intentionally carries no version numbers; the `Tech Stack` section that once did was
removed in 1.1.3 after drifting out of date twice.

### Publishing

Every publish releases both artifacts, at the same version. When adding a module that is published, add its artifact to
`MAVEN_ARTIFACTS` in the Makefile.

`make release` cuts the release once the bump commit is on `develop` and its CI has passed. It runs
`make release-check`, a clean build, and the tests, then asks before running `make publish-maven-central`. After the
publish, `make release-tag` tags HEAD with the version as a lightweight tag and pushes the tag, and
`make release-promote` fast-forwards `master` to it, which deploys the KDocs. `make release` does not create the GitHub
release. It ends by printing the `gh release create` command and the `**Full Changelog**` link for it.

`make release-check` publishes nothing. It fails unless all of these hold:

- the checkout is a clean `develop` that matches `origin/develop`, and `master` can fast-forward to it
- the version is final, and neither artifact has it on Maven Central yet
- CHANGELOG.md and RELEASE_NOTES.md have dated sections for the version, and CHANGELOG.md has its compare link
- the files steps 2–3 bump name the version and no longer name the previous version where those steps bump it
- any existing tag for the version is on HEAD
- every CI check for HEAD passed, including each job in `RELEASE_REQUIRED_JOBS`

When renaming a workflow job, update `RELEASE_REQUIRED_JOBS` in the Makefile and the required checks in both branches'
protection. When adding a file to steps 2–3,
update `RELEASE_VERSION_FILES`.

`make publish-maven-central` (or `make publish-snapshot` for a `-SNAPSHOT`) signs with the GPG key that
`GPG_SIGNING_KEY_ID` names. It reads the other secrets from the macOS keychain: the signing passphrase
(`gradle-signing-password`, account `gpg-signing`) and the Maven Central user token (`maven-central-username` and
`maven-central-password`, account `maven-central`). The Makefile's `GPG_ENV` and `MAVEN_CENTRAL_ENV` pass them to that
one Gradle command as `ORG_GRADLE_PROJECT_*` variables. Before that, `_check-gpg-env` and `_check-maven-central-env`
fail with an error that names any missing entry and prints no secret. Keep the credentials in the keychain: do not add
them to `gradle.properties`, `~/.gradle/gradle.properties`, or the build script. README.md's "Publishing to Maven
Central" section has the commands that create the keychain entries.

### Hotfixes

A fix the last release can't wait for goes to `master`, since `develop` holds work the release doesn't have:

1. Branch from `master` with a `hotfix/` name (`git switch --no-track -c hotfix/<name> origin/master`), the only
   branches the `Base Branch` check lets into `master`. Make the fix and the version bump there, and open its pull
   request with `gh pr create --base master`.
2. Once it's merged, run `make release RELEASE_BRANCH=master` from an up-to-date `master` checkout.
   `make release-promote` then has nothing to push.
3. Merge `master` into `develop`, through a branch of `develop`:

   ```bash
   git fetch origin
   git switch --no-track -c merge-master-into-develop origin/develop
   git merge --no-ff origin/master
   git push -u origin merge-master-into-develop
   gh pr create --base develop
   ```

   Where the changelogs conflict, keep `develop`'s `Unreleased` section above the hotfix's. Once the checks pass, merge
   it with a merge commit, never a squash: `gh pr merge <number> --merge`. Don't open the pull request from `master`
   itself: it's behind `develop`, so it can't merge, and GitHub's **Update branch** button would merge `develop` into
   `master`.
