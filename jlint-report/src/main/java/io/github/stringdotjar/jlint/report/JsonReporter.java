/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.report;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Json;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.SourceRange;
import io.github.stringdotjar.jlint.api.TextEdit;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes findings as a jlint-specific JSON document, meant for scripts and other tools.
 *
 * <p>The document has this shape (version {@code 1}):
 *
 * <pre>{@code
 * {
 *   "version": 1,
 *   "tool": {"name": "jlint", "version": "1.0.0"},
 *   "summary": {"total": 1, "errors": 0, "warnings": 1, "infos": 0, "files": 1, "fixable": 1},
 *   "findings": [
 *     {
 *       "rule": "line-length", "level": "warn", "message": "Line is too long.",
 *       "file": "src/Foo.java", "line": 12, "column": 5, "endLine": 12, "endColumn": 40,
 *       "start": 311, "end": 346,
 *       "fix": {"description": "...", "edits": [{"start": 311, "end": 346, "replacement": "..."}]}
 *     }
 *   ]
 * }
 * }</pre>
 *
 * <p>The {@code fix} member is only present when the finding has a fix. Offsets are zero-based character offsets;
 * lines and columns are one-based.
 */
public final class JsonReporter implements Reporter {

  /** The version of the document format, increased whenever a member is removed or changes meaning. */
  public static final int FORMAT_VERSION = 1;

  private final ReportContext context;

  /**
   * Creates the reporter.
   *
   * @param context information about the run
   */
  public JsonReporter(ReportContext context) {
    this.context = context;
  }

  @Override
  public void write(Collection<Finding> findings, Appendable out) throws IOException {
    List<Finding> sorted = Findings.sorted(findings);
    Map<String, Object> document = new LinkedHashMap<>();
    document.put("version", FORMAT_VERSION);
    Map<String, Object> tool = new LinkedHashMap<>();
    tool.put("name", "jlint");
    tool.put("version", context.toolVersion());
    document.put("tool", tool);
    Map<String, Object> summary = new LinkedHashMap<>();
    summary.put("total", sorted.size());
    summary.put("errors", Findings.count(sorted, Level.ERROR));
    summary.put("warnings", Findings.count(sorted, Level.WARN));
    summary.put("infos", Findings.count(sorted, Level.INFO));
    summary.put("files", Findings.files(sorted));
    summary.put("fixable", Findings.fixable(sorted));
    document.put("summary", summary);
    List<Object> list = new ArrayList<>(sorted.size());
    for (Finding finding : sorted) {
      list.add(finding(finding));
    }
    document.put("findings", list);
    Json.write(document, out);
    out.append('\n');
  }

  private Map<String, Object> finding(Finding finding) {
    SourceRange range = finding.range();
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("rule", finding.ruleId());
    map.put("level", finding.level().id());
    map.put("message", finding.message());
    map.put("file", context.display(finding.file()));
    map.put("line", range.startLine());
    map.put("column", range.startColumn());
    map.put("endLine", range.endLine());
    map.put("endColumn", range.endColumn());
    map.put("start", range.start());
    map.put("end", range.end());
    Fix fix = finding.fix();
    if (fix != null) {
      Map<String, Object> fixMap = new LinkedHashMap<>();
      fixMap.put("description", fix.description());
      List<Object> edits = new ArrayList<>();
      for (TextEdit edit : fix.edits()) {
        Map<String, Object> editMap = new LinkedHashMap<>();
        editMap.put("start", edit.start());
        editMap.put("end", edit.end());
        editMap.put("replacement", edit.replacement());
        edits.add(editMap);
      }
      fixMap.put("edits", edits);
      map.put("fix", fixMap);
    }
    return map;
  }
}
