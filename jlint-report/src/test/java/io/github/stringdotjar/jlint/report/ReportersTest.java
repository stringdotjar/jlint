/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.SourceRange;
import io.github.stringdotjar.jlint.api.TextEdit;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;

class ReportersTest {

  private static final Path BASE = Path.of("/project").toAbsolutePath();

  private static final RuleMeta LINE_LENGTH = RuleMeta.builder("line-length")
      .category(Category.STYLE)
      .summary("Lines must be short.")
      .description("Long lines are hard to read.")
      .build();

  private static final RuleMeta NO_TABS = RuleMeta.builder("no-tabs")
      .category(Category.STYLE)
      .summary("Tabs are not allowed.")
      .level(Level.OFF)
      .build();

  private static final ReportContext CONTEXT = new ReportContext(BASE, List.of(LINE_LENGTH, NO_TABS), "1.2.3");

  private static final Finding WARNING = new Finding("line-length", Level.WARN, "Line is too long.",
      BASE.resolve("src/B.java"), new SourceRange(10, 20, 2, 3, 2, 13));

  private static final Finding ERROR = new Finding("no-tabs", Level.ERROR, "Tab, here: 100%.",
      BASE.resolve("src/A.java"), new SourceRange(4, 5, 1, 5, 1, 6),
      Fix.of("Replace the tab.", TextEdit.replace(4, 5, "  ")));

  private static final Finding INFO = new Finding("unknown-rule", Level.INFO, "Note.\nSecond line.",
      Path.of("/elsewhere/C.java").toAbsolutePath(), new SourceRange(0, 0, 1, 1, 1, 1));

