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

class ShortLinksTest {

  private static final RuleHarness HARNESS = RuleHarness.of(new ShortLinks());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new ShortLinks());
  }

  @Test
  void reportsQualifiedClassicLinks() {
    String source = """
        /**
         * Wraps {@link java.util.List} and {@linkplain java.util.Map#size() size} and {@link List}.
         *
         * @see java.io.File
         */
        class A {}
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(3, findings.size());
    assertEquals("java.util.List", RuleHarness.covered(source, findings.get(0)));
    assertEquals("Use the simple name 'List' and import the type instead of the qualified name 'java.util.List'.",
        findings.get(0).message());
    assertEquals("java.util.Map#size()", RuleHarness.covered(source, findings.get(1)));
    assertEquals("java.io.File", RuleHarness.covered(source, findings.get(2)));
  }

  @Test
  void reportsQualifiedMarkdownLinks() {
    String source = """
        /// Wraps [java.util.List] and [the map][java.util.Map] and [`label`][java.util.Set] and [List].
        class A {}
        """;
    List<Finding> findings = HARNESS.lint(source);
    assertEquals(3, findings.size());
    assertEquals("java.util.List", RuleHarness.covered(source, findings.get(0)));
    assertEquals("java.util.Map", RuleHarness.covered(source, findings.get(1)));
  }

  @Test
  void simpleAndMemberLinksPass() {
    HARNESS.assertClean("""
        /** Uses {@link List}, {@link List#size()}, {@link #run()} and {@link Outer.Inner}. */
        class A {
          /** Runs. */
          void run() {}
        }
        """);
  }

  @Test
  void allowPackagesAcceptsListedPackages() {
    String source = "/** Uses {@link java.sql.Date} and {@link java.util.Date}. */\nclass A {}\n";
    List<Finding> findings = HARNESS.options(Map.of("allow-packages", List.of("java.sql"))).lint(source);
    assertEquals(1, findings.size());
    assertEquals("java.util.Date", RuleHarness.covered(source, findings.getFirst()));
  }

  @Test
  void allowInSkipsMatchingFiles() {
    String source = "/** Uses {@link java.util.Date}. */\nclass A {}\n";
    assertEquals(1, HARNESS.lint(source).size());
    HARNESS.file("package-info.java").assertClean(source);
    HARNESS.file("src/test/java/ATest.java").options(Map.of("allow-in", List.of("**/test/**"))).assertClean(source);
    HARNESS.file("src/main/java/Gen.java").options(Map.of("allow-in", List.of("Gen*.java"))).assertClean(source);
    assertEquals(1, HARNESS.file("src/main/java/Other.java").options(Map.of("allow-in", List.of("Gen*.java")))
        .lint(source).size());
  }

  @Test
  void codeSpansAreNotLinks() {
    HARNESS.assertClean("""
        /// Mentions `[java.util.List]` as code.
        class A {}
        """);
  }
}
