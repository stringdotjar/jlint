/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.TextEdit;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * Applies the fixes of findings to files, pass after pass.
 *
 * <p>In one pass every file is linted and its fixes are applied in source order. A fix that overlaps a fix that was
 * already applied in the same pass (see {@link Fix#conflictsWith(Fix)}) is skipped for now. Because the text changed,
 * the next pass lints again, so skipped fixes get another chance with fresh positions. Passes repeat until nothing
 * changes or the limit is reached.
 */
final class Fixer {

  private final Linter linter;

  Fixer(Linter linter) {
    this.linter = linter;
  }

  FixResult fix(LintRequest request, int maxPasses, boolean dryRun) throws IOException {
    if (maxPasses < 1) {
      throw new IllegalArgumentException("maxPasses must be at least 1, got " + maxPasses);
    }
    Map<Path, String> original = new HashMap<>();
    Map<Path, String> current = new HashMap<>();
    int applied = 0;
    int skipped = 0;
    LintResult result = linter.lint(request, current);
    int passes = 1;
    while (true) {
      Pass pass = apply(result, current, original);
      applied += pass.applied;
      skipped = pass.skipped;
      if (!pass.changed) {
        break;
      }
      result = linter.lint(request, current);
      passes++;
      if (passes > maxPasses) {
        break;
      }
    }
    Map<Path, String> changed = new TreeMap<>();
    for (Map.Entry<Path, String> entry : current.entrySet()) {
      if (!entry.getValue().equals(original.get(entry.getKey()))) {
        changed.put(entry.getKey(), entry.getValue());
      }
    }
    String diff = null;
    if (dryRun) {
      StringBuilder out = new StringBuilder();
      for (Path path : changed.keySet()) {
        out.append(UnifiedDiff.diff(linter.relative(request, path), original.get(path), changed.get(path)));
      }
      diff = out.toString();
    } else {
      for (Map.Entry<Path, String> entry : changed.entrySet()) {
        Files.writeString(entry.getKey(), entry.getValue(), StandardCharsets.UTF_8);
      }
    }
    return new FixResult(applied, skipped, passes, new ArrayList<>(changed.keySet()), result, diff);
  }

  private Pass apply(LintResult result, Map<Path, String> current, Map<Path, String> original) throws IOException {
    Map<Path, List<Fix>> byFile = new TreeMap<>();
    for (Finding finding : result.findings()) {
      Fix fix = finding.fix();
      if (fix != null) {
        byFile.computeIfAbsent(finding.file(), _ -> new ArrayList<>()).add(fix);
      }
    }
    Pass pass = new Pass();
    for (Map.Entry<Path, List<Fix>> entry : byFile.entrySet()) {
      Path path = entry.getKey();
      String text = current.containsKey(path) ? current.get(path)
          : Files.readString(path, StandardCharsets.UTF_8);
      original.putIfAbsent(path, text);
      List<Fix> accepted = new ArrayList<>();
      List<TextEdit> edits = new ArrayList<>();
      for (Fix fix : entry.getValue()) {
        if (conflicts(fix, accepted)) {
          pass.skipped++;
        } else {
          accepted.add(fix);
          edits.addAll(fix.edits());
        }
      }
      String updated = combine(text, edits);
      if (updated == null) {
        pass.skipped += accepted.size();
        continue;
      }
      pass.applied += accepted.size();
      if (!updated.equals(text)) {
        pass.changed = true;
      }
      current.put(path, updated);
    }
    return pass;
  }

  private static boolean conflicts(Fix fix, List<Fix> accepted) {
    for (Fix other : accepted) {
      if (fix.conflictsWith(other)) {
        return true;
      }
    }
    return false;
  }

  private static @Nullable String combine(String text, List<TextEdit> edits) {
    if (edits.isEmpty()) {
      return text;
    }
    try {
      return new Fix("Combined fixes.", edits).apply(text);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private static final class Pass {

    int applied;
    int skipped;
    boolean changed;
  }
}
