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
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.SourceRange;
import io.github.stringdotjar.jlint.api.TextEdit;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Writes findings as a SARIF 2.1.0 log, the format code scanning services such as GitHub code scanning import.
 *
 * <p>The log has one run whose tool driver lists every rule from the {@link ReportContext}, so services can show
 * rule descriptions even for rules without findings. File locations are relative to the {@code %SRCROOT%} base
 * identifier, which points at the context's base directory (always written with a trailing slash, as SARIF
 * requires); files outside it use absolute {@code file:} URIs.
 * Columns follow the SARIF default of counting UTF-16 code units, which matches jlint's own columns. Fixes are
 * written as SARIF fixes with character-offset regions.
 *
 * <p>Levels map as follows: {@code error} to {@code error}, {@code warn} to {@code warning}, {@code info} to
 * {@code note}, and a rule whose default level is {@code off} gets the default configuration level
 * {@code none}.
 */
public final class SarifReporter implements Reporter {

  /** The SARIF version written into the log. */
  public static final String SARIF_VERSION = "2.1.0";

  /** The schema URI written into the log. */
  public static final String SCHEMA = "https://json.schemastore.org/sarif-2.1.0.json";

  private static final String SOURCE_ROOT = "%SRCROOT%";

  private final ReportContext context;

  /**
   * Creates the reporter.
   *
   * @param context information about the run
   */
  public SarifReporter(ReportContext context) {
    this.context = context;
  }

  @Override
  public void write(Collection<Finding> findings, Appendable out) throws IOException {
    List<Object> rules = new ArrayList<>();
    Map<String, Integer> indexes = new HashMap<>();
    for (RuleMeta meta : context.rules()) {
      indexes.put(meta.id(), rules.size());
      rules.add(rule(meta));
    }
    Map<String, Object> driver = new LinkedHashMap<>();
    driver.put("name", "jlint");
    driver.put("version", context.toolVersion());
    driver.put("informationUri", "https://github.com/stringdotjar/jlint");
    driver.put("rules", rules);

    List<Object> results = new ArrayList<>();
    for (Finding finding : Findings.sorted(findings)) {
      results.add(result(finding, indexes));
    }

    Map<String, Object> run = new LinkedHashMap<>();
    run.put("tool", Map.of("driver", driver));
    String root = context.baseDirectory().toUri().toString();
    if (!root.endsWith("/")) {
      root += "/";
    }
    run.put("originalUriBaseIds", Map.of(SOURCE_ROOT, Map.of("uri", root)));
    run.put("columnKind", "utf16CodeUnits");
    run.put("results", results);

    Map<String, Object> log = new LinkedHashMap<>();
    log.put("$schema", SCHEMA);
    log.put("version", SARIF_VERSION);
    log.put("runs", List.of(run));
    Json.write(log, out);
    out.append('\n');
  }

  private static Map<String, Object> rule(RuleMeta meta) {
    Map<String, Object> rule = new LinkedHashMap<>();
    rule.put("id", meta.id());
    rule.put("shortDescription", Map.of("text", meta.summary()));
    rule.put("fullDescription", Map.of("text", meta.description().isEmpty() ? meta.summary() : meta.description()));
    rule.put("defaultConfiguration", Map.of("level", level(meta.defaultLevel())));
    Map<String, Object> properties = new LinkedHashMap<>();
    properties.put("category", meta.category().id());
    properties.put("tier", meta.tier().id());
    rule.put("properties", properties);
    return rule;
  }

  private Map<String, Object> result(Finding finding, Map<String, Integer> indexes) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("ruleId", finding.ruleId());
    Integer index = indexes.get(finding.ruleId());
    if (index != null) {
      result.put("ruleIndex", index);
    }
    result.put("level", level(finding.level()));
    result.put("message", Map.of("text", finding.message()));
    Map<String, Object> artifact = artifact(finding);
    Map<String, Object> physical = new LinkedHashMap<>();
    physical.put("artifactLocation", artifact);
    physical.put("region", region(finding.range()));
    result.put("locations", List.of(Map.of("physicalLocation", physical)));
    Fix fix = finding.fix();
    if (fix != null) {
      List<Object> replacements = new ArrayList<>();
      for (TextEdit edit : fix.edits()) {
        Map<String, Object> replacement = new LinkedHashMap<>();
        Map<String, Object> deleted = new LinkedHashMap<>();
        deleted.put("charOffset", edit.start());
        deleted.put("charLength", edit.end() - edit.start());
        replacement.put("deletedRegion", deleted);
        replacement.put("insertedContent", Map.of("text", edit.replacement()));
        replacements.add(replacement);
      }
      Map<String, Object> change = new LinkedHashMap<>();
      change.put("artifactLocation", artifact);
      change.put("replacements", replacements);
      Map<String, Object> sarifFix = new LinkedHashMap<>();
      sarifFix.put("description", Map.of("text", fix.description()));
      sarifFix.put("artifactChanges", List.of(change));
      result.put("fixes", List.of(sarifFix));
    }
    return result;
  }

  private Map<String, Object> artifact(Finding finding) {
    Map<String, Object> artifact = new LinkedHashMap<>();
    Optional<String> relative = context.relative(finding.file());
    if (relative.isPresent()) {
      artifact.put("uri", relative.get());
      artifact.put("uriBaseId", SOURCE_ROOT);
    } else {
      artifact.put("uri", finding.file().toAbsolutePath().normalize().toUri().toString());
    }
    return artifact;
  }

  private static Map<String, Object> region(SourceRange range) {
    Map<String, Object> region = new LinkedHashMap<>();
    region.put("startLine", range.startLine());
    region.put("startColumn", range.startColumn());
    region.put("endLine", range.endLine());
    region.put("endColumn", range.endColumn());
    region.put("charOffset", range.start());
    region.put("charLength", range.length());
    return region;
  }

  private static String level(Level level) {
    return switch (level) {
      case OFF -> "none";
      case INFO -> "note";
      case WARN -> "warning";
      case ERROR -> "error";
    };
  }
}
