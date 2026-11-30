/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.languagetool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.RuleProvider;
import io.github.stringdotjar.jlint.languagetool.Checker.Settings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.slf4j.spi.SLF4JServiceProvider;

class LanguageToolRuleTest {

  private static final String WRONG = "/** This methods returns the number of items. */\nint count() {\n  return 0;\n}\n";

  @Test
  void loggingGoesToANoOpBackendSoNoWarningsAreShown() {
    List<String> providers = new ArrayList<>();
    for (SLF4JServiceProvider provider : ServiceLoader.load(SLF4JServiceProvider.class)) {
      providers.add(provider.getClass().getName());
    }
    assertEquals(List.of("org.slf4j.nop.NOPServiceProvider"), providers);
  }

  private static List<String> covered(String source, List<Finding> findings) {
    List<String> out = new ArrayList<>();
    for (Finding finding : findings) {
      if (finding.ruleId().equals("languagetool")) {
        out.add(source.substring(finding.range().start(), finding.range().end()));
      }
    }
    return out;
  }

  private static List<Finding> own(List<Finding> findings) {
    return findings.stream().filter(f -> f.ruleId().equals("languagetool")).toList();
  }

  @Test
  void doesNothingUnlessEnabled() {
    long before = Checker.checks();
    assertTrue(own(Pipeline.disabled().lint(WRONG)).isEmpty());
    assertEquals(before, Checker.checks());
  }

  @Test
  void examplesBehaveAsLabeled() {
    boolean fixed = false;
    for (CodeExample example : new LanguageToolRule().meta().examples()) {
      List<Finding> own = own(Pipeline.enabled(example.options()).lint(example.code()));
      assertEquals(example.compliant(), own.isEmpty(), example.code());
      fixed |= own.stream().anyMatch(f -> f.fix() != null);
    }
    assertTrue(new LanguageToolRule().meta().fixable());
    assertTrue(fixed, "No bad example of the fixable languagetool rule got a fix.");
  }

  @Test
  void defaultIdsAreKnownToLanguageTool() {
    RuleOptions options = RuleOptions.defaults(new LanguageToolRule().meta());
    Settings defaults = new Settings(options.stringList("disabled-rules"), options.stringList("enabled-rules"),
        options.stringList("disabled-categories"), Set.of());
    assertTrue(Checker.unknownIds(defaults).isEmpty(), Checker.unknownIds(defaults).toString());
    assertFalse(defaults.disabledRules().isEmpty());
  }

  @Test
  void unknownIdsBecomeNotes() {
    List<String> notes = Pipeline.enabled(Map.of("disabled-rules", List.of("THIS_NNS", "NO_SUCH_RULE"),
        "enabled-rules", List.of("ALSO_MISSING"), "disabled-categories", List.of("NOT_A_CATEGORY"))).notes(WRONG);
    assertEquals(3, notes.size(), notes.toString());
    assertTrue(notes.get(0).contains("'NO_SUCH_RULE'") && notes.get(0).contains("disabled-rules"), notes.get(0));
    assertTrue(notes.get(1).contains("'ALSO_MISSING'"), notes.get(1));
    assertTrue(notes.get(2).contains("'NOT_A_CATEGORY'") && notes.get(2).contains("category"), notes.get(2));
    assertTrue(Pipeline.enabled(Map.of("disabled-rules", List.of("THIS_NNS"))).notes(WRONG).isEmpty());
  }

  @Test
  void findsGrammarErrorsAtExactOffsetsAndOffersFixes() {
    List<Finding> findings = own(Pipeline.enabled(Map.of()).lint(WRONG));
    assertEquals(List.of("This", "methods"), covered(WRONG, findings));
    Finding methods = findings.get(1);
    assertTrue(methods.message().contains("AGREEMENT_SENT_START"), methods.message());
    assertTrue(methods.message().contains("Suggestions: method"), methods.message());
    assertNotNull(methods.fix());
    assertEquals(WRONG.replace("methods", "method"), methods.fix().apply(WRONG));
    assertEquals(WRONG.replace("This", "These"), findings.getFirst().fix().apply(WRONG));
  }

