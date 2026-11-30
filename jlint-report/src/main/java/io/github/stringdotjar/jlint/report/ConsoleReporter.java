/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.report;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Plurals;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;

/**
 * Writes findings as plain text for people reading a terminal.
 *
 * <p>Findings are grouped by file, with a blank line between files, and each finding is one line in the format
 * compilers use, which most editors and terminals turn into clickable links:
 *
 * <pre>
 * src/main/java/Foo.java:12:5: warn [line-length] Line is 131 characters long; the limit is 120.
 * </pre>
 *
 * <p>The report ends with a summary line such as {@code 3 problems (1 error, 2 warnings, 0 infos) in 2 files.} or
 * {@code No problems found.} The output contains no color codes; tools that want color can wrap this reporter.
 */
public final class ConsoleReporter implements Reporter {

  private final ReportContext context;

  /**
   * Creates the reporter.
   *
   * @param context information about the run
   */
  public ConsoleReporter(ReportContext context) {
    this.context = context;
  }

  @Override
  public void write(Collection<Finding> findings, Appendable out) throws IOException {
    List<Finding> sorted = Findings.sorted(findings);
    Path previous = null;
    for (Finding finding : sorted) {
      if (previous != null && !previous.equals(finding.file())) {
        out.append('\n');
      }
      previous = finding.file();
      out.append(format(finding)).append('\n');
    }
    if (sorted.isEmpty()) {
      out.append("No problems found.\n");
      return;
    }
    out.append('\n')
        .append(Plurals.count(sorted.size(), "problem", "problems"))
        .append(" (")
        .append(Plurals.count(Findings.count(sorted, Level.ERROR), "error", "errors"))
        .append(", ")
        .append(Plurals.count(Findings.count(sorted, Level.WARN), "warning", "warnings"))
        .append(", ")
        .append(Plurals.count(Findings.count(sorted, Level.INFO), "info", "infos"))
        .append(") in ")
        .append(Plurals.count(Findings.files(sorted), "file", "files"));
    int fixable = Findings.fixable(sorted);
    if (fixable > 0) {
      out.append("; ").append(String.valueOf(fixable)).append(" can be fixed automatically");
    }
    out.append(".\n");
  }

  /**
   * Formats one finding as a single line, without a line break.
   *
   * @param finding the finding
   * @return the line, such as {@code src/Foo.java:12:5: warn [line-length] Line is too long.}
   */
  public String format(Finding finding) {
    return context.display(finding.file()) + ":" + finding.range().startLine() + ":" + finding.range().startColumn()
        + ": " + finding.level().id() + " [" + finding.ruleId() + "] " + finding.message();
  }
}
