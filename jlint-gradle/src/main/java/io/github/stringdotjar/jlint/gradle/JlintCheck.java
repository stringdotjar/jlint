/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import org.gradle.api.Action;
import org.gradle.api.GradleException;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.Nested;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.TaskAction;

/**
 * Lints the Java sources of one source set and writes the requested reports.
 *
 * <p>The task fails when the linter finds an error, or more warnings than {@link #getMaxWarnings()} allows, unless
 * {@link #getIgnoreFailures()} is set. An invalid configuration always fails the task, and the message lists every
 * problem as {@code path:line:column}. The task is cacheable: when nothing it depends on changed, Gradle reuses the
 * reports of an earlier run, even from the build cache of another machine.
 *
 * <p>The plugin registers one task per source set, named {@code jlint<SourceSet>} (for example
 * {@code jlintMain}), plus the aggregate {@code jlintCheck}.
 */
@CacheableTask
public abstract class JlintCheck extends JlintWorkTask {

  /** Creates the task; Gradle calls this. */
  public JlintCheck() {}

  /**
   * Returns whether findings are reported without failing the build.
   *
   * @return {@code true} to never fail on findings
   */
  @Input
  public abstract Property<Boolean> getIgnoreFailures();

  /**
   * Returns the number of warnings that is still accepted.
   *
   * @return the limit; when absent any number of warnings passes
   */
  @Input
  @Optional
  public abstract Property<Integer> getMaxWarnings();

  /**
   * Returns the file the worker writes the finding counts to.
   *
   * @return a properties file; it is the output that makes the task cacheable even when only the console report
   *     is on
   */
  @Override
  @OutputFile
  public abstract RegularFileProperty getResultFile();

  /**
   * Returns the reports of this task.
   *
   * @return one entry per output format
   */
  @Nested
  public abstract JlintReports getReports();

  /**
   * Configures the reports of this task.
   *
   * @param action configures the reports
   */
  public void reports(Action<? super JlintReports> action) {
    action.execute(getReports());
  }

  /**
   * Runs the linter and fails the build when the findings are not acceptable.
   *
   * @throws GradleException if the configuration is invalid, or the findings exceed the limits
   */
  @TaskAction
  public void check() {
    List<String> targets = new ArrayList<>();
    List<String> files = new ArrayList<>();
    add(targets, files, "console", getReports().getConsole());
    add(targets, files, "json", getReports().getJson());
    add(targets, files, "sarif", getReports().getSarif());
    add(targets, files, "github", getReports().getGithub());
    Properties result = execute(JlintWorkParameters.CHECK, targets, 0, false);
    int errors = count(result, "errors");
    int warnings = count(result, "warnings");
    boolean tooManyWarnings = getMaxWarnings().isPresent() && warnings > getMaxWarnings().get();
    if ((errors > 0 || tooManyWarnings) && !getIgnoreFailures().get()) {
      throw new GradleException(failure(errors, warnings, tooManyWarnings, files));
    }
  }

  private String failure(int errors, int warnings, boolean tooManyWarnings, List<String> files) {
    StringBuilder message = new StringBuilder("jlint found ")
        .append(Plural.count(errors, "error", "errors")).append(" and ")
        .append(Plural.count(warnings, "warning", "warnings"));
    if (tooManyWarnings) {
      message.append(" (more than the allowed ")
          .append(Plural.count(getMaxWarnings().get(), "warning", "warnings")).append(")");
    }
    message.append('.');
    if (files.isEmpty()) {
      message.append(" See the console output above.");
    } else {
      message.append(" See the report: ").append(String.join(", ", files));
    }
    return message.toString();
  }

  private static void add(List<String> targets, List<String> files, String format, JlintReport report) {
    if (!report.getRequired().get()) {
      return;
    }
    File file = report.getOutputLocation().getAsFile().getOrNull();
    targets.add(format + "=" + (file == null ? JlintWorkParameters.CONSOLE_TARGET : file.getAbsolutePath()));
    if (file != null) {
      files.add(file.getAbsolutePath());
    }
  }
}
