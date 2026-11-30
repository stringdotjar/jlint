/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleProvider;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import io.github.stringdotjar.jlint.config.JlintConfig;
import io.github.stringdotjar.jlint.config.RuleSettings;
import io.github.stringdotjar.jlint.engine.EngineRuleProvider;
import io.github.stringdotjar.jlint.rules.code.CodeRuleProvider;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DocRuleProviderTest {

  private static final List<String> IDS = List.of("missing-javadoc", "doc-tags", "tag-order", "non-empty-tags",
      "summary-sentence", "short-links", "doc-style", "ascii-prose", "no-section-comments", "comment-markup",
      "method-parens", "banned-phrases", "spelling-locale");

  private static final Map<String, Map<String, Object>> EXAMPLE_OPTIONS =
      Map.of("doc-style", Map.of("style", "classic"), "banned-phrases", Map.of("phrases", Map.of("simply", "No.")));

  @Test
  void providesEveryRuleOnce() {
    DocRuleProvider provider = new DocRuleProvider();
    assertEquals("docs", provider.id());
    List<String> ids = provider.rules().stream().map(rule -> rule.meta().id()).toList();
    assertEquals(IDS, ids);
    assertEquals(IDS.size(), new HashSet<>(ids).size());
  }

  @Test
  void isDiscoveredThroughTheServiceLoader() {
    RuleRegistry registry = RuleRegistry.load(getClass().getClassLoader());
    for (String id : IDS) {
      assertEquals("docs", registry.providerOf(id).orElseThrow(), id);
    }
  }

  @Test
  void everyRuleIsFullyDocumented() {
    for (Rule rule : new DocRuleProvider().rules()) {
      RuleMeta meta = rule.meta();
      String id = meta.id();
      assertTrue(meta.category() == Category.DOCS || meta.category() == Category.STYLE, id);
      assertFalse(meta.description().isBlank(), id);
      assertTrue(meta.examples().stream().anyMatch(CodeExample::compliant), id + " needs a good example");
      assertTrue(meta.examples().stream().anyMatch(example -> !example.compliant()), id + " needs a bad example");
      Set<String> names = new HashSet<>();
      meta.options().forEach(option -> names.add(option.name()));
      assertEquals(meta.options().size(), names.size(), id);
    }
  }

  @Test
  void everyExampleBehavesAsLabeled() {
    for (Rule rule : new DocRuleProvider().rules()) {
      RuleHarness.verifyExamples(rule, EXAMPLE_OPTIONS.getOrDefault(rule.meta().id(), Map.of()));
    }
  }

  @Test
  void presetsSetTheDocumentedLevels() throws ConfigException {
    RuleRegistry registry = RuleRegistry.of(List.of(new EngineRuleProvider(), new CodeRuleProvider(), new DocRuleProvider()));
    Path file = Path.of("A.java");
    RuleSettings recommended = config(registry, "recommended").forFile(file);
    RuleSettings strict = config(registry, "strict").forFile(file);
    Set<String> info = Set.of("comment-markup", "method-parens");
    Set<String> off = Set.of("doc-style", "banned-phrases");
    for (String id : IDS) {
      Level wantedRecommended = off.contains(id) ? Level.OFF : info.contains(id) ? Level.INFO : Level.WARN;
      Level wantedStrict = off.contains(id) ? Level.OFF : info.contains(id) ? Level.WARN : Level.ERROR;
      assertEquals(wantedRecommended, recommended.level(id), id);
      assertEquals(wantedStrict, strict.level(id), id);
    }
  }

  private static JlintConfig config(RuleRegistry registry, String preset) throws ConfigException {
    return new ConfigLoader(registry).parse("extends: [\"jlint:" + preset + "\"]\n", Path.of("."), "test.yml");
  }
}
