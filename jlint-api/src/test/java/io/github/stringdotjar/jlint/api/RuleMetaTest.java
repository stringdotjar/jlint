/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RuleMetaTest {

  @Test
  void builderAppliesDefaults() {
    RuleMeta meta = RuleMeta.builder("line-length").category(Category.STYLE).summary("Lines must be short.").build();
    assertEquals(Tier.SYNTAX, meta.tier());
    assertEquals(Level.WARN, meta.defaultLevel());
    assertEquals("", meta.description());
    assertTrue(meta.options().isEmpty());
    assertTrue(meta.examples().isEmpty());
    assertFalse(meta.fixable());
  }

  @Test
  void builderMarksFixableRules() {
    RuleMeta.Builder builder = RuleMeta.builder("rule").category(Category.STYLE).summary("Fine.");
    assertFalse(builder.build().fixable());
    assertTrue(builder.fixable().build().fixable());
  }

  @Test
  void earlierConstructorIsNotFixable() {
    RuleMeta meta = new RuleMeta("rule", Category.STYLE, Tier.SYNTAX, Level.WARN, "Fine.", "", List.of(), List.of());
    assertFalse(meta.fixable());
    assertEquals("rule", meta.id());
  }

  @Test
  void builderSetsEverything() {
    RuleMeta meta = RuleMeta.builder("acme/no-sleep")
        .category(Category.PERFORMANCE)
        .tier(Tier.TYPED)
        .level(Level.ERROR)
        .summary("  Do not sleep.  ")
        .description("  Sleeping blocks threads.\n\nUse a scheduler.  ")
        .option(OptionSpec.integer("max", 3, "Limit."))
        .example(CodeExample.bad("Thread.sleep(1);", "Blocks the thread."))
        .example(CodeExample.good("scheduler.run();"))
        .build();
    assertEquals("acme/no-sleep", meta.id());
    assertEquals("Do not sleep.", meta.summary());
    assertEquals("Sleeping blocks threads.\n\nUse a scheduler.", meta.description());
    assertEquals(2, meta.examples().size());
    assertTrue(meta.option("max").isPresent());
    assertFalse(meta.option("min").isPresent());
  }

  @Test
  void rejectsMalformedIds() {
    for (String id : List.of("LineLength", "line_length", "-line", "line-", "a//b", "a/b/c", "1line", "")) {
      assertThrows(IllegalArgumentException.class,
          () -> RuleMeta.builder(id).category(Category.STYLE).summary("Fine.").build(), id);
    }
  }

  @Test
  void rejectsBadSummaries() {
    for (String summary : List.of("", "No period", "Two\nlines.")) {
      assertThrows(IllegalArgumentException.class,
          () -> RuleMeta.builder("rule").category(Category.STYLE).summary(summary).build(), summary);
    }
  }

  @Test
  void requiresCategoryAndUniqueOptions() {
    assertThrows(IllegalStateException.class, () -> RuleMeta.builder("rule").summary("Fine.").build());
    assertThrows(IllegalArgumentException.class, () -> RuleMeta.builder("rule")
        .category(Category.STYLE)
        .summary("Fine.")
        .option(OptionSpec.integer("max", 1, "Limit."))
        .option(OptionSpec.integer("max", 2, "Limit."))
        .build());
  }

  @Test
  void examplesValidate() {
    CodeExample good = CodeExample.good("int x;", "Fine.");
    assertTrue(good.compliant());
    assertEquals("Fine.", good.explanation());
    CodeExample bad = CodeExample.bad("int X;");
    assertFalse(bad.compliant());
    assertNull(bad.explanation());
    assertThrows(IllegalArgumentException.class, () -> CodeExample.good(" "));
    assertThrows(IllegalArgumentException.class, () -> CodeExample.good("x", " "));
  }

  @Test
  void examplesCanCarryOptions() {
    CodeExample plain = CodeExample.bad("int X;", "Wrong case.");
    assertTrue(plain.options().isEmpty());
    CodeExample configured = plain.with(Map.of("style", "camel"));
    assertEquals(Map.of("style", "camel"), configured.options());
    assertEquals("Wrong case.", configured.explanation());
    assertFalse(configured.compliant());
    assertTrue(plain.options().isEmpty());
  }
}
