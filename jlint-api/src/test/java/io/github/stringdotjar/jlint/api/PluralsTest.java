/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PluralsTest {

  @Test
  void oneUsesTheSingular() {
    assertEquals("1 fix", Plurals.count(1, "fix"));
    assertEquals("1 file", Plurals.count(1, "file"));
    assertEquals("1 entry", Plurals.count(1, "entry"));
  }

  @Test
  void zeroAndManyUseThePlural() {
    assertEquals("0 files", Plurals.count(0, "file"));
    assertEquals("2 files", Plurals.count(2, "file"));
    assertEquals("12 errors", Plurals.count(12, "error"));
  }

  @Test
  void regularRulesCoverSibilantsAndConsonantY() {
    assertEquals("2 fixes", Plurals.count(2, "fix"));
    assertEquals("2 passes", Plurals.count(2, "pass"));
    assertEquals("2 matches", Plurals.count(2, "match"));
    assertEquals("2 pushes", Plurals.count(2, "push"));
    assertEquals("2 quizzes", Plurals.count(2, "quizz"));
    assertEquals("2 entries", Plurals.count(2, "entry"));
    assertEquals("2 keys", Plurals.count(2, "key"));
  }

  @Test
  void explicitPluralIsUsedAsGiven() {
    assertEquals("1 info", Plurals.count(1, "info", "infos"));
    assertEquals("3 infos", Plurals.count(3, "info", "infos"));
    assertEquals("2 children", Plurals.count(2, "child", "children"));
  }
}
