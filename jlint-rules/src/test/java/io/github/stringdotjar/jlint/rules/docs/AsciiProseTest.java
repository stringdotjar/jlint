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

class AsciiProseTest {

  private static final RuleHarness HARNESS = RuleHarness.of(new AsciiProse());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new AsciiProse());
  }

  @Test
  void plainAsciiPasses() {
    HARNESS.assertClean("""
        class A {
          // Fast, simple and well-known; 1-2 items.
          /** Returns x - y. */
          int x;
          /*
           * - first
           * - second
           */
        }
        """);
  }

  @Test
  void dashesHaveSpecificMessages() {
    String source = "class A {\n  // a — b\n  // c – d\n}\n";
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(2, findings.size());
    assertEquals("Em dash found; use a comma, a colon or parentheses, or reword the sentence.",
        findings.get(0).message());
    assertEquals("—", RuleHarness.covered(source, findings.get(0)));
    assertEquals("En dash found; use a plain hyphen in ranges and compound words, or reword the sentence.",
        findings.get(1).message());
    assertEquals(null, findings.get(0).fix());
  }

  @Test
  void curlyQuotesAndEllipsisAreFixed() {
    HARNESS.assertFix("class A {\n  // “Hi”, it’s ‘ok’…\n}\n",
        "class A {\n  // \"Hi\", it's 'ok'...\n}\n");
    HARNESS.assertFix("/** It’s done… */\nclass A {}\n", "/** It's done... */\nclass A {}\n");
    HARNESS.assertFix("/// “Quoted”.\nclass A {}\n", "/// \"Quoted\".\nclass A {}\n");
    assertEquals("Curly double quote found; use the ASCII double quote.",
        HARNESS.lint("// “\nclass A {}\n").getFirst().message());
    assertEquals("Curly single quote found; use the ASCII apostrophe.",
        HARNESS.lint("// ’\nclass A {}\n").getFirst().message());
    assertEquals("Ellipsis character found; write three periods instead.",
        HARNESS.lint("// …\nclass A {}\n").getFirst().message());
  }

  @Test
  void arrowsEmojiAndOtherCharactersGetTheirOwnMessages() {
    assertEquals("Arrow symbol found; write it in words, such as 'to' or 'becomes'.",
        HARNESS.lint("// a → b\nclass A {}\n").getFirst().message());
    String emoji = "// ok 😀😀 done\nclass A {}\n";
    List<Finding> findings = HARNESS.lint(emoji);
    assertEquals(1, findings.size());
    assertEquals("Emoji found; use words instead.", findings.getFirst().message());
    assertEquals("😀😀", RuleHarness.covered(emoji, findings.getFirst()));
    String other = "// café\nclass A {}\n";
    findings = HARNESS.lint(other);
    assertEquals("Non-ASCII character U+00E9 (latin small letter e with acute) found; use ASCII text.",
        findings.getFirst().message());
  }

  @Test
  void allowAcceptsCharactersAndCodePoints() {
    String source = "// café — ok\nclass A {}\n";
    assertEquals(2, HARNESS.lint(source).size());
    assertEquals(1, HARNESS.options(Map.of("allow", List.of("é"))).lint(source).size());
    assertEquals(0, HARNESS.options(Map.of("allow", List.of("U+00E9", "u+2014"))).lint(source).size());
  }

  @Test
  void stringsAreOnlyCheckedWhenAsked() {
    String source = "class A {\n  String s = \"café\";\n}\n";
    HARNESS.assertClean(source);
    assertEquals(1, HARNESS.options(Map.of("include-strings", true)).lint(source).size());
  }

  @Test
  void spacedHyphenSeparatorsAreReported() {
    String source = """
        class A {
          // The cache is fast - and simple.
          /** Returns the value -- or zero. */
          int x;
          /// Works well - really.
          int y;
        }
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(3, findings.size());
    assertEquals("-", RuleHarness.covered(source, findings.get(0)));
    assertEquals("--", RuleHarness.covered(source, findings.get(1)));
    assertEquals(0, HARNESS.options(Map.of("hyphen-separator", false)).lint(source).size());
  }

  @Test
  void listsRangesAndCompoundWordsAreNotSeparators() {
    HARNESS.assertClean("""
        /**
         * Lists:
         *
         * <ul>
         *   <li>well-known words
         * </ul>
         *
         * Pages 3 - 5 and a - b are fine.
         */
        class A {}
        """);
  }

  @Test
  void subtractionInCommentsIsNotASeparator() {
    HARNESS.assertClean("""
        class A {
          // height = descent - ascent
          // width - padding * 2
          // the total is (outer - inner) / 2
          // offsetX - offsetY is the gap
          // size - 1 is the last index
          // max_width - min_width
          // call getWidth() - getInset() here
          // a + width - inset
          int x;
          /** Computes top = bottom - height before drawing. */
          int y;
        }
        """);
  }

  @Test
  void proseWithAHyphenSeparatorIsStillReported() {
    HARNESS.assertFindings("""
        class A {
          // This is fast - it avoids copies. // expect: ascii-prose "hyphen"
          // The cache is simple - and small. // expect: ascii-prose "hyphen"
          int x;
        }
        """);
  }
}
