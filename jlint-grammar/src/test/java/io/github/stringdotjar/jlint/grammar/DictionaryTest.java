/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class DictionaryTest {

  private static final Dictionary DICTIONARY = Dictionary.get();

  @Test
  void isLoadedOnceAndShared() {
    assertSame(Dictionary.get(), Dictionary.get());
    assertTrue(DICTIONARY.size() > 100_000, "size " + DICTIONARY.size());
  }

  @Test
  void knowsCommonWordsInAnyLetterCase() {
    String[] words = {"the", "The", "THE", "receive", "received", "receiving", "running", "boolean", "a", "I"};
    for (String word : words) {
      assertTrue(DICTIONARY.contains(word), word);
    }
  }

  @Test
  void knowsContractionsWithPlainAndCurlyApostrophes() {
    assertTrue(DICTIONARY.contains("don't"));
    assertTrue(DICTIONARY.contains("don\u2019t"));
    assertTrue(DICTIONARY.contains("It's"));
  }

  @Test
  void rejectsUnknownEmptyAndNonLetterWords() {
    String longWord = "a".repeat(60);
    for (String word : new String[] {"recieve", "zzzzqx", "", "foo1", "caf\u00e9", "a-b", "x y", longWord}) {
      assertFalse(DICTIONARY.contains(word), word);
    }
  }

  @Test
  void containsWorksOnSlicesOfLargerText() {
    String text = "xx Receive yy";
    assertTrue(DICTIONARY.contains(text, 3, 10));
    assertFalse(DICTIONARY.contains(text, 3, 11));
    assertFalse(DICTIONARY.contains(text, 3, 3));
  }

  @Test
  void bundlesProgrammingTermsSeparately() {
    assertTrue(DICTIONARY.isTech("javadoc"));
    assertFalse(DICTIONARY.isTech("receive"));
    assertFalse(DICTIONARY.contains("javadoc"));
  }

  @Test
  void suggestsTheClosestWordsFirst() {
    String[] suggestions = DICTIONARY.suggest("recieve", 3);
    assertEquals("receive", suggestions[0]);
    assertTrue(suggestions.length <= 3);
    assertEquals("receive", DICTIONARY.suggest("receeve", 1)[0]);
    assertEquals(1, DICTIONARY.suggest("receeve", 1).length);
    assertEquals("the", DICTIONARY.suggest("teh", 3)[0]);
  }

  @Test
  void suggestionsAreSortedByDistanceThenSimilarity() {
    assertEquals("word", DICTIONARY.suggest("wrod", 3)[0]);
    String[] suggestions = DICTIONARY.suggest("helo", 40);
    assertTrue(Arrays.asList(suggestions).contains("hello"), Arrays.toString(suggestions));
    assertTrue(Arrays.asList(suggestions).contains("help"), Arrays.toString(suggestions));
  }

  @Test
  void suggestsNothingForVeryShortVeryLongOrFarWordsOrZeroMax() {
    assertArrayEquals(new String[0], DICTIONARY.suggest("zz", 3));
    assertArrayEquals(new String[0], DICTIONARY.suggest("a".repeat(30), 3));
    assertArrayEquals(new String[0], DICTIONARY.suggest("qzxwvkjhoa", 3));
    assertArrayEquals(new String[0], DICTIONARY.suggest("recieve", 0));
  }

  @Test
  void neverSuggestsApostropheWordsForPlainQueries() {
    for (String suggestion : DICTIONARY.suggest("zig", 3)) {
      assertFalse(suggestion.indexOf('\'') >= 0, suggestion);
    }
    boolean found = false;
    for (String suggestion : DICTIONARY.suggest("dont'", 3)) {
      found |= suggestion.equals("don't");
    }
    assertTrue(found);
  }
}
