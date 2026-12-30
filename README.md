# pambrose-gradle-plugins

![GitHub release (latest by date)](https://img.shields.io/github/v/release/pambrose/pambrose-gradle-plugins)
[![Maven Central](https://img.shields.io/maven-central/v/com.pambrose/pambrose-gradle-plugins)](https://central.sonatype.com/artifact/com.pambrose.pambrose-gradle-plugins)
[![Tests](https://github.com/pambrose/pambrose-gradle-plugins/actions/workflows/tests.yml/badge.svg)](https://github.com/pambrose/pambrose-gradle-plugins/actions/workflows/tests.yml)
[![Kotlin version](https://img.shields.io/badge/kotlin-2.5.0-red?logo=kotlin)](http://kotlinlang.org)
[![ktlint](https://img.shields.io/badge/ktlint%20code--style-%E2%9D%A4-FF4081)](https://pinterest.github.io/ktlint/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)

Shared Gradle convention plugins for Kotlin JVM projects.

## Available Plugins

### `com.pambrose.testing`

Configures all test tasks to use JUnit Platform with verbose logging (passed/skipped/failed/standard_error events,
full exception format, per-test standard streams suppressed).

When the consuming project applies the `java` plugin, a `ch.qos.logback:logback-classic` dependency is added to
`testRuntimeOnly` by default so libraries using SLF4J (directly or via `kotlin-logging`) get a logging backend
during tests.

When the consuming project applies the `org.jetbrains.kotlin.jvm` plugin, `io.kotest:kotest-runner-junit5` and
`org.jetbrains.kotlin:kotlin-test` are added to `testImplementation` by default. `kotlin-test` is declared without
a version so it resolves to the Kotlin plugin's version.

Configure via the `pambroseTesting` extension:

```kotlin
pambroseTesting {
  addLogbackClassic = false         // opt out entirely
  logbackVersion = "1.5.32"         // override the default version
  addKotest = false                 // opt out of kotest-runner-junit5
  kotestVersion = "6.1.10"          // override the default Kotest version
  addKotlinTest = false             // opt out of kotlin-test
}
```

### `com.pambrose.publishing`

Applies `maven-publish` and `java`, generates a sources JAR, and creates a `maven` publication from the `java`
component.

### `com.pambrose.envvar`

Loads environment variables from `.env` into all `JavaExec` and `Test` tasks. Lines starting with `#`
and blank lines are ignored. To use a different file, configure the `envvar` extension:

```kotlin
envvar {
  filename = "config/my.env"
}
```

The parsed values are also available via `envvar.vars` for use during build configuration:

```kotlin
afterEvaluate {
  println("API_KEY: ${envvar.vars["API_KEY"]}")
}
```

### `com.pambrose.kotlinter`

Applies the [kotlinter](https://github.com/jeremymailen/kotlinter-gradle) plugin and configures it with `checkstyle` and
`plain` reporters.

### `com.pambrose.advisories`

Adds an `advisories` task that checks the libraries a build ships against GitHub's security advisories, and fails when
one applies:

```
com.example:lib:1.0 (:app)
  GHSA-xxxx-xxxx-xxxx, critical, fixed in 1.1: Summary text
  https://github.com/example/lib/security/advisories/GHSA-xxxx-xxxx-xxxx
Checked 2 libraries in 1 module against GitHub's database and 3 advisories from 1 repository: 1 advisory applies
```

Apply it once, in the root project, and run `./gradlew advisories`. It is available from 1.3.0, in an artifact of its
own that has no dependencies, so it doesn't change the version of anything else on the build classpath:

```kotlin
plugins {
  id("com.pambrose.advisories") version "1.3.0"
}
```

It checks every library, direct or transitive, in the runtime classpath of each JVM module, and in that of each
multiplatform module's JVM target, at the version Gradle resolves. It doesn't check npm packages, such as those a
Kotlin/JS target brings. It looks in GitHub's advisory database and in the advisories each library's own repository
publishes, because many of those never reach the database.

It calls GitHub through [`gh`](https://cli.github.com), which must be installed and logged in. In GitHub Actions, give
the step a `GH_TOKEN`.

| Result                                                                         | Build                    |
|--------------------------------------------------------------------------------|--------------------------|
| An advisory with a fixed version, of any severity                              | Fails                    |
| A high or critical advisory with no fixed version, or one of unknown severity  | Fails                    |
| A low or medium advisory with no fixed version                                 | Passes, and lists it     |
| An ignored advisory                                                            | Passes, with the reason  |
| A library with no known repository, a failed GitHub call, or nothing to check  | Fails                    |

Maintainers type version ranges and library names by hand. An advisory that the task can't read counts as applying, and
the output says what couldn't be read.

Nothing needs configuring. When something does, use the `advisories` extension in the root project:

```kotlin
advisories {
  // Doesn't fail for this advisory, and prints the reason on every run
  ignore("GHSA-xxxx-xxxx-xxxx", "Only affects the servlet API, which this app doesn't use")

  // Who publishes a library's advisories, for a group or a group:name that the plugin's own list doesn't have. With no
  // repository after it, the library has none on GitHub.
  repository("com.example:some-library", "example/some-library")

  // Leaves out a project that isn't shipped
  exclude(":examples")

  // Also checks this version, such as one the build forces on its own tools
  library("com.example:some-tool:1.0")
}
```

## Usage

### From Maven Central

In your **settings.gradle.kts**, add Maven Central to the plugin repositories:

```kotlin
pluginManagement {
  repositories {
    mavenCentral()
    gradlePluginPortal()
  }
}
```

In your **build.gradle.kts**, apply the desired plugins:

```kotlin
plugins {
  id("com.pambrose.envvar") version "1.3.0"
  id("com.pambrose.kotlinter") version "1.3.0"
  id("com.pambrose.publishing") version "1.3.0"
  id("com.pambrose.testing") version "1.3.0"
}
```

No `resolutionStrategy` is needed — Gradle resolves plugin marker artifacts directly from Maven Central.

### From Local Maven

Publish the plugins locally:

```bash
./gradlew publishToMavenLocal
```

In your **settings.gradle.kts**:

```kotlin
pluginManagement {
  repositories {
    mavenLocal()
    gradlePluginPortal()
  }
}
```

In your **build.gradle.kts**:

```kotlin
plugins {
  id("com.pambrose.envvar") version "1.3.0"
  id("com.pambrose.kotlinter") version "1.3.0"
  id("com.pambrose.publishing") version "1.3.0"
  id("com.pambrose.testing") version "1.3.0"
}
```

### With Version Catalog (`libs.versions.toml`)

You can manage plugin versions centrally using a
[Gradle version catalog](https://docs.gradle.org/current/userguide/platforms.html#sub:version-catalog).

In your **gradle/libs.versions.toml**, define the version and plugin aliases:

```toml
[versions]
pambrose-advisories = "1.3.0"
pambrose-plugins = "1.3.0"

[plugins]
pambrose-advisories = { id = "com.pambrose.advisories", version.ref = "pambrose-advisories" }
pambrose-envvar = { id = "com.pambrose.envvar", version.ref = "pambrose-plugins" }
pambrose-kotlinter = { id = "com.pambrose.kotlinter", version.ref = "pambrose-plugins" }
pambrose-publishing = { id = "com.pambrose.publishing", version.ref = "pambrose-plugins" }
pambrose-testing = { id = "com.pambrose.testing", version.ref = "pambrose-plugins" }
```

In your **build.gradle.kts**, apply the plugins using `alias()`:

```kotlin
plugins {
  alias(libs.plugins.pambrose.envvar)
  alias(libs.plugins.pambrose.kotlinter)
  alias(libs.plugins.pambrose.publishing)
  alias(libs.plugins.pambrose.testing)
}
```

`com.pambrose.advisories` has a version of its own because it is a separate artifact, so either can be upgraded alone.
Apply it only in the root project.

The `pluginManagement` block in **settings.gradle.kts** is still required to configure the repository
(Maven Central or Maven Local) as shown in the sections above.

### Multi-Module Projects

In a multi-module project, declare plugin versions once in the root **build.gradle.kts** using `apply false`,
then apply them without a version in each subproject.

#### Root `build.gradle.kts`

Use `apply false` to resolve the plugin version without applying the plugin to the root project:

```kotlin
plugins {
  id("com.pambrose.envvar") version "1.3.0" apply false
  id("com.pambrose.kotlinter") version "1.3.0" apply false
  id("com.pambrose.publishing") version "1.3.0" apply false
  id("com.pambrose.testing") version "1.3.0" apply false
}
```

#### Subproject `build.gradle.kts`

Apply only the plugins each subproject needs, without specifying a version:

```kotlin
plugins {
  id("com.pambrose.testing")
  id("com.pambrose.kotlinter")
}
```

#### With Version Catalog

When using `libs.versions.toml`, the same pattern works with `alias()`:

Root **build.gradle.kts**:

```kotlin
plugins {
  alias(libs.plugins.pambrose.testing) apply false
  alias(libs.plugins.pambrose.kotlinter) apply false
  // ... other plugins as needed
}
```

Subproject **build.gradle.kts**:

```kotlin
plugins {
  alias(libs.plugins.pambrose.testing)
  alias(libs.plugins.pambrose.kotlinter)
}
```

#### Applying to All Subprojects

To apply a plugin to every subproject, use a `subprojects` block in the root **build.gradle.kts**:

```kotlin
subprojects {
  apply(plugin = "com.pambrose.testing")
}
```

## Building

```bash
./gradlew build
```

The Makefile wraps common tasks; `make help` lists them all. A few useful ones:

```bash
make ci            # run the same checks as GitHub Actions, from a clean build
make tests         # run the test suite
make versions      # list outdated dependencies, including the versions TestingPlugin injects
make versions-all  # the full dependency report, up-to-date dependencies included
make zizmor        # audit the GitHub Actions workflows (requires zizmor)
make release-check # check that the checkout is ready to release the version in gradle.properties
make release       # check, build, test, publish to Maven Central (asks first), tag the release, and move master to it
```

GitHub Actions runs the test suite and a [zizmor](https://docs.zizmor.sh) security audit of the workflows on every
push and pull request to `develop` and `master`. Pull requests go to `develop`; `master` holds the last release.

### Publishing to Maven Central

`make publish-maven-central` publishes and releases the version in `gradle.properties`, and `make publish-snapshot`
publishes a `-SNAPSHOT` of it. Both sign with the GPG key that `GPG_SIGNING_KEY_ID` names and read their other secrets
from the macOS keychain:

| Keychain service          | Account         | Holds                                                 |
|---------------------------|-----------------|-------------------------------------------------------|
| `gradle-signing-password` | `gpg-signing`   | The GPG signing key's passphrase                      |
| `maven-central-username`  | `maven-central` | The name of a user token from central.sonatype.com    |
| `maven-central-password`  | `maven-central` | That user token's password                            |

The Makefile passes them as `ORG_GRADLE_PROJECT_*` environment variables to the publishing command only, so they never
go in `~/.gradle/gradle.properties`, which every Gradle build on the machine reads. Add the entries once; each command
prompts for its value, which keeps it out of the shell history:

```bash
security add-generic-password -a gpg-signing -s gradle-signing-password -U -w
security add-generic-password -a maven-central -s maven-central-username -U -w
security add-generic-password -a maven-central -s maven-central-password -U -w
```

Both targets check for the key and the entries before Gradle runs. If one is missing, they stop with an error that
names it without printing any secret.

`make release` wraps `make publish-maven-central` for a final release. It publishes only from a clean `develop` that
matches `origin/develop`, and only after HEAD's GitHub CI has passed and the version bumps are in place. It then runs a
clean build and the tests, and asks before publishing. Once the publish succeeds, it tags HEAD with the version, pushes
the tag, fast-forwards `master` to it, and prints the `gh release create` command for the GitHub release.
`make release-check` runs the same checks and publishes nothing.