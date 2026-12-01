# Compiling & Testing

This guide walks you through every step from a clean machine to building jlint, running its tests, and trying your
changes on a real project with the command line or the Gradle plugin. It covers the prerequisites, IntelliJ IDEA setup
on all major platforms, and the most common mistakes.

---

## Table of contents

1. [Prerequisites](#prerequisites)
2. [Getting the source](#getting-the-source)
3. [IntelliJ IDEA setup](#intellij-idea-setup)
4. [Building](#building)
5. [How to run unit tests](#how-to-run-unit-tests)
6. [Trying your changes on a real project](#trying-your-changes-on-a-real-project)
7. [Regenerating the reference docs](#regenerating-the-reference-docs)
8. [Troubleshooting](#troubleshooting)

---

## Prerequisites

### 1. GitHub account and Git

- **GitHub account**: If you only need to build and test locally, you can clone the repository without an account.
  To contribute (fork, open pull requests), create a free account at [github.com](https://github.com).
- **Git**: You need Git to clone the repository and switch branches.

| Platform                    | How to install Git                                                                                                     |
|-----------------------------|------------------------------------------------------------------------------------------------------------------------|
| **Windows**                 | Download and run the installer from [git-scm.com](https://git-scm.com/download/win). The default options are fine.     |
| **macOS**                   | Either install the Xcode Command Line Tools (`xcode-select --install`) or use Homebrew: `brew install git`.            |
| **Linux (Ubuntu / Debian)** | `sudo apt update && sudo apt install git`                                                                              |
| **Linux (Fedora / RHEL)**   | `sudo dnf install git`                                                                                                 |
| **Linux (Arch)**            | `sudo pacman -S git`                                                                                                   |
| **Linux (openSUSE)**        | `sudo zypper install git`                                                                                              |

Verify: open a new terminal and run `git --version`.

### 2. Java (JDK 25 with Eclipse Temurin)

jlint requires **Java 25**. The build uses the Gradle wrapper (Gradle 9.x), so you do not need to install Gradle
yourself. IntelliJ IDEA and your command line must both use JDK 25.

**Use Eclipse Temurin:** install
**[Eclipse Temurin 25 (Adoptium)](https://adoptium.net/temurin/releases/?package=jdk&version=25)**, the open-source
HotSpot JDK that CI uses too. After installing, `java -version` should show **25** and mention `OpenJDK`.

#### Windows

- Download the **Windows x64** JDK 25 MSI from the
  [Adoptium Temurin downloads](https://adoptium.net/temurin/releases/?package=jdk&version=25) page.
- Run the installer. Enable "Set JAVA_HOME" and "Add to PATH" if offered.
- **Set JAVA_HOME (if the installer did not)**
  - **Settings -> System -> About -> Advanced system settings -> Environment Variables**.
  - **System variables -> New**: `JAVA_HOME` = the Temurin folder (for example
    `C:\Program Files\Eclipse Adoptium\jdk-25.x.x`).
  - **Path** -> **New** -> `%JAVA_HOME%\bin`.
  - Restart the terminal.
- **Verify**: `java -version` and `javac -version` both show **25**.

#### macOS

- **Option A (Homebrew)**: `brew install --cask temurin@25`, then point `JAVA_HOME` at the install under
  `/Library/Java/JavaVirtualMachines/`.
- **Option B (installer)**: download the **macOS** JDK 25 `.pkg` from
  [Adoptium Temurin downloads](https://adoptium.net/temurin/releases/?package=jdk&version=25) and install it.
- **Verify**: `java -version` and `javac -version` both show **25**.

#### Linux

Adoptium maintains official package repositories for the major distributions.

**Ubuntu / Debian:**

```bash
wget -qO- https://packages.adoptium.net/artifactory/api/gpg/key/public \
  | sudo gpg --dearmor -o /usr/share/keyrings/adoptium.gpg
echo "deb [signed-by=/usr/share/keyrings/adoptium.gpg] \
  https://packages.adoptium.net/artifactory/deb $(lsb_release -cs) main" \
  | sudo tee /etc/apt/sources.list.d/adoptium.list
sudo apt update && sudo apt install -y temurin-25-jdk
```

**Fedora / RHEL:**

```bash
sudo dnf install https://packages.adoptium.net/artifactory/rpm/fedora/$(rpm -E %fedora)/adoptium.repo
sudo dnf install -y temurin-25-jdk
```

**Arch:**

```bash
sudo pacman -S jdk25-openjdk
```

(Arch ships HotSpot OpenJDK, which works the same as Temurin.)

- **Verify**: `java -version`, `javac -version`, and `echo $JAVA_HOME`.

---

## Getting the source

1. **Clone the repository**:

   ```bash
   git clone https://github.com/stringdotjar/jlint.git
   cd jlint
   ```

2. **If you are contributing**: fork the repository on GitHub, clone your fork, and add the upstream remote:

   ```bash
   git remote add upstream https://github.com/stringdotjar/jlint.git
   git fetch upstream
   git checkout master
   ```

3. **Branch off `master`** for development and pull requests (see [CONTRIBUTING.md](CONTRIBUTING.md)).

---

## IntelliJ IDEA setup

We recommend **IntelliJ IDEA** (the free Community Edition is enough). Its Gradle and Java support handle jlint's
multi-module build and the javac tree API well.

### Downloading IntelliJ via the Toolbox

The easiest way to install IntelliJ is the official **[JetBrains Toolbox](https://www.jetbrains.com/toolbox-app/)**.
It's free, doesn't need admin rights, and updates IntelliJ with one click.

#### Windows

1. Download the Toolbox from the [JetBrains Toolbox page](https://www.jetbrains.com/toolbox-app/) and run the `.exe`.
2. Toolbox launches automatically and appears in your system tray.
3. Find **IntelliJ IDEA** under **Available tools**, click **Install**, then **Launch**.

#### macOS

1. Download the Toolbox from the [JetBrains Toolbox page](https://www.jetbrains.com/toolbox-app/) (Apple Silicon or
   Intel), open the `.dmg`, and drag **JetBrains Toolbox** into **Applications**.
2. Launch it from the menu bar icon, find **IntelliJ IDEA** under **Available tools**, click **Install**, then
   **Launch**.

> [!TIP]
> If macOS says the developer cannot be verified, go to **System Settings -> Privacy & Security** and click
> **Open Anyway**.

#### Linux

- **Any distro**: download the `.tar.gz` from the [JetBrains Toolbox page](https://www.jetbrains.com/toolbox-app/),
  then run:

  ```bash
  tar -xzf jetbrains-toolbox-*.tar.gz
  ./jetbrains-toolbox-*/jetbrains-toolbox
  ```

- **Ubuntu / Debian (snap)**: `sudo snap install jetbrains-toolbox --classic`
- **Arch (AUR)**: `yay -S jetbrains-toolbox` or `paru -S jetbrains-toolbox`
- **Fedora / openSUSE (Flatpak)**: `flatpak install flathub com.jetbrains.Toolbox`

Then install **IntelliJ IDEA** from the Toolbox's **Available tools** list.

### Opening jlint

1. **File -> Open** and pick the `jlint` folder (the one with `settings.gradle.kts`). Trust the project when asked.
2. Set **File -> Project Structure -> Project -> SDK** to your **JDK 25**.
3. In **Settings -> Build, Execution, Deployment -> Build Tools -> Gradle**, set **Gradle JVM** to the same JDK 25.
4. Enable **EditorConfig support** (see [CONTRIBUTING.md](CONTRIBUTING.md#intellij-setup)).

Wait for the Gradle sync to finish; every module then shows up in the **Project** view.

---

## Building

From the repository root:

```bash
./gradlew build
```

This is the one command to run before every commit. It:

- compiles every module,
- runs every test and checks the coverage floor (70% of lines, 60% of branches),
- builds the Javadoc with every lint check turned on (warnings fail the build),
- checks that [`docs/`](docs) matches the rule metadata,
- lints jlint's own sources with jlint (`jlintSelf`), where warnings fail the build too.

If `jlintSelf` complains, `./gradlew jlintSelfFix` applies the safe automatic fixes.

> [!NOTE]
> Run only one Gradle build at a time. Two builds in the same folder wait for each other's locks and are slower than
> running them one after another.

---

## How to run unit tests

Run every test in every module, and check the coverage floor:

```bash
./gradlew test
```

While working on one module, you can run only its tests, which is much faster:

```bash
./gradlew :jlint-rules:test
```

Always finish with the root `./gradlew test` (or `./gradlew build`), because only the root task checks coverage
across all modules.

### Test coverage

The root `test` task aggregates the JaCoCo coverage of every module. The HTML report is written to
`build/reports/jacoco/testCodeCoverageReport/html/index.html`; open it in a browser to see which lines and branches
your tests miss.

---

## Trying your changes on a real project

Unit tests are the main safety net, but it is often worth seeing a change on a real code base.

### With the command line

Build the single runnable jar, which contains the linter and every built-in rule set:

```bash
./gradlew :jlint-cli:shadowJar
```

Then run it on any Java project:

```bash
java -jar /path/to/jlint/jlint-cli/build/libs/jlint-cli-1.0.0-all.jar check src
```

Replace `1.0.0` with the `version` in `gradle.properties`. `./gradlew :jlint-cli:cliZip` builds the release zip with
the `bin/jlint` wrappers as well.

### With the Gradle plugin

The plugin downloads the linter modules from the repositories of the project it is applied to, so publish every module
to your local Maven repository first:

```bash
./gradlew publishToMavenLocal
```

Then, in the test project, add `mavenLocal()` both for plugins and for dependencies:

```kotlin
// settings.gradle.kts
pluginManagement {
  repositories {
    mavenLocal()
    gradlePluginPortal()
  }
}
```

```kotlin
// build.gradle.kts
plugins {
  java
  id("io.github.stringdotjar.jlint") version "1.0.0"
}

repositories {
  mavenLocal()
  mavenCentral()
}
```

Run `./gradlew jlintCheck` in the test project. After every change to jlint, run `publishToMavenLocal` again.

---

## Regenerating the reference docs

The pages in [`docs/`](docs) are generated from the rule metadata. After changing a rule's description, options or
examples, or the templates in `jlint-docs`, run:

```bash
./gradlew generateDocs
```

and commit the updated files. Never edit `docs/` by hand; the build fails while it is out of date.

---

## Troubleshooting

### JAVA_HOME not set or wrong

- **Symptom**: Gradle or IntelliJ IDEA reports "JAVA_HOME is not set" or uses the wrong Java version.
- **Fix**: Set `JAVA_HOME` to the **JDK 25** folder (see [Java](#2-java-jdk-25-with-eclipse-temurin)). Open a **new**
  terminal, or restart IntelliJ IDEA, after changing environment variables.

### Wrong Java version

- **Symptom**: The build fails with "invalid target release" or "class file version" errors, or `java -version` is
  not 25.
- **Fix**: Make sure `JAVA_HOME` and `PATH` point to JDK 25. In IntelliJ IDEA, set both the **project SDK** and the
  **Gradle JVM** to JDK 25.

### Gradle wrapper not executable (Linux / macOS)

- **Symptom**: `./gradlew` fails with "Permission denied".
- **Fix**: Run `chmod +x gradlew`, then your Gradle command again.

### `jlintSelf` fails the build

- **Symptom**: The build stops at `jlintSelf` with warnings about jlint's own sources.
- **Fix**: Run `./gradlew jlintSelfFix` for the fixable findings and correct the rest by hand. Suppress a finding only
  when it is a genuine false positive, with a reason (`// jlint:ignore rule-id -- reason`), and report the false
  positive.

### Javadoc fails the build

- **Symptom**: `javadoc` reports a warning, such as a missing `@param` or a broken `{@link}`.
- **Fix**: Javadoc runs with every lint check as an error. Add the missing tag or fix the link; see
  [CONTRIBUTING.md](CONTRIBUTING.md#when-to-add-comments-and-javadoc).

### `docs/` is out of date

- **Symptom**: `check` fails and says the generated documentation differs.
- **Fix**: Run `./gradlew generateDocs` and commit the changes in `docs/`.

### Coverage below the floor

- **Symptom**: `coverageVerification` fails with a line or branch ratio below the minimum.
- **Fix**: Add tests for the new or changed code. Open the coverage report (see [Test coverage](#test-coverage)) to
  see what is missing.

### The test project does not pick up your change

- **Symptom**: The Gradle plugin or CLI in your test project still behaves the old way.
- **Fix**: Run `./gradlew publishToMavenLocal` (or rebuild the jar) again after every change, check that the version
  in the test project matches `gradle.properties`, and run the test project's build with `--refresh-dependencies`.

### Line endings (CRLF vs LF) on Windows

- **Symptom**: `./gradlew` fails with "bad interpreter" or similar (often in Git Bash or WSL).
- **Fix**: `gradlew` must use LF line endings. Run `git config core.autocrlf input` and check the file out again.

### IntelliJ IDEA does not pick up Gradle or the JDK

- **Fix**: **File -> Invalidate Caches / Restart**, then **Reload All Gradle Projects**.

### Gradle daemon or port issues

- **Symptom**: "Address already in use" or other daemon errors.
- **Fix**: Stop the Gradle daemons with `./gradlew --stop`, then run your build again.

If you hit an error not listed here, open an issue with your OS, Java version (`java -version`), Gradle version
(`./gradlew --version`), and the full error message.
