/**
 * The linter entry point that runs inside the forked worker process of the Gradle plugin.
 *
 * <p>{@link LintRunner} is compiled for Java 25, like the rest of the linter, and is only loaded in the worker, never
 * on the Gradle daemon, which may run an older JDK. The plugin finds it through the service loader and passes the
 * task settings as {@code JlintWorkParameters}; the runner writes the finding counts back to a small result file.
 */
@NullMarked
package io.github.stringdotjar.jlint.gradle.worker;

import org.jspecify.annotations.NullMarked;
