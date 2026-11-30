/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class UnifiedDiffTest {

  @Test
  void equalTextsHaveNoDiff() {
    assertEquals("", UnifiedDiff.diff("f", "a\n", "a\n"));
  }

  @Test
  void insertionAndDeletion() {
    assertEquals("--- a/f\n+++ b/f\n@@ -1,2 +1,3 @@\n a\n+b\n c\n", UnifiedDiff.diff("f", "a\nc\n", "a\nb\nc\n"));
    assertEquals("--- a/f\n+++ b/f\n@@ -1,3 +1,2 @@\n a\n-b\n c\n", UnifiedDiff.diff("f", "a\nb\nc\n", "a\nc\n"));
  }

  @Test
  void emptyBeforeAndAfter() {
    assertEquals("--- a/f\n+++ b/f\n@@ -0,0 +1,2 @@\n+a\n+b\n", UnifiedDiff.diff("f", "", "a\nb\n"));
    assertEquals("--- a/f\n+++ b/f\n@@ -1 +0,0 @@\n-a\n", UnifiedDiff.diff("f", "a\n", ""));
  }

  @Test
  void distantChangesGetSeparateHunks() {
    StringBuilder before = new StringBuilder();
    for (int i = 1; i <= 20; i++) {
      before.append("line").append(i).append('\n');
    }
    String after = before.toString().replace("line2\n", "two\n").replace("line19\n", "nineteen\n");
    String diff = UnifiedDiff.diff("f", before.toString(), after);
    assertEquals(2, diff.split("@@ -", -1).length - 1);
    assertEquals("--- a/f\n+++ b/f\n@@ -1,5 +1,5 @@\n line1\n-line2\n+two\n line3\n line4\n line5\n"
        + "@@ -16,5 +16,5 @@\n line16\n line17\n line18\n-line19\n+nineteen\n line20\n", diff);
  }

  @Test
  void nearbyChangesShareAHunk() {
    String diff = UnifiedDiff.diff("f", "a\n1\n2\nb\n3\n4\nc\n", "a\n1\n2\nB\n3\n4\nC\n");
    assertEquals(1, diff.split("@@ -", -1).length - 1);
  }

  @Test
  void missingFinalNewlineIsMarked() {
    assertEquals("--- a/f\n+++ b/f\n@@ -1 +1 @@\n-a\n\\ No newline at end of file\n+a\n", UnifiedDiff.diff("f", "a", "a\n"));
  }
}
