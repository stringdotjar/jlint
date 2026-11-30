/**
 * The linter entry point that runs inside the forked worker process of the Gradle plugin.
 *
 * <p>{@code LintRunner} is compiled for the newest JDK and is only loaded
 * in the worker, never on the Gradle daemon.
 */
@NullMarked
package io.github.stringdotjar.jlint.gradle.worker;

import org.jspecify.annotations.NullMarked;
