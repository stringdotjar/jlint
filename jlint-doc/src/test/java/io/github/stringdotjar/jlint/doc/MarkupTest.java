/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MarkupTest {

  @Test
  void spanBasics() {
    Span s = new Span(2, 5);
    assertEquals(3, s.length());
    assertFalse(s.isEmpty());
    assertTrue(s.contains(2));
    assertTrue(s.contains(4));
    assertFalse(s.contains(5));
    assertTrue(new Span(3, 3).isEmpty());
    assertThrows(IllegalArgumentException.class, () -> new Span(-1, 2));
    assertThrows(IllegalArgumentException.class, () -> new Span(4, 3));
  }

  @Test
  void braceEnd() {
    assertEquals(7, Markup.braceEnd("{a{b}c}d", 0));
    assertEquals(-1, Markup.braceEnd("{a{b}", 0));
  }

  @Test
  void codeCloseNeedsEqualRun() {
    assertEquals(5, Markup.codeClose("`a``b`", 0, 1));
    assertEquals(-1, Markup.codeClose("`a\n\nb`", 0, 1));
    assertEquals(-1, Markup.codeClose("``a`", 0, 2));
  }

  @Test
  void bracketsAndParens() {
    assertEquals(6, Markup.closeBracket("[a[b]c]x", 0));
    assertEquals(-1, Markup.closeBracket("[a\n\nb]", 0));
    assertEquals(-1, Markup.closeBracket("[abc", 0));
    assertEquals(4, Markup.closeBracket("[a\\]]", 0));
    assertEquals(5, Markup.closeParen("(a(b))", 0));
  }

  @Test
  void emphasisRules() {
    assertArrayEquals(new int[] {1, 4}, Markup.emphasis("*abc* d", 0));
    assertArrayEquals(new int[] {2, 4}, Markup.emphasis("**ab** d", 0));
    assertNull(Markup.emphasis("* abc*", 0));
    assertNull(Markup.emphasis("*abc ", 0));
    assertNull(Markup.emphasis("****x", 0));
    assertNull(Markup.emphasis("a_b_ c", 1));
    assertArrayEquals(new int[] {1, 3}, Markup.emphasis("_ab_ c", 0));
    assertNull(Markup.emphasis("_ab_c", 0));
    assertArrayEquals(new int[] {1, 8}, Markup.emphasis("*a `*` b* c", 0));
    assertNull(Markup.emphasis("*a\n\nb*", 0));
    assertNull(Markup.emphasis("~a~", 0));
    assertArrayEquals(new int[] {2, 3}, Markup.emphasis("~~a~~", 0));
    assertNull(Markup.emphasis("*a \\* b", 0));
  }

  @Test
  void refRecognition() {
    assertTrue(Markup.looksLikeRef("Foo", true));
    assertTrue(Markup.looksLikeRef("foo.Bar", true));
    assertTrue(Markup.looksLikeRef("#bar(int, String)", true));
    assertTrue(Markup.looksLikeRef("java.base/java.lang.String", true));
    assertFalse(Markup.looksLikeRef("foo", true));
    assertTrue(Markup.looksLikeRef("foo", false));
    assertFalse(Markup.looksLikeRef("", false));
    assertFalse(Markup.looksLikeRef("a b", false));
    assertFalse(Markup.looksLikeRef("1x", false));
    assertFalse(Markup.looksLikeRef("mod/", false));
  }

  @Test
  void simpleNames() {
    String t = "xx java.util.List yy";
    int[] n = Markup.simpleName(t, 3, 17);
    assertEquals("List", t.substring(n[0], n[1]));
    String m = "Foo#bar(int)";
    int[] k = Markup.simpleName(m, 0, m.length());
    assertEquals("bar", m.substring(k[0], k[1]));
    String bare = "#";
    int[] b = Markup.simpleName(bare, 0, 1);
    assertEquals(0, b[0]);
    assertEquals(1, b[1]);
    String mod = "m/a.B";
    int[] j = Markup.simpleName(mod, 0, mod.length());
    assertEquals("B", mod.substring(j[0], j[1]));
  }

  @Test
  void refEnd() {
    assertEquals(20, Markup.refEnd("Foo#bar(int, String) label", 0, 26));
    assertEquals(3, Markup.refEnd("Foo", 0, 3));
  }

  @Test
  void tags() {
    assertArrayEquals(new int[] {1, 2, 3, 0}, Markup.tag("<p>", 0));
    assertArrayEquals(new int[] {2, 5, 6, 1}, Markup.tag("</div>", 0));
    assertNull(Markup.tag("<3", 0));
    assertNull(Markup.tag("<http://x>", 0));
    assertNull(Markup.tag("<a href=\"x", 0));
    assertNull(Markup.tag("<a", 0));
    String quoted = "<a href=\"x>y\" title='>'>";
    assertEquals(quoted.length(), Markup.tag(quoted, 0)[2]);
  }

  @Test
  void entities() {
    assertEquals('<', Markup.decodeEntity("lt"));
    assertEquals('>', Markup.decodeEntity("gt"));
    assertEquals('&', Markup.decodeEntity("amp"));
    assertEquals('"', Markup.decodeEntity("quot"));
    assertEquals('\'', Markup.decodeEntity("apos"));
    assertEquals(' ', Markup.decodeEntity("nbsp"));
    assertEquals('A', Markup.decodeEntity("#65"));
    assertEquals('A', Markup.decodeEntity("#x41"));
    assertEquals(0, Markup.decodeEntity("bogus"));
    assertEquals(0, Markup.decodeEntity("#xZZ"));
    assertEquals(0, Markup.decodeEntity("#0"));
    assertEquals(0, Markup.decodeEntity("#"));
  }

  @Test
  void characterClasses() {
    assertTrue(Markup.isPunct('*'));
    assertFalse(Markup.isPunct('a'));
    assertFalse(Markup.isPunct(' '));
    assertTrue(Markup.isNameChar(':'));
    assertFalse(Markup.isNameChar('}'));
    assertEquals(2, Markup.indexOfIgnoreCase("abCDef", "cd", 0));
    assertEquals(-1, Markup.indexOfIgnoreCase("abc", "x", 0));
  }

  @Test
  void blankLineDetection() {
    assertTrue(Markup.blankLineAt("a\n  \nb", 2));
    assertFalse(Markup.blankLineAt("a\n x\nb", 2));
    assertTrue(Markup.blankLineAt("a\n", 2));
  }
}
