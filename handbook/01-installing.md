# 1. Installing jlint

Previous: [Handbook home](README.md) | Next: [Your first configuration](02-first-config.md)

jlint comes in two forms that share the same rules and the same `jlint.yml`:

- The **Gradle plugin** is the best choice when your project already builds with Gradle. It lints every source set,
  hooks into `./gradlew check`, and needs no separate download.
- The **command-line tool** works anywhere: Maven projects, plain folders of `.java` files, pre-commit hooks, or
  just trying jlint out.

You can use both in the same project. They read the same configuration and report the same findings.

## The Gradle plugin

Add the plugin to the `plugins { }` block of your `build.gradle.kts`:

```kotlin
// build.gradle.kts
plugins {
  java
  id("io.github.stringdotjar.jlint") version "1.0.0"
}

repositories {
  mavenCentral()
}
```

The plugin is published to Maven Central. Until it is also listed on the Gradle Plugin Portal, tell Gradle to look
for plugins on Maven Central too, in `settings.gradle.kts`:

```kotlin
// settings.gradle.kts
pluginManagement {
  repositories {
    mavenCentral()
    gradlePluginPortal()
  }
}
```

The `repositories { mavenCentral() }` block in `build.gradle.kts` matters as well: the plugin itself is small, and it
downloads the actual linter from your project's repositories the first time it runs.

That's it. Run `./gradlew jlintCheck` and you will see findings, even without a `jlint.yml` (jlint then uses its
recommended preset).

The plugin runs the linter of its own version. To run another jlint version with the same plugin, for example to
try a newer release before updating the plugin, set `toolVersion`:

```kotlin
jlint {
  toolVersion = "1.0.0"
}
```

### Which Java versions does the plugin need?

The plugin is split into two parts, and each one has its own requirement:

| Part | Runs on | Needs |
|------|---------|-------|
| The plugin code | The Gradle daemon | Java 17 or newer |
| The linter | A separate worker process | Java 25 or newer |

**Why the split?** jlint parses your code with the Java 25 compiler, but many builds still run Gradle itself on an
older JDK. Keeping the heavy work in a separate process means you don't have to upgrade your Gradle JDK to use jlint.

The worker uses your project's [Java toolchain](https://docs.gradle.org/current/userguide/toolchains.html). If the
toolchain is Java 25 or newer, that is the JDK the linter runs on. If it is older, say Java 21, the plugin asks
Gradle for a Java 25 toolchain instead, so a JDK 25 has to be installed (or Gradle's toolchain auto-provisioning has
to be set up). Your sources are still checked as Java 21 code if you say so in `jlint.yml` with `java: 21` (see
[page 2](02-first-config.md)).

## The command-line tool

1. Download `jlint-1.0.0.zip` from the [releases page](https://github.com/stringdotjar/jlint/releases).
2. Unpack it anywhere. You get this layout:

   ```text
   jlint-1.0.0/
     bin/jlint            # for macOS and Linux
     bin/jlint.bat        # for Windows
     lib/jlint-cli-1.0.0-all.jar
   ```

3. Put the `bin` folder on your `PATH`.
4. Check that it works:

   ```sh
   jlint --version
   ```

   which prints `jlint 1.0.0`.

The command-line tool needs **Java 25 or newer**. The `bin/jlint` script uses the Java in `JAVA_HOME` if it is set,
and the `java` on your `PATH` otherwise. With an older Java it stops right away and says so:

```text
jlint: Java 25 or newer is required, but found Java 21 (/usr/lib/jvm/java-21-openjdk-amd64/bin/java).
jlint: Install Java 25 or point JAVA_HOME at it.
```

To pass options to the JVM, such as a larger heap, set `JLINT_OPTS`:

```sh
JLINT_OPTS="-Xmx1g" jlint check
```

If you prefer, skip the script and run the single jar directly. It contains everything jlint needs:

```sh
java -jar jlint-cli-1.0.0-all.jar --version
```

## Which one should I pick?

- Your project builds with Gradle: use the plugin, and keep the command-line tool around for quick experiments.
- Anything else: use the command-line tool.

---

Previous: [Handbook home](README.md) | Next: [Your first configuration](02-first-config.md)
