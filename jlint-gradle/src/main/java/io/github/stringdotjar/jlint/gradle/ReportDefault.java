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
   * @return the directory; when absent, console and GitHub reports are printed and JSON and SARIF reports go to
   *     {@code build/reports/jlint}
   */
  public abstract DirectoryProperty getOutputLocation();
}
