/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EnumsTest {

  @Test
  void levelParsesIgnoringCaseAndWhitespace() {
    assertEquals(Level.WARN, Level.parse(" Warn "));
    assertEquals(Level.OFF, Level.parse("off"));
    assertEquals(Level.ERROR, Level.parse("ERROR"));
    assertEquals(Level.INFO, Level.parse("info"));
  }

  @Test
  void levelRejectsUnknownNames() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> Level.parse("warning"));
    assertTrue(e.getMessage().contains("warning"));
  }

  @Test
  void levelIdsAndOrdering() {
    assertEquals("warn", Level.WARN.id());
    assertFalse(Level.OFF.enabled());
    assertTrue(Level.INFO.enabled());
    assertTrue(Level.ERROR.atLeast(Level.WARN));
    assertTrue(Level.WARN.atLeast(Level.WARN));
    assertFalse(Level.INFO.atLeast(Level.WARN));
  }

  @Test
  void docStyleParses() {
    assertEquals(DocStyle.MARKDOWN, DocStyle.parse("Markdown"));
    assertEquals("either", DocStyle.EITHER.id());
    assertThrows(IllegalArgumentException.class, () -> DocStyle.parse("html"));
  }

  @Test
  void idsAreLowerCase() {
    assertEquals("typed", Tier.TYPED.id());
    assertEquals("performance", Category.PERFORMANCE.id());
    assertEquals("string list", OptionType.STRING_LIST.displayName());
  }

  @Test
  void commentKindKnowsDocKinds() {
    assertTrue(CommentKind.JAVADOC.doc());
    assertTrue(CommentKind.MARKDOWN_DOC.doc());
    assertFalse(CommentKind.LINE.doc());
    assertFalse(CommentKind.BLOCK.doc());
  }
}
