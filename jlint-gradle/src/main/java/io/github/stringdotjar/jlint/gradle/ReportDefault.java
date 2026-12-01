/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.Property;

/**
 * The project-wide default of one report format, applied to every lint task.
 *
 * <p>Every task writes its own file, named after the task (for example {@code jlintMain.json}), so the location is
 * a directory here and a single file on the task itself.
 */
public abstract class ReportDefault {

  /** Creates the default; Gradle calls this. */
  public ReportDefault() {}

  /**
   * Returns whether tasks produce this report by default.
   *
   * @return a property that is {@code true} when the report is written
   */
  public abstract Property<Boolean> getRequired();

  /**
   * Returns the directory that holds the report files of all tasks.
   *
   * @return the directory; JSON and SARIF default to {@code build/reports/jlint}, while console and GitHub have no
   *     default and are printed to the build output unless a directory is set
   */
  public abstract DirectoryProperty getOutputLocation();
}
