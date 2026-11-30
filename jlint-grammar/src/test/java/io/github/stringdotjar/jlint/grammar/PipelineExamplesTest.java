/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Rule;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class PipelineExamplesTest {

  static Stream<Rule> rules() {
    return new GrammarProvider().rules().stream();
  }

  @ParameterizedTest
  @MethodSource("rules")
  void everyExampleBehavesAsLabeledInTheRealPipeline(Rule rule) {
    String id = rule.meta().id();
    List<CodeExample> examples = rule.meta().examples();
    assertFalse(examples.isEmpty(), id + " has no examples");
    long fixed = 0;
    for (int i = 0; i < examples.size(); i++) {
      CodeExample example = examples.get(i);
      Pipeline pipeline = Pipeline.of(rule, example.options());
      List<Finding> findings = pipeline.lint(example.code());
      long own = findings.stream().filter(f -> f.ruleId().equals(id)).count();
      fixed += findings.stream().filter(f -> f.fix() != null).count();
      assertEquals(findings.size(), own, "Example " + i + " of " + id + " produced a foreign finding: " + findings);
      if (example.compliant()) {
        assertEquals(0, own, "Good example " + i + " of " + id + " has findings: " + findings + "\n" + example.code());
      } else {
        assertTrue(own > 0, "Bad example " + i + " of " + id + " has no finding.\n" + example.code());
      }
    }
    assertEquals(rule.meta().fixable(), fixed > 0, id + " is marked fixable: " + rule.meta().fixable());
  }
}
