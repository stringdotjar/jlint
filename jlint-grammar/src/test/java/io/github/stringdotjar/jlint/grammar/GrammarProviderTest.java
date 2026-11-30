/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.RuleProvider;
import io.github.stringdotjar.jlint.api.Tier;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GrammarProviderTest {

  private static final List<String> IDS = List.of("repeated-word", "article-agreement", "sentence-case",
      "sentence-end", "double-space", "spelling");

  private static List<Rule> rules() {
    return new GrammarProvider().rules();
  }

  private static String resource(String name) throws IOException {
    try (InputStream in = GrammarProviderTest.class.getClassLoader().getResourceAsStream(name)) {
      assertNotNull(in, name);
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static Map<String, String> presetRules(String name) throws IOException {
    Map<String, String> rules = new LinkedHashMap<>();
    boolean inRules = false;
    for (String line : resource("jlint/presets/" + name + ".yml").split("\n")) {
      if (line.startsWith("rules:")) {
        inRules = true;
      } else if (inRules && line.startsWith("  ") && line.contains(":")) {
        String[] parts = line.strip().split(":\\s*");
        rules.put(parts[0], parts[1]);
      }
    }
    return rules;
  }

  @Test
  void isRegisteredAsAServiceProvider() {
    List<String> found = new ArrayList<>();
    for (RuleProvider provider : ServiceLoader.load(RuleProvider.class)) {
      if (provider instanceof GrammarProvider) {
        found.add(provider.id());
      }
    }
    assertEquals(List.of("grammar"), found);
  }

  @Test
  void providesTheSixRulesInOrder() {
    List<String> ids = new ArrayList<>();
    for (Rule rule : rules()) {
      ids.add(rule.meta().id());
    }
    assertEquals(IDS, ids);
  }

  @Test
  void everyRuleIsACompleteGrammarRule() {
    for (Rule rule : rules()) {
      String id = rule.meta().id();
      assertEquals(Category.GRAMMAR, rule.meta().category(), id);
      assertEquals(Tier.SYNTAX, rule.meta().tier(), id);
      assertFalse(rule.meta().description().isBlank(), id);
      assertTrue(rule.meta().summary().endsWith("."), id);
      assertTrue(rule.meta().examples().stream().anyMatch(CodeExample::compliant), id);
      assertTrue(rule.meta().examples().stream().anyMatch(e -> !e.compliant()), id);
      RuleOptions defaults = RuleOptions.defaults(rule.meta());
      assertEquals(rule.meta().options().size(), defaults.asMap().size(), id);
      for (OptionSpec option : rule.meta().options()) {
        assertFalse(option.description().isBlank(), id + "." + option.name());
        assertTrue(option.description().chars().allMatch(c -> c < 128), id + "." + option.name());
      }
    }
  }

  @Test
  void everyExampleBehavesAsLabeled() {
    int checked = 0;
    for (Rule rule : rules()) {
      for (CodeExample example : rule.meta().examples()) {
        List<Finding> findings = Lint.run(rule, Lint.wrap(example.code()), example.options());
        if (example.compliant()) {
          assertTrue(findings.isEmpty(),
              rule.meta().id() + " good example reported " + findings + "\n" + example.code());
        } else {
          assertFalse(findings.isEmpty(), rule.meta().id() + " bad example is clean\n" + example.code());
          for (Finding finding : findings) {
            assertEquals(rule.meta().id(), finding.ruleId());
          }
        }
        checked++;
      }
    }
    assertTrue(checked >= 14, "examples checked: " + checked);
  }

  @Test
  void realisticDocumentationProducesNoFindings() {
    String source = """
        package org.example.queue;

        import java.util.ArrayList;
        import java.util.List;

        /**
         * A bounded queue that hands out work to a pool of workers.
         *
         * <p>The queue never blocks the caller. When it is full, {@link #offer(Object)} returns {@code false} and the
         * caller decides what to do next, e.g. retry later or drop the item. See https://example.com/queue/docs for
         * more details, or read the README.md file in the project root.
         *
         * <p>Typical use:
         *
         * <pre>{@code
         * WorkQueue<Job> queue = new WorkQueue<>(16);
         * queue.offer(job);
         * }</pre>
         *
         * @param <T> the type of the items in the queue
         * @author someone
         */
        public class WorkQueue<T> {

          private final List<T> items = new ArrayList<>();

          // The capacity is fixed when the queue is created, so an array would also work here.
          private final int capacity;

          /**
           * Creates a queue.
           *
           * @param capacity the maximum number of items, which must be positive
           * @throws IllegalArgumentException if the capacity is not positive
           */
          public WorkQueue(int capacity) {
            this.capacity = capacity;
          }

          /**
           * Adds an item if there is room for it.
           *
           * @param item the item to add
           * @return true if the item was added, or false if the queue is full
           */
          public boolean offer(T item) {
            /* An unbounded queue would be simpler, but it hides slow workers. */
            return items.size() < capacity && items.add(item);
          }
        }
        """;
    for (Rule rule : rules()) {
      assertTrue(Lint.run(rule, source).isEmpty(), rule.meta().id() + ": " + Lint.run(rule, source));
    }
  }

  @Test
  void examplesAreAsciiAndHaveComments() {
    for (Rule rule : rules()) {
      for (CodeExample example : rule.meta().examples()) {
        assertTrue(example.code().chars().allMatch(c -> c < 128), rule.meta().id());
        assertTrue(example.code().contains("//") || example.code().contains("/*"), rule.meta().id());
      }
    }
  }

  @Test
  void recommendedPresetListsEveryRuleWithItsLevel() throws IOException {
    Map<String, String> expected = new LinkedHashMap<>();
    expected.put("spelling", "warn");
    expected.put("repeated-word", "warn");
    expected.put("article-agreement", "warn");
    expected.put("double-space", "info");
    expected.put("sentence-case", "warn");
    expected.put("sentence-end", "warn");
    assertEquals(expected, presetRules("recommended"));
  }

  @Test
  void strictPresetMakesEveryRuleAnError() throws IOException {
    Map<String, String> rules = presetRules("strict");
    assertEquals(new HashSet<>(IDS), rules.keySet());
    for (String level : rules.values()) {
      assertEquals("error", level);
    }
  }

  @Test
  void shipsTheDictionaryLicense() throws IOException {
    String license = resource("io/github/stringdotjar/jlint/grammar/SCOWL-LICENSE.txt");
    assertTrue(license.contains("Kevin Atkinson"));
    assertTrue(license.contains("Permission to use, copy, modify, distribute, and sell"));
  }

  @Test
  void techWordsAreLowercaseSingleWords() throws IOException {
    Set<String> seen = new HashSet<>();
    for (String word : resource("io/github/stringdotjar/jlint/grammar/tech-words.txt").split("\\s+")) {
      assertTrue(word.matches("[a-z]+"), word);
      seen.add(word);
    }
    assertTrue(seen.contains("javadoc"));
  }
}
