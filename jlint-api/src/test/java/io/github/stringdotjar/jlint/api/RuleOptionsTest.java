/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RuleOptionsTest {

  private static final RuleMeta META = RuleMeta.builder("sample")
      .category(Category.STYLE)
      .summary("A sample rule.")
      .option(OptionSpec.string("prefix", "m", "Prefix."))
      .option(OptionSpec.integer("max", 10, "Limit."))
      .option(OptionSpec.bool("strict", false, "Strictness."))
      .option(OptionSpec.stringList("names", List.of("a"), "Names."))
      .option(OptionSpec.stringMap("pairs", Map.of(), "Pairs."))
      .option(OptionSpec.choice("style", "upper-snake", "Casing.", "upper-snake", "lower-camel"))
      .build();

  @Test
  void defaultsFillEveryOption() {
    RuleOptions options = RuleOptions.defaults(META);
    assertEquals("m", options.string("prefix"));
    assertEquals(10, options.integer("max"));
    assertFalse(options.bool("strict"));
    assertEquals(List.of("a"), options.stringList("names"));
    assertEquals(Map.of(), options.stringMap("pairs"));
    assertEquals("upper-snake", options.choice("style"));
    assertEquals(6, options.asMap().size());
  }

  @Test
  void configuredValuesOverrideDefaults() {
    RuleOptions options = RuleOptions.of(META, Map.of("max", 20L, "strict", true, "style", "lower-camel"));
    assertEquals(20, options.integer("max"));
    assertTrue(options.bool("strict"));
    assertEquals(Casing.LOWER_CAMEL, options.choice("style", Casing.class));
  }

  @Test
  void rejectsUnknownOptionsAndBadValues() {
    assertThrows(IllegalArgumentException.class, () -> RuleOptions.of(META, Map.of("min", 1)));
    assertThrows(IllegalArgumentException.class, () -> RuleOptions.of(META, Map.of("max", "1")));
  }

  @Test
  void accessorsCheckNameAndType() {
    RuleOptions options = RuleOptions.defaults(META);
    assertThrows(IllegalArgumentException.class, () -> options.integer("min"));
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> options.string("max"));
    assertTrue(e.getMessage().contains("is int, not string"));
  }

  @Test
  void equalityUsesRuleAndValues() {
    RuleOptions first = RuleOptions.defaults(META);
    RuleOptions second = RuleOptions.of(META, Map.of());
    assertEquals(first, second);
    assertEquals(first.hashCode(), second.hashCode());
    assertNotEquals(first, RuleOptions.of(META, Map.of("max", 1)));
    assertNotEquals(first, "sample");
    assertTrue(first.toString().contains("sample"));
  }

  enum Casing {
    UPPER_SNAKE,
    LOWER_CAMEL
  }
}
