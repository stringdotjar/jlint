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

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PositionsTest {

  @Test
  void lineIndexHandlesAllLineBreaks() {
    LineIndex index = LineIndex.of("ab\ncd\r\nef\rg");
    assertEquals(4, index.lineCount());
    assertEquals(11, index.length());
    assertEquals(1, index.line(0));
    assertEquals(1, index.line(2));
    assertEquals(2, index.line(3));
    assertEquals(2, index.column(4));
    assertEquals(3, index.line(7));
    assertEquals(4, index.line(10));
    assertEquals(4, index.line(11));
    assertEquals(2, index.column(11));
    assertEquals(7, index.lineStart(3));
    assertEquals(8, index.offset(3, 2));
  }

  @Test
  void lineIndexCountsTabsAsOneColumn() {
    LineIndex index = LineIndex.of("\t\tx");
    assertEquals(3, index.column(2));
  }

  @Test
  void lineIndexOfEmptyAndTrailingBreak() {
    assertEquals(1, LineIndex.of("").lineCount());
    LineIndex index = LineIndex.of("a\n");
    assertEquals(2, index.lineCount());
    assertEquals(2, index.line(2));
  }

  @Test
  void lineIndexGrowsPastInitialCapacity() {
    LineIndex index = LineIndex.of("\n".repeat(40));
    assertEquals(41, index.lineCount());
    assertEquals(41, index.line(40));
  }

  @Test
  void lineIndexRejectsOutOfRange() {
    LineIndex index = LineIndex.of("abc");
    assertThrows(IndexOutOfBoundsException.class, () -> index.line(-1));
    assertThrows(IndexOutOfBoundsException.class, () -> index.line(4));
    assertThrows(IndexOutOfBoundsException.class, () -> index.lineStart(0));
    assertThrows(IndexOutOfBoundsException.class, () -> index.lineStart(2));
    assertThrows(IndexOutOfBoundsException.class, () -> index.offset(1, 9));
  }

  @Test
  void sourceRangeFromOffsets() {
    LineIndex index = LineIndex.of("int x;\nint y;");
    SourceRange range = SourceRange.of(index, 4, 11);
    assertEquals(new SourceRange(4, 11, 1, 5, 2, 5), range);
    assertEquals(7, range.length());
    assertThrows(IllegalArgumentException.class, () -> SourceRange.of(index, 5, 4));
  }

  @Test
  void sourceRangeValidates() {
    assertThrows(IllegalArgumentException.class, () -> new SourceRange(-1, 0, 1, 1, 1, 1));
    assertThrows(IllegalArgumentException.class, () -> new SourceRange(2, 1, 1, 1, 1, 1));
    assertThrows(IllegalArgumentException.class, () -> new SourceRange(0, 1, 0, 1, 1, 1));
    assertThrows(IllegalArgumentException.class, () -> new SourceRange(0, 1, 1, 0, 1, 1));
    assertThrows(IllegalArgumentException.class, () -> new SourceRange(0, 1, 2, 1, 1, 1));
    assertThrows(IllegalArgumentException.class, () -> new SourceRange(0, 1, 1, 1, 1, 0));
    assertThrows(IllegalArgumentException.class, () -> new SourceRange(0, 1, 1, 3, 1, 2));
  }

  @Test
  void findingValidatesAndOrders() {
    SourceRange early = new SourceRange(0, 1, 1, 1, 1, 2);
    SourceRange late = new SourceRange(5, 6, 1, 6, 1, 7);
    Finding a = new Finding("b-rule", Level.WARN, "Message.", Path.of("A.java"), late);
    Finding b = new Finding("a-rule", Level.ERROR, "Message.", Path.of("A.java"), late);
    Finding c = new Finding("z-rule", Level.INFO, "Message.", Path.of("A.java"), early);
    Finding d = new Finding("a-rule", Level.INFO, "Message.", Path.of("B.java"), early);
    List<Finding> list = new ArrayList<>(List.of(d, a, b, c));
    list.sort(Finding.ORDER);
    assertEquals(List.of(c, b, a, d), list);
    assertNull(a.fix());
    assertEquals(Level.ERROR, a.withLevel(Level.ERROR).level());
    assertThrows(IllegalArgumentException.class,
        () -> new Finding("rule", Level.OFF, "Message.", Path.of("A.java"), early));
    assertThrows(IllegalArgumentException.class,
        () -> new Finding("rule", Level.WARN, " ", Path.of("A.java"), early));
  }

  @Test
  void settingsValidate() {
    assertEquals(25, LintSettings.DEFAULTS.javaRelease());
    assertThrows(IllegalArgumentException.class, () -> new LintSettings(7, DocStyle.EITHER, "en", List.of(), false));
    assertThrows(IllegalArgumentException.class, () -> new LintSettings(17, DocStyle.EITHER, " ", List.of(), false));
    List<String> words = new ArrayList<>(List.of("jlint"));
    LintSettings settings = new LintSettings(17, DocStyle.CLASSIC, "en-GB", words, true);
    words.add("other");
    assertEquals(List.of("jlint"), settings.words());
    assertTrue(settings.languageTool());
  }
}
