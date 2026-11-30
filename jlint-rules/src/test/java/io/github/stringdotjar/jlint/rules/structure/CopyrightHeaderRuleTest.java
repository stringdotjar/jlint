/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.time.Year;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CopyrightHeaderRuleTest {

  private static final String TEMPLATE = "/*\n * Copyright (c) {year} Example\n */";
  private static final String FIXED = "/*\n * Copyright (c) {year} {any}\n */";

  private final RuleHarness harness = RuleHarness.of(new CopyrightHeaderRule());
  private final RuleHarness configured = harness.options(Map.of("template", TEMPLATE));

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new CopyrightHeaderRule(), Map.of("template", FIXED));
  }

  @Test
  void doesNothingWithoutATemplate() {
    harness.assertClean("class A {}\n");
  }

  @Test
  void acceptsMatchingHeaders() {
    configured.assertClean("/*\n * Copyright (c) 2026 Example\n */\npackage a;\n\nclass A {}\n");
    configured.assertClean("\n\n/*\n * Copyright (c) 2024-2026 Example\n */\nclass A {}\n");
    configured.assertClean("/*\r\n * Copyright (c) 1999 Example\r\n */\r\nclass A {}\r\n");
    configured.assertClean("");
    harness.options(Map.of("template", FIXED))
        .assertClean("/*\n * Copyright (c) 2026 Any Name Here\n */\nclass A {}\n");
  }

  @Test
  void reportsAndFixesAMissingHeader() {
    String year = Year.now().toString();
    List<Finding> findings = configured.lint("class A {}\n");
    assertEquals(1, findings.size());
    assertEquals("The file has no copyright header.", findings.getFirst().message());
    configured.assertFix("class A {}\n", "/*\n * Copyright (c) " + year + " Example\n */\n\nclass A {}\n");
    configured.assertFix("/** Doc. */\nclass A {}\n",
        "/*\n * Copyright (c) " + year + " Example\n */\n\n/** Doc. */\nclass A {}\n");
  }

  @Test
  void differentHeadersAndWildcardTemplatesAreNotFixed() {
    String other = "/* Copyright someone else */\nclass A {}\n";
    assertEquals("The copyright header does not match the template.", configured.lint(other).getFirst().message());
    assertEquals(other, configured.fix(other));
    String line = "// header\nclass A {}\n";
    assertEquals(line, configured.fix(line));
    String bare = "class A {}\n";
    RuleHarness wild = harness.options(Map.of("template", FIXED));
    assertEquals(1, wild.lint(bare).size());
    assertEquals(bare, wild.fix(bare));
    configured.assertClean("/*\n * Copyright (c) 2026 Example\n */\nclass A {}\n");
    assertEquals(1, configured.lint("/*\n * Copyright (c) 26 Example\n */\nclass A {}\n").size());
  }

  @Test
  void skippedFilesAreIgnored() {
    configured.file("src/pkg/package-info.java").assertClean("package pkg;\n");
    configured.file("module-info.java").assertClean("module m {}\n");
    configured.options(Map.of("template", TEMPLATE, "skip", List.of("gen/**")))
        .file("gen/A.java").assertClean("class A {}\n");
    assertEquals(1, configured.options(Map.of("template", TEMPLATE, "skip", List.of()))
        .file("package-info.java").lint("package pkg;\n").size());
  }
}
