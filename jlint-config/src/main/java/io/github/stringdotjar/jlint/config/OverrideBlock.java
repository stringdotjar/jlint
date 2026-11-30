/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import io.github.stringdotjar.jlint.api.Glob;
import java.util.List;
import java.util.Map;

/**
 * One entry of the {@code overrides:} list, already validated.
 *
 * @param paths the path patterns; the block applies when any of them matches
 * @param rules the rule entries the block applies, keyed by rule identifier
 */
record OverrideBlock(List<Glob> paths, Map<String, RuleEntry> rules) {

  OverrideBlock {
    paths = List.copyOf(paths);
  }

  boolean matches(String relativePath) {
    for (Glob glob : paths) {
      if (glob.matches(relativePath)) {
        return true;
      }
    }
    return false;
  }
}
