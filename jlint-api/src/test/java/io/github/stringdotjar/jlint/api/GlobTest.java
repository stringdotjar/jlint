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

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class GlobTest {

  @Test
  void singleStarStaysInSegment() {
    Glob glob = Glob.compile("src/*.java");
    assertTrue(glob.matches("src/A.java"));
    assertFalse(glob.matches("src/a/A.java"));
    assertFalse(glob.matches("src/A.javax"));
  }

  @Test
  void doubleStarCrossesSegments() {
    Glob glob = Glob.compile("**/test/**");
    assertTrue(glob.matches("test/A.java"));
    assertTrue(glob.matches("a/b/test/c/A.java"));
    assertFalse(glob.matches("a/testing/A.java"));
    assertTrue(Glob.compile("src/**").matches("src/a/b.java"));
    assertTrue(Glob.compile("a**b").matches("a/x/b"));
  }

  @Test
  void questionMarkClassesAndAlternatives() {
    assertTrue(Glob.compile("A?.java").matches("AB.java"));
    assertFalse(Glob.compile("A?.java").matches("A/.java"));
    assertTrue(Glob.compile("[a-c]x").matches("bx"));
    assertFalse(Glob.compile("[!a-c]x").matches("bx"));
    assertTrue(Glob.compile("[!a-c]x").matches("dx"));
    assertTrue(Glob.compile("*.{java,kt}").matches("A.kt"));
    assertFalse(Glob.compile("*.{java,kt}").matches("A.scala"));
    assertTrue(Glob.compile("a,b").matches("a,b"));
    assertTrue(Glob.compile("a}").matches("a}"));
  }

  @Test
  void escapesAndSpecialCharacters() {
    assertTrue(Glob.compile("a\\*b").matches("a*b"));
    assertFalse(Glob.compile("a\\*b").matches("axb"));
    assertTrue(Glob.compile("(a)+$^|.x").matches("(a)+$^|.x"));
    assertFalse(Glob.compile("a.x").matches("abx"));
    assertTrue(Glob.compile("[\\[]").matches("["));
  }

  @Test
  void leadingDotSlashAndSlashAreIgnored() {
    assertTrue(Glob.compile("./src/A.java").matches("src/A.java"));
    assertTrue(Glob.compile("//src/A.java").matches("src/A.java"));
  }

  @Test
  void rejectsMalformedPatterns() {
    assertThrows(IllegalArgumentException.class, () -> Glob.compile(" "));
    assertThrows(IllegalArgumentException.class, () -> Glob.compile("[abc"));
    assertThrows(IllegalArgumentException.class, () -> Glob.compile("{a,b"));
    assertThrows(IllegalArgumentException.class, () -> Glob.compile("{a,{b}}"));
    assertThrows(IllegalArgumentException.class, () -> Glob.compile("abc\\"));
    assertThrows(IllegalArgumentException.class, () -> Glob.compile("[]"));
  }

  @Test
  void equalityUsesPattern() {
    assertEquals(Glob.compile("a/*"), Glob.compile("a/*"));
    assertEquals(Glob.compile("a/*").hashCode(), Glob.compile("a/*").hashCode());
    assertNotEquals(Glob.compile("a/*"), Glob.compile("b/*"));
    assertNotEquals(Glob.compile("a/*"), "a/*");
    assertEquals("a/*", Glob.compile("a/*").toString());
    assertEquals("./a", Glob.compile("./a").pattern());
  }

  @Test
  void fileMatchingAcceptsTrailingParts() {
    assertTrue(Glob.compile("src/test/**").matchesFile(Path.of("/p/src/test/java/A.java")));
    assertTrue(Glob.matchesAny(List.of("x", "**/package-info.java"), Path.of("/p/a/package-info.java")));
    assertFalse(Glob.matchesAny(List.of("*.java"), Path.of("a/b/A.kt")));
    assertFalse(Glob.matchesAny(List.of(), Path.of("A.java")));
  }
}
