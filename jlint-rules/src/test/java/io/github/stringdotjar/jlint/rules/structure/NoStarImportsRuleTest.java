/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NoStarImportsRuleTest {

  private final RuleHarness harness = RuleHarness.of(new NoStarImportsRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new NoStarImportsRule());
  }

  @Test
  void reportsStarImports() {
    harness.assertFindings("""
        package demo;

        import java.util.*; // expect: no-star-imports "java.util.*"
        import java.util.List;
        import static java.lang.Math.*; // expect: no-star-imports "java.lang.Math.*"
        import static java.lang.Math.abs;

        class A {}
        """);
  }

  @Test
  void allowStaticAndPackages() {
    String source = """
        import java.util.*;
        import java.io.*; // expect: no-star-imports
        import static org.junit.Assert.*;
        import static org.junit.Assume.*; // expect: no-star-imports

        class A {}
        """;
    harness.options(Map.of("allow", List.of("java.util.*", "org.junit.Assert"))).assertFindings(source);
    harness.options(Map.of("allow-static", true)).assertFindings("""
        import java.util.*; // expect: no-star-imports
        import static org.junit.Assert.*;

        class A {}
        """);
  }

  @Test
  void cleanFileHasNoFindings() {
    harness.assertClean("import java.util.List;\nclass A {}\n");
    harness.assertClean("class A {}\n");
    List<Finding> findings = harness.lint("import a.b.*;\nclass A {}\n");
    assertEquals(1, findings.size());
  }
}
