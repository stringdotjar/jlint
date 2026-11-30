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

import java.util.List;
import org.junit.jupiter.api.Test;

class FixTest {

  @Test
  void editFactories() {
    assertEquals(new TextEdit(3, 3, "x"), TextEdit.insert(3, "x"));
    assertEquals(new TextEdit(1, 4, ""), TextEdit.delete(1, 4));
    assertEquals(new TextEdit(1, 4, "y"), TextEdit.replace(1, 4, "y"));
    assertThrows(IllegalArgumentException.class, () -> new TextEdit(-1, 2, ""));
    assertThrows(IllegalArgumentException.class, () -> new TextEdit(3, 2, ""));
  }

  @Test
  void overlapRules() {
    TextEdit range = TextEdit.delete(2, 6);
    assertTrue(range.overlaps(TextEdit.delete(5, 8)));
    assertTrue(range.overlaps(TextEdit.delete(0, 3)));
    assertFalse(range.overlaps(TextEdit.delete(6, 8)));
    assertFalse(range.overlaps(TextEdit.delete(0, 2)));
    assertTrue(range.overlaps(TextEdit.insert(4, "x")));
    assertTrue(TextEdit.insert(4, "x").overlaps(range));
    assertFalse(range.overlaps(TextEdit.insert(2, "x")));
    assertFalse(range.overlaps(TextEdit.insert(6, "x")));
    assertFalse(TextEdit.insert(6, "x").overlaps(range));
    assertTrue(TextEdit.insert(1, "a").overlaps(TextEdit.insert(1, "b")));
    assertFalse(TextEdit.insert(1, "a").overlaps(TextEdit.insert(2, "b")));
  }

  @Test
  void fixSortsEditsAndApplies() {
    Fix fix = Fix.of("Rename.", TextEdit.replace(8, 11, "baz"), TextEdit.replace(0, 3, "int"));
    assertEquals(0, fix.edits().getFirst().start());
    assertEquals("int foo baz;", fix.apply("var foo bar;"));
  }

  @Test
  void fixAppliesInsertionsAndDeletions() {
    Fix fix = Fix.of("Tidy.", TextEdit.insert(0, "// "), TextEdit.delete(5, 6));
    assertEquals("// abcde", fix.apply("abcdef"));
  }

  @Test
  void fixValidates() {
    assertThrows(IllegalArgumentException.class, () -> Fix.of(" ", TextEdit.insert(0, "x")));
    assertThrows(IllegalArgumentException.class, () -> new Fix("Nothing.", List.of()));
    assertThrows(IllegalArgumentException.class,
        () -> Fix.of("Overlap.", TextEdit.delete(0, 4), TextEdit.delete(3, 5)));
    assertThrows(IllegalArgumentException.class,
        () -> Fix.of("Same spot.", TextEdit.insert(2, "a"), TextEdit.insert(2, "b")));
    Fix tooFar = Fix.of("Too far.", TextEdit.delete(2, 9));
    assertThrows(IllegalArgumentException.class, () -> tooFar.apply("abc"));
  }

  @Test
  void conflictDetection() {
    Fix first = Fix.of("A.", TextEdit.delete(0, 3));
    assertTrue(first.conflictsWith(Fix.of("B.", TextEdit.delete(2, 4))));
    assertFalse(first.conflictsWith(Fix.of("C.", TextEdit.delete(3, 4))));
  }
}
