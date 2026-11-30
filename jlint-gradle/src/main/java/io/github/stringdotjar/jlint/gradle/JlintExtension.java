/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import org.gradle.api.Action;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Nested;

/**
 * The {@code jlint { ... }} block that configures the plugin.
 *
 * <p>Every setting is lazy, so values can come from other tasks or from the environment. All of them have a default,
 * so a project that applies the plugin works without any configuration.
 *
 * <pre>{@code
 * jlint {
 *   configFile = layout.projectDirectory.file("config/jlint.yml")
 *   typed = true
 *   maxWarnings = 10
 *   reports {
 *     sarif { required = true }
 *   }
 * }
 * }</pre>
 */
public abstract class JlintExtension {

  /** Creates the extension; Gradle calls this. */
  public JlintExtension() {}

  /**
   * Returns the configuration file.
   *
   * @return the file; defaults to {@code jlint.yml} (or {@code jlint.yaml}) in the root project directory, then in
   *     the project directory, and is absent when neither exists, which means the recommended preset
   */
  public abstract RegularFileProperty getConfigFile();

  /**
   * Returns the jlint version that runs the checks.
   *
   * @return the version; defaults to the version of the plugin
   */
  public abstract Property<String> getToolVersion();

  /**
   * Returns whether typed rules may run.
   *
   * <p>Typed rules need the compiled dependencies of the source set, so turning this on makes the lint tasks depend
   * on compiling the classes.
   *
   * @return {@code true} to run typed rules; defaults to {@code false}
   */
  public abstract Property<Boolean> getTyped();

  /**
   * Returns whether findings are reported without failing the build.
   *
   * @return {@code true} to never fail on findings; defaults to {@code false}
   */
  public abstract Property<Boolean> getIgnoreFailures();

  /**
   * Returns the number of warnings that is still accepted.
   *
   * @return the limit; when absent any number of warnings passes
   */
  public abstract Property<Integer> getMaxWarnings();

  /**
   * Returns the baseline file.
   *
   * @return the file; when absent the {@code baseline:} entry of the configuration is used, and when that is absent
   *     too, {@code jlint-baseline.yml} next to the configuration file (in the root project directory when there is
   *     no configuration file), which is also where {@code jlintBaseline} writes
   */
  public abstract RegularFileProperty getBaseline();

  /**
   * Returns whether a baseline is applied at all.
   *
   * <p>With {@code false} the check and fix tasks report every finding, even when a baseline file exists. The
   * baseline tasks are not affected, because they always record every finding.
   *
   * @return {@code false} to ignore the baseline; defaults to {@code true}
   */
  public abstract Property<Boolean> getUseBaseline();

  /**
   * Returns the directory of the incremental cache.
   *
   * @return the directory; defaults to {@code build/jlint-cache}
   */
  public abstract DirectoryProperty getCacheDir();

  /**
   * Returns the maximum number of passes that {@code jlintFix} makes.
   *
   * @return the limit; defaults to 10
   */
  public abstract Property<Integer> getFixPasses();

  /**
   * Returns the report defaults.
   *
   * @return the defaults for every task
   */
  @Nested
  public abstract ReportDefaults getReports();

  /**
   * Configures the report defaults.
   *
   * @param action configures the defaults
   */
  public void reports(Action<? super ReportDefaults> action) {
    action.execute(getReports());
  }
}
