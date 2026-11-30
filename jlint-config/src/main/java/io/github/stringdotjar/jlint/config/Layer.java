/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import io.github.stringdotjar.jlint.api.DocStyle;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The validated content of one configuration document, before it is merged with the others.
 *
 * <p>Every field that the document does not set stays {@code null} or empty, so that merging can tell "not set" from
 * "set to the default".
 */
final class Layer {

  final String source;
  final Path directory;
  final Map<String, RuleEntry> rules = new LinkedHashMap<>();
  final List<OverrideBlock> overrides = new ArrayList<>();
  final List<String> exclude = new ArrayList<>();
  final List<String> words = new ArrayList<>();
  @Nullable List<Reference> extendsList;
  @Nullable Integer javaRelease;
  @Nullable DocStyle docStyle;
  @Nullable String language;
  @Nullable Path baseline;
  @Nullable Boolean languageTool;

  Layer(String source, Path directory) {
    this.source = source;
    this.directory = directory;
  }

  /**
   * An entry of the {@code extends:} list with its position, for error messages.
   *
   * @param value the preset name or file path as written
   * @param line the one-based line of the entry
   * @param column the one-based column of the entry
   */
  record Reference(String value, int line, int column) {}
}
