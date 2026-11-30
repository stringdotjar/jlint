/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputFile;

/**
 * One report of a lint task: whether it is written and where.
 *
 * <p>A report without an output location is printed to the console. {@code json} and {@code sarif} reports always
 * get a default file, so they are written next to the other build reports.
 */
public abstract class JlintReport {

  /** Creates the report; Gradle calls this. */
  public JlintReport() {}

  /**
   * Returns whether the report is produced.
   *
   * @return a property that is {@code true} when the report is written
   */
  @Input
  public abstract Property<Boolean> getRequired();

  /**
   * Returns the file the report is written to.
   *
   * @return the file; when absent the report goes to the console
   */
  @OutputFile
  @Optional
  public abstract RegularFileProperty getOutputLocation();
}
