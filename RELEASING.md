# Releasing jlint

A release is made by pushing a version tag. The `Release` workflow (`.github/workflows/release.yml`) then builds the
project, publishes every module to Maven Central, optionally publishes the Gradle plugin to the Gradle Plugin Portal,
and creates a GitHub release that carries the command-line downloads.

## One-time setup

### Maven Central account and namespace

1. Sign in at <https://central.sonatype.com> and make sure the namespace `io.github.stringdotjar` is verified.
2. Open **Account**, then **Generate User Token**. Copy the user name and the password it shows.

### GPG key

Maven Central requires signed artifacts. Create a key (or reuse one) and publish its public half to a key server:

```sh
gpg --full-generate-key
gpg --list-secret-keys --keyid-format short        # the 8 characters after "rsa4096/" are the key id
gpg --keyserver keyserver.ubuntu.com --send-keys <KEY_ID>
```

Export the secret key as ASCII text for the secret `SIGNING_KEY`. The command prints the whole key; paste all of it,
including the BEGIN and END lines:

```sh
gpg --armor --export-secret-keys <KEY_ID>
```

The key id for `SIGNING_KEY_ID` is the last 8 characters of the key fingerprint.

### Repository secrets

Add these under **Settings, Secrets and variables, Actions, New repository secret**:

| Secret                    | Value                                                                  | Required |
|---------------------------|------------------------------------------------------------------------|----------|
| `MAVEN_CENTRAL_USERNAME`  | User name of the Central Portal user token                             | yes      |
| `MAVEN_CENTRAL_PASSWORD`  | Password of the Central Portal user token                              | yes      |
| `SIGNING_KEY`             | Armored secret key from `gpg --armor --export-secret-keys`             | yes      |
| `SIGNING_KEY_ID`          | Last 8 characters of the key fingerprint                               | yes      |
| `SIGNING_KEY_PASSWORD`    | Passphrase of the key                                                  | yes      |
| `GRADLE_PUBLISH_KEY`      | Key from <https://plugins.gradle.org> (**API Keys**)                   | no       |
| `GRADLE_PUBLISH_SECRET`   | Secret from the same page                                              | no       |

The workflow maps them to `ORG_GRADLE_PROJECT_mavenCentralUsername`, `ORG_GRADLE_PROJECT_mavenCentralPassword`,
`ORG_GRADLE_PROJECT_signingInMemoryKey`, `ORG_GRADLE_PROJECT_signingInMemoryKeyId`,
`ORG_GRADLE_PROJECT_signingInMemoryKeyPassword`, `GRADLE_PUBLISH_KEY` and `GRADLE_PUBLISH_SECRET`. Without the two
`GRADLE_PUBLISH_*` secrets the Gradle Plugin Portal step is skipped.

## Cutting a release

1. Set `version` in `gradle.properties` to the release version (for example `1.0.0`, no `-SNAPSHOT`) and add a
   section for it to `CHANGELOG.md`. Merge that to `master` and make sure CI is green.
2. Create and push the tag. It must be `v` followed by exactly the version in `gradle.properties`:

   ```sh
   git tag v1.0.0
   git push origin v1.0.0
   ```

3. Watch the **Release** run under the **Actions** tab. It fails early if the tag and `gradle.properties` disagree.
4. The release uses `publishToMavenCentral`, so the deployment stops once Central validates it and is not published
   yet. Open <https://central.sonatype.com/publishing/deployments>, check the files, and click **Publish** (or
   **Drop** to throw the deployment away). A published version is permanent and can never be changed or deleted.
   After that, set `version` back to the next `-SNAPSHOT` if you keep one.

## Dry run

Open **Actions, Release, Run workflow** and keep the `dry_run` input checked (the default). The workflow then builds
everything and publishes to the local Maven repository of the runner only. Nothing is uploaded and no GitHub
release is created. The version is read from `gradle.properties`, and the tag check is skipped.

## Verifying a release

- Central deployments: <https://central.sonatype.com/publishing/deployments> shows validation and publishing state.
- After publishing finishes (usually within about 30 minutes) check
  <https://central.sonatype.com/namespace/io.github.stringdotjar.jlint> or
  `https://repo1.maven.org/maven2/io/github/stringdotjar/jlint/jlint-cli/1.0.0/`. The plugin marker lives at
  `https://repo1.maven.org/maven2/io/github/stringdotjar/jlint/io.github.stringdotjar.jlint.gradle.plugin/1.0.0/`.
- Apply the plugin in a fresh project with `id("io.github.stringdotjar.jlint") version "1.0.0"` and run
  `./gradlew jlintCheck`. Until the plugin is on the Gradle Plugin Portal the project needs `mavenCentral()` in
  `pluginManagement.repositories`.
- Check that the GitHub release lists `jlint-1.0.0.zip` and `jlint-cli-1.0.0-all.jar`.

## Local check before tagging

```sh
./gradlew build
./gradlew publishToMavenLocal      # look in ~/.m2/repository/io/github/stringdotjar/jlint/
java -jar jlint-cli/build/libs/jlint-cli-1.0.0-all.jar --version
```
