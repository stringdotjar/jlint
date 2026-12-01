/**
 * The jlint Gradle plugin.
 *
 * <p>Applying {@link JlintPlugin} adds the {@code jlint} extension ({@link JlintExtension}) and, for every source set,
 * a lint task ({@link JlintCheck}), a fix task ({@link JlintFix}) and a baseline task ({@link JlintBaseline}), plus
 * the aggregates {@code jlintCheck}, {@code jlintFix} ({@link JlintFixAll}) and {@code jlintBaseline}.
 *
 * <p>The plugin classes compile for Java 17 and never load the linter itself. Every task forks a worker process on
 * a Java 25 toolchain and hands it a {@link JlintWorkParameters}; the worker module implements {@link JlintRunner}.
 *
 * <pre>{@code
 * plugins {
 *   java
 *   id("io.github.stringdotjar.jlint") version "1.0.0"
 * }
 *
 * jlint {
 *   maxWarnings = 10
 * }
 * }</pre>
 */
@NullMarked
package io.github.stringdotjar.jlint.gradle;

import org.jspecify.annotations.NullMarked;