  @Test
  void honorsDisabledRulesEnabledRulesAndIgnoredWords() {
    assertTrue(own(Pipeline.enabled(Map.of("disabled-rules", List.of("THIS_NNS", "AGREEMENT_SENT_START")))
        .lint(WRONG)).isEmpty());
    assertEquals(List.of("methods"), covered(WRONG, own(Pipeline.enabled(
        Map.of("disabled-rules", List.of("THIS_NNS"))).lint(WRONG))));
    assertEquals(2, own(Pipeline.enabled(Map.of("disabled-rules", List.of("THIS_NNS", "AGREEMENT_SENT_START"),
        "enabled-rules", List.of("THIS_NNS", "AGREEMENT_SENT_START"))).lint(WRONG)).size());
    assertTrue(own(Pipeline.enabled(Map.of("ignore-words", List.of("Methods", "THIS"))).lint(WRONG)).isEmpty());
    assertTrue(own(Pipeline.enabled(Map.of()).words("methods", "this").lint(WRONG)).isEmpty());
  }

  @Test
  void choosesProseKindsAndSkipsShortAndHolePieces() {
    String comment = "class A {\n  // She go to school every day.\n}\n";
    assertTrue(own(Pipeline.enabled(Map.of()).lint(comment)).isEmpty());
    assertEquals(List.of("go"), covered(comment,
        own(Pipeline.enabled(Map.of("kinds", List.of("LINE_COMMENT"))).lint(comment))));
    assertTrue(own(Pipeline.enabled(Map.of("kinds", List.of("LINE_COMMENT"), "min-words", 9)).lint(comment))
        .isEmpty());
    assertTrue(own(Pipeline.enabled(Map.of("kinds", List.of("LINE_COMMENT"), "max-prose-length", 5)).lint(comment))
        .isEmpty());
    String holes = "/** Returns an {@code Object} if the value is set, i.e. when it was configured. */\nint b() {}\n";
    assertTrue(own(Pipeline.enabled(Map.of()).lint(holes)).isEmpty());
  }

  @Test
  void checksEachTextOnlyOnce() {
    String source = "/** These methods returns the number of items. */\nint one() {}\n";
    Pipeline pipeline = Pipeline.enabled(Map.of());
    List<Finding> first = own(pipeline.lint(source));
    assertEquals(1, first.size());
    long checks = Checker.checks();
    assertEquals(first.size(), own(pipeline.lint(source.replace("one", "two"))).size());
    assertEquals(checks, Checker.checks());
  }

  @Test
  void worksOnMarkdownCommentsAndSkipsCode() {
    String source = "/// This methods returns `the the` items.\n///\n/// ```java\n/// this methods are wrong\n/// ```\nint a() {}\n";
    assertEquals(List.of("This", "methods"), covered(source, own(Pipeline.enabled(Map.of()).lint(source))));
  }

  @Test
  void providerAndPresetsAreRegistered() throws IOException {
    List<RuleProvider> providers = new ArrayList<>();
    ServiceLoader.load(RuleProvider.class).forEach(providers::add);
    RuleProvider provider = providers.stream().filter(p -> p.id().equals("jlint-languagetool")).findFirst()
        .orElseThrow();
    Rule rule = provider.rules().getFirst();
    assertEquals("languagetool", rule.meta().id());
    assertEquals(Level.WARN, rule.meta().defaultLevel());
    assertEquals("rules:\n  languagetool: warn\n", preset("recommended"));
    assertEquals("rules:\n  languagetool: error\n", preset("strict"));
  }

  private static String preset(String name) throws IOException {
    try (InputStream in = LanguageToolRuleTest.class.getResourceAsStream("/jlint/presets/" + name + ".yml")) {
      assertNotNull(in);
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
