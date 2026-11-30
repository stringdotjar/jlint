/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import javax.inject.Inject;
import org.gradle.api.Action;
import org.gradle.api.tasks.Nested;

/**
 * The project-wide report defaults of the {@code jlint} extension.
 *
 * <pre>{@code
 * jlint {
 *   reports {
 *     sarif { required = true }
 *     github { required = true }
 *   }
 * }
 * }</pre>
 *
 * <p>The console report is on by default. The GitHub report is on by default when the environment variable
 * {@code GITHUB_ACTIONS} is {@code true}. JSON and SARIF are off by default.
 */
public abstract class ReportDefaults {

  /** Creates the defaults; Gradle calls this. */
  @Inject
  public ReportDefaults() {}

  /**
   * Returns the default of the text report.
   *
   * @return the console default
   */
  @Nested
  public abstract ReportDefault getConsole();

  /**
   * Returns the default of the JSON report.
   *
   * @return the JSON default
   */
  @Nested
  public abstract ReportDefault getJson();

  /**
   * Returns the default of the SARIF report.
   *
   * @return the SARIF default
   */
  @Nested
  public abstract ReportDefault getSarif();

  /**
   * Returns the default of the GitHub Actions report.
   *
   * @return the GitHub default
   */
  @Nested
  public abstract ReportDefault getGithub();

  /**
   * Configures the console default.
   *
   * @param action configures the default
   */
  public void console(Action<? super ReportDefault> action) {
    action.execute(getConsole());
  }

  /**
   * Configures the JSON default.
   *
   * @param action configures the default
   */
  public void json(Action<? super ReportDefault> action) {
    action.execute(getJson());
  }

  /**
   * Configures the SARIF default.
   *
   * @param action configures the default
   */
  public void sarif(Action<? super ReportDefault> action) {
    action.execute(getSarif());
  }

  /**
   * Configures the GitHub default.
   *
   * @param action configures the default
   */
  public void github(Action<? super ReportDefault> action) {
    action.execute(getGithub());
  }
}
