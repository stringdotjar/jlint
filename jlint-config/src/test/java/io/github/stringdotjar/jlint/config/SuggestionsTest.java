/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SuggestionsTest {

  @Test
  void distanceCountsSwapsAsOneEdit() {
    assertEquals(0, Suggestions.distance("abc", "abc"));
    assertEquals(1, Suggestions.distance("abc", "acb"));
    assertEquals(3, Suggestions.distance("", "abc"));
    assertEquals(3, Suggestions.distance("abc", ""));
    assertEquals(1, Suggestions.distance("kitten", "sitten"));
    assertEquals(3, Suggestions.distance("kitten", "sitting"));
  }

  @Test
  void suggestsClosePlausibleMatches() {
    List<String> known = List.of("rules", "java", "overrides");
    assertEquals(Optional.of("rules"), Suggestions.closest("rulse", known));
    assertEquals(Optional.of("overrides"), Suggestions.closest("override", known));
    assertEquals(Optional.of("java"), Suggestions.closest("jav", known));
    assertTrue(Suggestions.closest("banana", known).isEmpty());
    assertTrue(Suggestions.closest("x", List.of()).isEmpty());
  }

  @Test
  void prefersTheClosestCandidate() {
    assertEquals(Optional.of("warn"), Suggestions.closest("warning", List.of("off", "info", "warn", "error")));
    assertEquals(Optional.of("max"), Suggestions.closest("mx", List.of("level", "max", "min")));
  }

  @Test
  void hintFormatsSentence() {
    assertEquals(" Did you mean 'rules'?", Suggestions.hint("rule", List.of("rules")));
    assertEquals("", Suggestions.hint("zzz", List.of("rules")));
  }
}
