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
 * The reports of one lint task, one per output format.
 *
 * <pre>{@code
 * tasks.named<JlintCheck>("jlintMain") {
 *   reports {
 *     sarif { required = true }
 *   }
 * }
 * }</pre>
 */
public abstract class JlintReports {

  /** Creates the reports; Gradle calls this. */
  @Inject
  public JlintReports() {}

  /**
   * Returns the human-readable text report.
   *
   * @return the console report
   */
  @Nested
  public abstract JlintReport getConsole();

  /**
   * Returns the JSON report.
   *
   * @return the JSON report
   */
  @Nested
  public abstract JlintReport getJson();

  /**
   * Returns the SARIF 2.1.0 report.
   *
   * @return the SARIF report
   */
  @Nested
  public abstract JlintReport getSarif();

  /**
   * Returns the GitHub Actions annotation report.
   *
   * @return the GitHub report
   */
  @Nested
  public abstract JlintReport getGithub();

  /**
   * Configures the console report.
   *
   * @param action configures the report
   */
  public void console(Action<? super JlintReport> action) {
    action.execute(getConsole());
  }

  /**
   * Configures the JSON report.
   *
   * @param action configures the report
   */
  public void json(Action<? super JlintReport> action) {
    action.execute(getJson());
  }

  /**
   * Configures the SARIF report.
   *
   * @param action configures the report
   */
  public void sarif(Action<? super JlintReport> action) {
    action.execute(getSarif());
  }

  /**
   * Configures the GitHub report.
   *
   * @param action configures the report
   */
  public void github(Action<? super JlintReport> action) {
    action.execute(getGithub());
  }
}
