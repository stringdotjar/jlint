/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.report;

import io.github.stringdotjar.jlint.api.RuleMeta;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * What reporters need to know about a run besides the findings themselves.
 *
 * @param baseDirectory the directory that file paths are shown relative to, usually the project root
 * @param rules the metadata of every registered rule, used by formats that describe rules (such as SARIF)
 * @param toolVersion the jlint version written into machine-readable reports
 */
public record ReportContext(Path baseDirectory, List<RuleMeta> rules, String toolVersion) {

  /**
   * Creates the context.
   *
   * @param baseDirectory the directory paths are shown relative to
   * @param rules the rule metadata
   * @param toolVersion the jlint version
   */
  public ReportContext {
    baseDirectory = baseDirectory.toAbsolutePath().normalize();
    rules = List.copyOf(rules);
  }

  /**
   * Returns how a file path is shown in reports.
   *
   * @param file the path of a finding's file
   * @return the path relative to {@link #baseDirectory()} with forward slashes when the file is inside it, or the
   *     absolute path with forward slashes otherwise
   */
  public String display(Path file) {
    return relative(file).orElseGet(() -> file.toAbsolutePath().normalize().toString().replace('\\', '/'));
  }

  /**
   * Returns the path of a file relative to the base directory, if it is inside it.
   *
   * @param file the path of a finding's file
   * @return the relative path with forward slashes, or an empty optional if the file is outside the base directory
   */
  public Optional<String> relative(Path file) {
    Path absolute = file.isAbsolute() ? file.normalize() : baseDirectory.resolve(file).normalize();
    if (!absolute.startsWith(baseDirectory)) {
      return Optional.empty();
    }
    return Optional.of(baseDirectory.relativize(absolute).toString().replace('\\', '/'));
  }

  /**
   * Looks up the metadata of a rule.
   *
   * @param ruleId the rule identifier
   * @return the metadata, or an empty optional if the rule is not in {@link #rules()}
   */
  public Optional<RuleMeta> rule(String ruleId) {
    for (RuleMeta meta : rules) {
      if (meta.id().equals(ruleId)) {
        return Optional.of(meta);
      }
    }
    return Optional.empty();
  }
}
