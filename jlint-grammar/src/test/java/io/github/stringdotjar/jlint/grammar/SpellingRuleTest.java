/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.DocStyle;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.LintSettings;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SpellingRuleTest {

  private static final SpellingRule RULE = new SpellingRule();

  private static List<Finding> comment(String text) {
    return Lint.run(RULE, "class A {\n  // " + text + "\n}\n");
  }

  @Test
  void flagsAMisspelledWordWithSuggestions() {
    String src = "class A {\n  /** Returns the recieve count. */\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(1, findings.size());
    Finding finding = findings.getFirst();
    assertEquals("recieve", Lint.text(src, finding));
    assertEquals("spelling", finding.ruleId());
    assertTrue(finding.message().startsWith("Possible misspelling: 'recieve'. Did you mean 'receive'"),
        finding.message());
    assertNull(finding.fix());
    assertEquals(src.indexOf("recieve"), finding.range().start());
    assertEquals(src.indexOf("recieve") + 7, finding.range().end());
  }

  @Test
  void suggestionsKeepTheLetterCase() {
    String src = "class A {\n  // The RECIEVE and the recieveing and the Teh.\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(2, findings.size());
    assertTrue(findings.getFirst().message().contains("'RECEIVE'"), findings.getFirst().message());
    assertTrue(findings.get(1).message().contains("'receiving'"), findings.get(1).message());
  }

  @Test
  void messageHasNoSuggestionsWhenNothingIsClose() {
    List<Finding> findings = comment("The qzxwvkjhoa word.");
    assertEquals(1, findings.size());
    assertEquals("Possible misspelling: 'qzxwvkjhoa'.", findings.getFirst().message());
  }

  @Test
  void suggestionsAreJoinedNaturally() {
    String message = comment("The thingg is here.").getFirst().message();
    assertTrue(message.matches(".*Did you mean '[a-z]+'((, '[a-z]+')* or '[a-z]+')?\\?"), message);
    String one = comment("The recieve is here.").getFirst().message();
    assertTrue(one.startsWith("Possible misspelling: 'recieve'. Did you mean 'receive'"), one);
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "Returns the value of the queue.", "See https://example.com/docs/recievee for more.",
    "Open src/main/recievee/Foo.java", "Mail me@recievee.org please.",
    "Version 1.2.3 and 0xFF and 42 and 3d and h264.", "The HTTP and URL and FPS values.",
    "Many APIs and URLs exist.", "The ABCDEF values.", "Use camelCaseWords and PascalCaseWords here.",
    "Use snake_case_words and SCREAMING_CASE_WORDS here.", "Run with --verbosee or -xyzq flags.",
    "The call foo(bar) works.",
    "Use Foo.java and foo.recieve.bar here.", "Well-known and non-null and x-axis values.", "It's the user's choice.",
    "The Zorp and Flurbo words.", "Use javadoc, enum, stdout, and the config.", "Read the key=recievee setting.",
    "A path\\recievee\\here.", "Use e.g. this and i.e. that.", "The tmp and src and str and fmt.",
    "\u00dcn\u00efcode na\u00efve caf\u00e9.",
    "The backoff and wakeup and lifecycle and typesafe.", "The canonicalized and linearization and orderable.",
    "Use <tag> and recievee> things.", "Use #recievee and @recievee and $recievee here.", "The a b c and no.",
    "The unhelpful and rebuild and nonnull and multithreaded words.", "She walked, walking, walks, walked and tried.",
    "The 'quoted' word and \"double\" ones.", "Done: recievee://x, http://recievee.",
    "The don't, isn't, it's and can't.",
    "The don\u2019t works.", "Hello... world!",
  })
  void ignoresAnythingThatIsNotClearlyAMisspelledWord(String text) {
    assertTrue(comment(text).isEmpty(), text + " -> " + comment(text));
  }

  @Test
  void ignoresNamesTheFileUses() {
    String src = "class Widget {\n  int zorp;\n  void flurbCount(int blorp) {}\n"
        + "  /** The zorp and flurb and blorp values. */\n}\n";
    assertTrue(Lint.run(RULE, src).isEmpty());
    String missing = "class Widget {\n  /** The zorp and flurb and blorp values. */\n}\n";
    assertEquals(3, Lint.run(RULE, missing).size());
  }

  @Test
  void collectsNamesFromEveryKindOfDeclarationAndImport() {
    String src = "package org.flurbo.zeno;\nimport java.util.Quuxlist;\nclass Gizmo<Tpq> {\n  Gizmo(int wibble) {}\n"
        + "  // Check gizmo wibble quuxlist zeno flurbo and tpq.\n}\n";
    assertTrue(Lint.run(RULE, src).isEmpty());
  }

  @Test
  void configuredWordsAreAcceptedWithInflections() {
    String src = "class A {\n  // The Zorp and zorps and zorp's and zorped and zorping and zorpy.\n}\n";
    assertEquals(5, Lint.run(RULE, src).size());
    assertEquals(1, Lint.run(RULE, src, Map.of("words", List.of("ZORP"))).size());
    LintSettings settings = new LintSettings(25, DocStyle.EITHER, "en-US", List.of("zorp"), false);
    List<Finding> findings = Lint.run(RULE, src, Map.of(), settings);
    assertEquals(1, findings.size());
    assertEquals("zorpy", Lint.text(src, findings.getFirst()));
  }

  @Test
  void capitalizedUnknownWordsAreTreatedAsNames() {
    assertTrue(comment("Ask Zorbo about it. Recieve it.").isEmpty());
    assertEquals(1, comment("Ask zorbo about it.").size());
  }

  @Test
  void acronymLengthIsConfigurable() {
    String text = "The ABCDEFGH value.";
    assertEquals(1, comment(text).size());
    assertTrue(Lint.run(RULE, "class A {\n  // " + text + "\n}\n", Map.of("max-acronym", 8)).isEmpty());
    assertEquals(1, Lint.run(RULE, "class A {\n  // The ABCD value.\n}\n", Map.of("max-acronym", 3)).size());
  }

  @Test
  void minLengthIsConfigurable() {
    String src = "class A {\n  // The zoq and zoqx words.\n}\n";
    assertEquals(2, Lint.run(RULE, src).size());
    List<Finding> findings = Lint.run(RULE, src, Map.of("min-length", 4));
    assertEquals(1, findings.size());
    assertEquals("zoqx", Lint.text(src, findings.getFirst()));
    assertTrue(Lint.run(RULE, src, Map.of("min-length", 5)).isEmpty());
  }

  @Test
  void identifierPiecesAreOnlyCheckedOnRequest() {
    String src = "class A {\n  // Call recieveMessage or recieve_message or fooBarBaz or FOO_BAR or HTTPServer now."
        + "\n}\n";
    assertTrue(Lint.run(RULE, src).isEmpty());
    List<Finding> findings = Lint.run(RULE, src, Map.of("check-identifiers", true));
    assertEquals(2, findings.size());
    assertEquals("recieve", Lint.text(src, findings.get(0)));
    assertEquals("recieve", Lint.text(src, findings.get(1)));
  }

  @Test
  void identifiersFromTheFileAreNeverChecked() {
    String src = "class A {\n  void recieveMessage() {}\n  // Call recieveMessage now.\n}\n";
    assertTrue(Lint.run(RULE, src, Map.of("check-identifiers", true)).isEmpty());
  }

  @Test
  void pluralAcronymsAreAcceptedWhenCheckingIdentifiers() {
    String src = "class A {\n  // Many APIs and URLs here.\n}\n";
    assertTrue(Lint.run(RULE, src, Map.of("check-identifiers", true)).isEmpty());
  }

  @Test
  void hyphenatedPartsAreCheckedSeparately() {
    String src = "class A {\n  // A well-known recieve-able thing and a CAS-based one.\n}\n";
    List<Finding> findings = Lint.run(RULE, src);
    assertEquals(1, findings.size());
    assertEquals("recieve", Lint.text(src, findings.getFirst()));
  }

  @Test
  void possessivesAreStripped() {
    assertTrue(comment("The user's and the users' choice.").isEmpty());
    assertEquals(1, comment("The recieve's value.").size());
    assertEquals("recieve's", Lint.text("class A {\n  // The recieve's value.\n}\n",
        comment("The recieve's value.").getFirst()));
  }

  @Test
  void onlyAmericanEnglishIsSupported() {
    String src = "class A {\n  // The recieve value.\n}\n";
    assertEquals(1, Lint.run(RULE, src).size());
    for (String tag : new String[] {"en-US", "en_US", "EN-us"}) {
      LintSettings settings = new LintSettings(25, DocStyle.EITHER, tag, List.of(), false);
      assertEquals(1, Lint.run(RULE, src, Map.of(), settings).size(), tag);
    }
    for (String tag : new String[] {"de-DE", "en-GB", "en", "fr", "english", "enUS12"}) {
      LintSettings settings = new LintSettings(25, DocStyle.EITHER, tag, List.of(), false);
      assertTrue(Lint.run(RULE, src, Map.of(), settings).isEmpty(), tag);
    }
  }

  @Test
  void metadataIsComplete() {
    assertEquals("spelling", RULE.meta().id());
    assertEquals(4, RULE.meta().options().size());
    assertEquals(6, RULE.meta().option("max-acronym").orElseThrow().defaultValue());
  }
}
