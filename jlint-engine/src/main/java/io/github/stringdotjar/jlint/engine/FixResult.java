/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import java.nio.file.Path;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The outcome of applying automatic fixes.
 *
 * @param applied how many fixes were applied in total, over all passes
 * @param skipped how many fixes the last pass skipped, either because they overlapped a fix applied in the same pass
 *     (and the pass limit stopped the run before they got another chance) or because they could not be applied
 * @param passes how many lint passes ran, including the last one that found nothing more to fix
 * @param changedFiles the files whose content changed, sorted
 * @param remaining the lint result of the final state of the files
 * @param diff a unified diff of all changes in dry-run mode, or {@code null} when the files were really written
 */
public record FixResult(int applied, int skipped, int passes, List<Path> changedFiles, LintResult remaining,
    @Nullable String diff) {

  /** Copies the list of changed files. */
  public FixResult {
    changedFiles = List.copyOf(changedFiles);
  }
}
