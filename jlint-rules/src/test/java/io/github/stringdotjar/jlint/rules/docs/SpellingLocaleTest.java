/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SpellingLocaleTest {

  private static final RuleHarness US = RuleHarness.of(new SpellingLocale());
  private static final RuleHarness GB = US.options(Map.of("language", "en-GB"));

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new SpellingLocale());
  }

  @Test
  void americanIsTheDefault() {
    String source = "/** Returns the colour. */\nclass A {}\n";
    List<Finding> findings = US.lint(source);
    assertEquals(1, findings.size());
    assertEquals("colour", RuleHarness.covered(source, findings.getFirst()));
    assertEquals("'colour' is not American spelling; write 'color'.", findings.getFirst().message());
    US.assertClean("/** Returns the color. */\nclass A {}\n");
  }

  @Test
  void fixesPreserveCase() {
    US.assertFix("/** Colour and COLOUR and behaviours. */\nclass A {}\n", "/** Color and COLOR and behaviors. */\nclass A {}\n");
    US.assertFix("// Organise the centre, it travelled.\nclass A {}\n", "// Organize the center, it traveled.\nclass A {}\n");
    US.assertFix("/// The grey catalogue.\nclass A {}\n", "/// The gray catalog.\nclass A {}\n");
    US.assertFix("/* Analyse it. */\nclass A {}\n", "/* Analyze it. */\nclass A {}\n");
  }

  @Test
  void britishVarietyFlagsAmericanWords() {
    GB.assertFix("/** The color of the center, organized. */\nclass A {}\n",
        "/** The colour of the centre, organised. */\nclass A {}\n");
    GB.assertClean("/** The colour of the centre. */\nclass A {}\n");
  }

  @Test
  void languageComesFromTheSettingsWhenTheOptionIsEmpty() {
    RuleHarness.of(new SpellingLocale()).options(Map.of("language", "")).assertFindings(
        "/** The colour. */ // expect: spelling-locale\nclass A {}\n");
  }

  @Test
  void otherLanguagesAreNotChecked() {
    RuleHarness.of(new SpellingLocale()).options(Map.of("language", "de-DE"))
        .assertClean("/** The colour. */\nclass A {}\n");
  }

  @Test
  void codeAndLinksAreNotChecked() {
    US.assertClean("""
        /**
         * Uses {@code colour}, {@link #colour} and {@link Colour#colour()}.
         */
        class A {}

        /// Uses `colour` and [Colour#colour()] and [label][Colour#colour].
        class B {}
        """);
  }

  @Test
  void linkLabelsAreProse() {
    US.assertFindings("/** See {@link Foo the colour}. */ // expect: spelling-locale\nclass A {}\n");
  }

  @Test
  void bothDirectionsWorkForWordsThatDifferInBothVarieties() {
    US.assertFindings("// The licence and the defence. // expect: spelling-locale // expect: spelling-locale\nclass A {}\n");
    GB.assertClean("// The program.\nclass A {}\n");
  }
}