  private static String render(ReportFormat format, Collection<Finding> findings) throws IOException {
    StringBuilder out = new StringBuilder();
    format.create(CONTEXT).write(findings, out);
    return out.toString();
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> parse(String json) {
    return (Map<String, Object>) new Load(LoadSettings.builder().build()).loadFromString(json);
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> map(Object value) {
    return (Map<String, Object>) value;
  }

  @SuppressWarnings("unchecked")
  private static List<Object> list(Object value) {
    return (List<Object>) value;
  }

  @Test
  void formatsParseAndCreate() {
    assertEquals(ReportFormat.SARIF, ReportFormat.parse(" SARIF "));
    assertEquals("github", ReportFormat.GITHUB.id());
    assertThrows(IllegalArgumentException.class, () -> ReportFormat.parse("xml"));
    assertInstanceOf(ConsoleReporter.class, ReportFormat.CONSOLE.create(CONTEXT));
    assertInstanceOf(JsonReporter.class, ReportFormat.JSON.create(CONTEXT));
    assertInstanceOf(SarifReporter.class, ReportFormat.SARIF.create(CONTEXT));
    assertInstanceOf(GitHubReporter.class, ReportFormat.GITHUB.create(CONTEXT));
  }

  @Test
  void contextDisplaysPaths() {
    assertEquals("src/A.java", CONTEXT.display(BASE.resolve("src/A.java")));
    assertEquals("src/A.java", CONTEXT.display(Path.of("src/A.java")));
    assertTrue(CONTEXT.display(Path.of("/elsewhere/C.java").toAbsolutePath()).endsWith("elsewhere/C.java"));
    assertFalse(CONTEXT.relative(Path.of("/elsewhere/C.java").toAbsolutePath()).isPresent());
    assertEquals(NO_TABS, CONTEXT.rule("no-tabs").orElseThrow());
    assertFalse(CONTEXT.rule("missing").isPresent());
  }

  @Test
  void consoleGroupsByFileAndSummarizes() throws IOException {
    String text = render(ReportFormat.CONSOLE, List.of(WARNING, ERROR, INFO));
    String[] lines = text.split("\n", -1);
    assertTrue(lines[0].endsWith("elsewhere/C.java:1:1: info [unknown-rule] Note."), lines[0]);
    assertEquals("", lines[2]);
    assertEquals("src/A.java:1:5: error [no-tabs] Tab, here: 100%.", lines[3]);
    assertEquals("", lines[4]);
    assertEquals("src/B.java:2:3: warn [line-length] Line is too long.", lines[5]);
    assertEquals("", lines[6]);
    assertEquals("3 problems (1 error, 1 warning, 1 info) in 3 files; 1 can be fixed automatically.", lines[7]);
  }

  @Test
  void consoleSummaryWithoutFixesAndWithPlurals() throws IOException {
    Finding second = new Finding("line-length", Level.WARN, "Again.", WARNING.file(), WARNING.range());
    String text = render(ReportFormat.CONSOLE, List.of(WARNING, second));
    assertTrue(text.endsWith("\n2 problems (0 errors, 2 warnings, 0 infos) in 1 file.\n"), text);
    assertFalse(text.contains("\n\nsrc"));
  }

  @Test
  void consoleReportsNoProblems() throws IOException {
    assertEquals("No problems found.\n", render(ReportFormat.CONSOLE, List.of()));
  }

  @Test
  void jsonContainsSummaryFindingsAndFixes() throws IOException {
    Map<String, Object> document = parse(render(ReportFormat.JSON, List.of(WARNING, ERROR)));
    assertEquals(JsonReporter.FORMAT_VERSION, document.get("version"));
    assertEquals("1.2.3", map(document.get("tool")).get("version"));
    Map<String, Object> summary = map(document.get("summary"));
    assertEquals(2, summary.get("total"));
    assertEquals(1, summary.get("errors"));
    assertEquals(1, summary.get("warnings"));
    assertEquals(0, summary.get("infos"));
    assertEquals(2, summary.get("files"));
    assertEquals(1, summary.get("fixable"));
    List<Object> findings = list(document.get("findings"));
    Map<String, Object> first = map(findings.get(0));
    assertEquals("no-tabs", first.get("rule"));
    assertEquals("error", first.get("level"));
    assertEquals("src/A.java", first.get("file"));
    assertEquals(1, first.get("line"));
    assertEquals(5, first.get("column"));
    assertEquals(4, first.get("start"));
    Map<String, Object> fix = map(first.get("fix"));
    assertEquals("Replace the tab.", fix.get("description"));
    assertEquals("  ", map(list(fix.get("edits")).get(0)).get("replacement"));
    assertFalse(map(findings.get(1)).containsKey("fix"));
  }

  @Test
  void sarifDescribesRulesResultsAndFixes() throws IOException {
    Map<String, Object> log = parse(render(ReportFormat.SARIF, List.of(WARNING, ERROR, INFO)));
    assertEquals("2.1.0", log.get("version"));
    assertEquals(SarifReporter.SCHEMA, log.get("$schema"));
    Map<String, Object> run = map(list(log.get("runs")).get(0));
    Map<String, Object> driver = map(map(run.get("tool")).get("driver"));
    assertEquals("jlint", driver.get("name"));
    List<Object> rules = list(driver.get("rules"));
    assertEquals(2, rules.size());
    Map<String, Object> lineLength = map(rules.get(0));
    assertEquals("Long lines are hard to read.", map(lineLength.get("fullDescription")).get("text"));
    assertEquals("warning", map(lineLength.get("defaultConfiguration")).get("level"));
    Map<String, Object> noTabs = map(rules.get(1));
    assertEquals("Tabs are not allowed.", map(noTabs.get("fullDescription")).get("text"));
    assertEquals("none", map(noTabs.get("defaultConfiguration")).get("level"));
    assertEquals("style", map(noTabs.get("properties")).get("category"));
    String root = (String) map(map(run.get("originalUriBaseIds")).get("%SRCROOT%")).get("uri");
    assertTrue(root.startsWith("file:") && root.endsWith("/"), root);

    List<Object> results = list(run.get("results"));
    Map<String, Object> outside = map(results.get(0));
    assertEquals("note", outside.get("level"));
    assertFalse(outside.containsKey("ruleIndex"));
    Map<String, Object> outsideArtifact = map(map(map(list(outside.get("locations")).get(0))
        .get("physicalLocation")).get("artifactLocation"));
    assertTrue(((String) outsideArtifact.get("uri")).startsWith("file:"));
    assertFalse(outsideArtifact.containsKey("uriBaseId"));

    Map<String, Object> error = map(results.get(1));
    assertEquals("error", error.get("level"));
    assertEquals(1, error.get("ruleIndex"));
    Map<String, Object> physical = map(map(list(error.get("locations")).get(0)).get("physicalLocation"));
    assertEquals("src/A.java", map(physical.get("artifactLocation")).get("uri"));
    assertEquals("%SRCROOT%", map(physical.get("artifactLocation")).get("uriBaseId"));
    Map<String, Object> region = map(physical.get("region"));
    assertEquals(1, region.get("startLine"));
    assertEquals(5, region.get("startColumn"));
    assertEquals(6, region.get("endColumn"));
    assertEquals(4, region.get("charOffset"));
    assertEquals(1, region.get("charLength"));
    Map<String, Object> fix = map(list(error.get("fixes")).get(0));
    Map<String, Object> change = map(list(fix.get("artifactChanges")).get(0));
    Map<String, Object> replacement = map(list(change.get("replacements")).get(0));
    assertEquals(4, map(replacement.get("deletedRegion")).get("charOffset"));
    assertEquals(1, map(replacement.get("deletedRegion")).get("charLength"));
    assertEquals("  ", map(replacement.get("insertedContent")).get("text"));

    Map<String, Object> warning = map(results.get(2));
    assertEquals("warning", warning.get("level"));
    assertEquals(0, warning.get("ruleIndex"));
    assertFalse(warning.containsKey("fixes"));
  }

  @Test
  void githubWritesEscapedWorkflowCommands() throws IOException {
    String text = render(ReportFormat.GITHUB, List.of(WARNING, ERROR, INFO));
    String[] lines = text.split("\n");
    assertTrue(lines[0].startsWith("::notice file="), lines[0]);
    assertTrue(lines[0].endsWith("::Note.%0ASecond line."), lines[0]);
    assertEquals("::error file=src/A.java,line=1,col=5,endLine=1,endColumn=6,title=jlint [no-tabs]::Tab, here: 100%25.",
        lines[1]);
    assertEquals("::warning file=src/B.java,line=2,col=3,endLine=2,endColumn=13,title=jlint [line-length]"
        + "::Line is too long.", lines[2]);
    assertEquals("a%3Ab%2Cc%25%0D", GitHubReporter.escapeProperty("a:b,c%\r"));
  }
}
