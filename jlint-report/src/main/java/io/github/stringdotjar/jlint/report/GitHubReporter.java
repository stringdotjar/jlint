/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.report;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.SourceRange;
import java.io.IOException;
import java.util.Collection;

/**
 * Writes findings as GitHub Actions workflow commands, which GitHub shows as annotations on pull requests.
 *
 * <p>Each finding becomes one line such as:
 *
 * <pre>
 * ::warning file=src/Foo.java,line=12,col=5,endLine=12,endColumn=40,title=jlint [line-length]::Line is too long.
 * </pre>
 *
 * <p>Errors use {@code ::error}, warnings use {@code ::warning} and infos use {@code ::notice}. Paths are relative to
 * the context's base directory, which should be the repository root so that GitHub can match them to files. Values
 * are escaped as the workflow command syntax requires.
 */
public final class GitHubReporter implements Reporter {

  private final ReportContext context;

  /**
   * Creates the reporter.
   *
   * @param context information about the run
   */
  public GitHubReporter(ReportContext context) {
    this.context = context;
  }

  @Override
  public void write(Collection<Finding> findings, Appendable out) throws IOException {
    for (Finding finding : Findings.sorted(findings)) {
      out.append(format(finding)).append('\n');
    }
  }

  /**
   * Formats one finding as a workflow command, without a line break.
   *
   * @param finding the finding
   * @return the workflow command line
   */
  public String format(Finding finding) {
    String command = switch (finding.level()) {
      case ERROR -> "error";
      case WARN -> "warning";
      case INFO, OFF -> "notice";
    };
    SourceRange range = finding.range();
    return "::" + command
        + " file=" + escapeProperty(context.display(finding.file()))
        + ",line=" + range.startLine()
        + ",col=" + range.startColumn()
        + ",endLine=" + range.endLine()
        + ",endColumn=" + range.endColumn()
        + ",title=" + escapeProperty("jlint [" + finding.ruleId() + "]")
        + "::" + escapeData(finding.message());
  }

  static String escapeData(String text) {
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A");
  }

  static String escapeProperty(String text) {
    return escapeData(text).replace(":", "%3A").replace(",", "%2C");
  }
}
