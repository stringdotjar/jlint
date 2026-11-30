/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Level;
import java.util.List;

/**
 * The outcome of a lint run.
 *
 * @param findings the findings that remain after suppressions and the baseline, sorted by {@link Finding#ORDER}
 * @param filesChecked how many files were checked, including those answered from the cache
 * @param filesCached how many of the checked files were answered from the incremental cache
 * @param suppressed how many findings were hidden by suppression comments or annotations
 * @param baselined how many findings were hidden by the baseline
 * @param notes informational remarks about the run, such as skipped typed rules; they are not findings
 */
public record LintResult(List<Finding> findings, int filesChecked, int filesCached, int suppressed, int baselined,
    List<String> notes) {

  /** Copies the lists so the result is immutable. */
  public LintResult {
    findings = List.copyOf(findings);
    notes = List.copyOf(notes);
  }

  /**
   * Counts the findings of one level.
   *
   * @param level the level to count
   * @return how many findings have exactly this level
   */
  public int count(Level level) {
    int total = 0;
    for (Finding finding : findings) {
      if (finding.level() == level) {
        total++;
      }
    }
    return total;
  }

  /**
   * Tells whether any finding has level {@link Level#ERROR}.
   *
   * @return {@code true} if the run found at least one error
   */
  public boolean hasErrors() {
    return count(Level.ERROR) > 0;
  }
}
