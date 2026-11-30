/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class OptionProblemTest {

  @Test
  void collectReturnsNothingForAPassingCheck() {
    assertTrue(OptionProblem.collect(() -> {}).isEmpty());
  }

  @Test
  void collectNamesTheOptionOfAnOptionException() {
    List<OptionProblem> found = OptionProblem.collect(() -> {
      throw new OptionException("order", "Bad order.");
    });
    assertEquals(new OptionProblem("order", "Bad order."), found.getFirst());
  }

  @Test
  void collectKeepsPlainExceptionsWithoutAnOption() {
    List<OptionProblem> found = OptionProblem.collect(() -> {
      throw new IllegalArgumentException("Bad value.");
    });
    assertNull(found.getFirst().option());
    assertEquals("Bad value.", found.getFirst().message());
  }

  @Test
  void invalidGlobsReportsEachBadPattern() {
    List<OptionProblem> found = OptionProblem.invalidGlobs("allow-in", List.of("ok/**", "[bad", "{a"));
    assertEquals(2, found.size());
    assertEquals("allow-in", found.getFirst().option());
    assertTrue(OptionProblem.invalidGlobs("allow-in", List.of("**/x")).isEmpty());
  }

  @Test
  void blankMessagesAreRejected() {
    assertThrows(IllegalArgumentException.class, () -> new OptionProblem("x", " "));
  }

  @Test
  void rulesAcceptEverythingByDefault() {
    Rule rule = new Rule() {
      @Override
      public RuleMeta meta() {
        return RuleMeta.builder("sample-rule").category(Category.STYLE).summary("A sample.").build();
      }

      @Override
      public FileCheck start(RuleContext context) {
        return null;
      }
    };
    assertTrue(rule.validate(RuleOptions.defaults(rule.meta())).isEmpty());
  }
}
