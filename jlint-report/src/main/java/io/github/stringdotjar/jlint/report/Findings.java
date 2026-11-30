/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.report;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Level;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Shared helpers for reporters. */
final class Findings {

  private Findings() {}

  static List<Finding> sorted(Collection<Finding> findings) {
    List<Finding> list = new ArrayList<>(findings);
    list.sort(Finding.ORDER);
    return list;
  }

  static int count(Collection<Finding> findings, Level level) {
    int count = 0;
    for (Finding finding : findings) {
      if (finding.level() == level) {
        count++;
      }
    }
    return count;
  }

  static int files(Collection<Finding> findings) {
    Set<String> files = new HashSet<>();
    for (Finding finding : findings) {
      files.add(finding.file().toString());
    }
    return files.size();
  }

  static int fixable(Collection<Finding> findings) {
    int count = 0;
    for (Finding finding : findings) {
      if (finding.fix() != null) {
        count++;
      }
    }
    return count;
  }

  static String plural(int count, String singular, String plural) {
    return count + " " + (count == 1 ? singular : plural);
  }
}
