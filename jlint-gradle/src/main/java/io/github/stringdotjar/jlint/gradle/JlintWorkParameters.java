/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;
import org.gradle.workers.WorkParameters;

/**
 * The input of one jlint worker run.
 *
 * <p>Think of it as the order form that travels from the Gradle daemon to the forked worker process. It only holds
 * Gradle types and plain values, never jlint types, because the daemon may run on an older JDK than the one that
 * runs the linter and so must not load any class compiled for the newer JDK.
 *
 * <p>The worker reads the form, runs {@link #getMode()}, and writes a small properties file to
 * {@link #getResultFile()} that the task reads back after the worker finished. That file has the keys
 * {@code errors}, {@code warnings}, {@code infos}, {@code files} and {@code baselined}, plus {@code configError}
 * (a multi-line message) when the configuration was invalid, plus {@code applied}, {@code skipped} and
 * {@code changed} after a fix run.
 */
public interface JlintWorkParameters extends WorkParameters {

  /** The mode that lints and reports. */
  String CHECK = "check";

  /** The mode that applies automatic fixes. */
  String FIX = "fix";

  /** The mode that records the current findings as the baseline. */
  String BASELINE = "baseline";

  /** The prefix of a report entry that has no file, meaning it is printed to the console. */
  String CONSOLE_TARGET = "";

  /**
   * Returns what the worker should do.
   *
   * @return {@link #CHECK}, {@link #FIX} or {@link #BASELINE}
   */
  Property<String> getMode();

  /**
   * Returns the Java files to process.
   *
   * @return the source files
   */
  ConfigurableFileCollection getSources();

  /**
   * Returns the configuration file.
   *
   * @return the file, or nothing to use the default configuration
   */
  RegularFileProperty getConfigFile();

  /**
   * Returns the baseline file to apply (check and fix) or to write (baseline mode).
   *
   * @return the file, or nothing to use the one named in the configuration
   */
  RegularFileProperty getBaseline();

  /**
   * Returns whether the baseline is applied in check and fix mode.
   *
   * @return {@code false} to report every finding; when unset the baseline is applied
   */
  Property<Boolean> getUseBaseline();

  /**
   * Returns the directory that reports show paths relative to.
   *
   * @return usually the root project directory
   */
  DirectoryProperty getBaseDir();

  /**
   * Returns the directory of the incremental cache.
   *
   * @return the directory, or nothing to run without a cache
   */
  DirectoryProperty getCacheDir();

  /**
   * Returns the class path that typed rules attribute against.
   *
   * @return the entries; empty when typed analysis is off
   */
  ConfigurableFileCollection getClasspath();

  /**
   * Returns the Java release passed to javac.
   *
   * @return the release, or nothing to use the one from the configuration
   */
  Property<Integer> getRelease();

  /**
   * Returns whether typed rules may run.
   *
   * @return {@code true} to attribute the sources
   */
  Property<Boolean> getTyped();

  /**
   * Returns the maximum number of fix passes.
   *
   * @return the pass limit, used in {@link #FIX} mode only
   */
  Property<Integer> getFixPasses();

  /**
   * Returns whether fixes are only previewed.
   *
   * @return {@code true} to print a diff instead of changing files; used in {@link #FIX} mode only
   */
  Property<Boolean> getDryRun();

  /**
   * Returns the jlint version written into machine-readable reports.
   *
   * @return the version
   */
  Property<String> getToolVersion();

  /**
   * Returns the reports to write.
   *
   * @return entries of the form {@code format=absolute-path}, or {@code format=} to print to the console
   */
  ListProperty<String> getReports();

  /**
   * Returns where the worker writes its result.
   *
   * @return a properties file
   */
  RegularFileProperty getResultFile();
}
