/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProseTextTest {

  @Test
  void contiguousTextMapsOneToOne() {
    ProseText prose = ProseText.of(ProseKind.LINE_COMMENT, "Hello world", 13);
    assertEquals("Hello world", prose.text());
    assertEquals(ProseKind.LINE_COMMENT, prose.kind());
    assertNull(prose.tag());
    assertEquals(13, prose.sourceStart(0));
    assertEquals(19, prose.sourceStart(6));
    assertEquals(24, prose.sourceStart(11));
    assertEquals(13, prose.sourceEnd(0));
    assertEquals(18, prose.sourceEnd(5));
    assertEquals(24, prose.sourceEnd(11));
  }

  @Test
  void gapsAndEntitiesMapToTheirSourceRanges() {
    String source = "/** A &amp; B\n * see {@code x} now */";
    ProseText.Builder builder = ProseText.builder(ProseKind.JAVADOC_SUMMARY).tag("return");
    builder.append("A ", 4);
    builder.append('&', 6, 11);
    builder.append(" B", 11);
    builder.append(' ', 13, 13);
    builder.append("see", 17);
    builder.append(" now", 30);
    ProseText prose = builder.build();
    assertEquals("A & B see now", prose.text());
    assertEquals("return", prose.tag());
    assertEquals(12, builder.length() - 1);
    int amp = prose.text().indexOf('&');
    assertEquals("&amp;", source.substring(prose.sourceStart(amp), prose.sourceEnd(amp + 1)));
    int now = prose.text().indexOf("now");
    assertEquals("now", source.substring(prose.sourceStart(now), prose.sourceEnd(now + 3)));
    int see = prose.text().indexOf("see");
    assertEquals("see", source.substring(prose.sourceStart(see), prose.sourceEnd(see + 3)));
  }

  @Test
  void growsPastInitialCapacity() {
    String text = "x".repeat(100);
    ProseText prose = ProseText.of(ProseKind.BLOCK_COMMENT, text, 5);
    assertEquals(104, prose.sourceStart(99));
    assertEquals(105, prose.sourceEnd(100));
  }

  @Test
  void emptyProseMapsToZero() {
    ProseText prose = ProseText.builder(ProseKind.JAVADOC_BODY).build();
    assertEquals("", prose.text());
    assertEquals(0, prose.sourceStart(0));
    assertEquals(0, prose.sourceEnd(0));
    assertThrows(IndexOutOfBoundsException.class, () -> prose.sourceStart(1));
    assertThrows(IndexOutOfBoundsException.class, () -> prose.sourceEnd(-1));
  }

  @Test
  void builderRejectsInvalidRanges() {
    ProseText.Builder builder = ProseText.builder(ProseKind.LINE_COMMENT);
    assertThrows(IllegalArgumentException.class, () -> builder.append('a', -1, 0));
    assertThrows(IllegalArgumentException.class, () -> builder.append('a', 3, 2));
    builder.append('a', 5, 6);
    assertThrows(IllegalArgumentException.class, () -> builder.append('b', 4, 5));
  }

  @Test
  void equality() {
    ProseText first = ProseText.of(ProseKind.LINE_COMMENT, "Hi", 3);
    ProseText second = ProseText.of(ProseKind.LINE_COMMENT, "Hi", 3);
    assertEquals(first, second);
    assertEquals(first.hashCode(), second.hashCode());
    assertNotEquals(first, ProseText.of(ProseKind.LINE_COMMENT, "Hi", 4));
    assertNotEquals(first, ProseText.of(ProseKind.BLOCK_COMMENT, "Hi", 3));
    assertNotEquals(first, ProseText.of(ProseKind.LINE_COMMENT, "Ho", 3));
    assertNotEquals(first, "Hi");
    assertTrue(first.toString().contains("Hi"));
  }
}
