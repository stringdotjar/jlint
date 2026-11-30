/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import io.github.stringdotjar.jlint.api.Level;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * One rule entry of a configuration layer, already validated.
 *
 * @param level the level the entry sets, or {@code null} to keep the inherited level
 * @param options the option values the entry sets, in canonical form
 */
record RuleEntry(@Nullable Level level, Map<String, Object> options) {

  RuleEntry {
    options = Map.copyOf(options);
  }
}
