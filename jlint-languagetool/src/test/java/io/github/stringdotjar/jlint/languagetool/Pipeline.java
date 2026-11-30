/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.languagetool;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Json;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleProvider;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import io.github.stringdotjar.jlint.config.JlintConfig;
import io.github.stringdotjar.jlint.doc.ProseExtractor;
import io.github.stringdotjar.jlint.engine.EngineRuleProvider;
import io.github.stringdotjar.jlint.engine.EngineRules;
import io.github.stringdotjar.jlint.engine.LintRequest;
import io.github.stringdotjar.jlint.engine.Linter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Lints a source file with the LanguageTool rule through the real engine and the real prose extractor. */
final class Pipeline {

  private final Rule rule;
  private final Map<String, Object> options;
  private final List<String> words;
  private final boolean enabled;

  private Pipeline(Rule rule, Map<String, Object> options, List<String> words, boolean enabled) {
    this.rule = rule;
    this.options = options;
    this.words = words;
    this.enabled = enabled;
  }

  static Pipeline enabled(Map<String, Object> options) {
    return new Pipeline(new LanguageToolRule(), options, List.of(), true);
  }

  static Pipeline disabled() {
    return new Pipeline(new LanguageToolRule(), Map.of(), List.of(), false);
  }

  Pipeline words(String... shared) {
    return new Pipeline(rule, options, List.of(shared), enabled);
  }

  List<Finding> lint(String source) {
    Path dir = tempDir();
    try {
      Path file = write(dir, source);
      return linter(dir).lint(request(dir, file)).findings();
    } finally {
      delete(dir);
    }
  }

  List<String> notes(String source) {
    Path dir = tempDir();
    try {
      Path file = write(dir, source);
      return linter(dir).lint(request(dir, file)).notes();
    } finally {
      delete(dir);
    }
  }

  String fix(String source) {
    Path dir = tempDir();
    try {
      Path file = write(dir, source);
      linter(dir).fix(request(dir, file), 10, false);
      return Files.readString(file, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } finally {
      delete(dir);
    }
  }

  private Linter linter(Path dir) {
    RuleRegistry registry = RuleRegistry.of(List.of(new EngineRuleProvider(), new RuleProvider() {
      @Override
      public String id() {
        return "pipeline";
      }

      @Override
      public List<Rule> rules() {
        return List.of(rule);
      }
    }));
    Map<String, Object> entry = new LinkedHashMap<>();
    entry.put("level", "warn");
    entry.putAll(options);
    Map<String, Object> rules = new LinkedHashMap<>();
    for (String id : EngineRules.IDS) {
      rules.put(id, EngineRules.defaultLevel(id).id());
    }
    rules.put(rule.meta().id(), entry);
    Map<String, Object> yaml = Map.of("extends", List.of(), "java", 25, "rules", rules, "grammar",
        Map.of("words", words, "languagetool", Map.of("enabled", enabled)));
    JlintConfig config;
    try {
      config = new ConfigLoader(registry).parse(Json.write(yaml), dir, "pipeline.yml");
    } catch (ConfigException e) {
      throw new IllegalStateException(e.getMessage(), e);
    }
    return new Linter(registry, config, ProseExtractor::extract);
  }

  private static LintRequest request(Path dir, Path file) {
    return LintRequest.builder().baseDirectory(dir).file(file).build();
  }

  private static Path write(Path dir, String source) {
    try {
      Path file = dir.resolve("Test.java");
      Files.writeString(file, source, StandardCharsets.UTF_8);
      return file;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Path tempDir() {
    try {
      return Files.createTempDirectory("jlint-grammar-test").toRealPath();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void delete(Path dir) {
    try (Stream<Path> walk = Files.walk(dir)) {
      walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
