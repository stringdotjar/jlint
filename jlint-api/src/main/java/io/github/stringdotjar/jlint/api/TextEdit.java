/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

/**
 * Replaces one range of the source text with new text.
 *
 * <p>Offsets are zero-based indexes into the file's source text, counted in UTF-16 code units (Java {@code char}s).
 * The range runs from {@code start} inclusive to {@code end} exclusive. An edit with {@code start == end} inserts
 * text, and an edit with an empty replacement deletes text.
 *
 * @param start the offset of the first replaced character
 * @param end the offset just after the last replaced character
 * @param replacement the new text
 */
public record TextEdit(int start, int end, String replacement) {

  /**
   * Creates and validates an edit.
   *
   * @param start the start offset
   * @param end the end offset
   * @param replacement the new text
   * @throws IllegalArgumentException if {@code start} is negative or greater than {@code end}
   */
  public TextEdit {
    if (start < 0 || end < start) {
      throw new IllegalArgumentException("Invalid edit range [" + start + ", " + end + ").");
    }
  }

  /**
   * Creates an edit that inserts text.
   *
   * @param offset where to insert
   * @param text the text to insert
   * @return the new edit
   */
  public static TextEdit insert(int offset, String text) {
    return new TextEdit(offset, offset, text);
  }

  /**
   * Creates an edit that deletes text.
   *
   * @param start the offset of the first deleted character
   * @param end the offset just after the last deleted character
   * @return the new edit
   */
  public static TextEdit delete(int start, int end) {
    return new TextEdit(start, end, "");
  }

  /**
   * Creates an edit that replaces text.
   *
   * @param start the offset of the first replaced character
   * @param end the offset just after the last replaced character
   * @param text the new text
   * @return the new edit
   */
  public static TextEdit replace(int start, int end, String text) {
    return new TextEdit(start, end, text);
  }

  /**
   * Tells whether this edit and another one touch the same text.
   *
   * <p>Two edits overlap when their ranges share at least one character, or when both are insertions at the same
   * offset (because the order of the inserted texts would be ambiguous). Edits that merely touch, where one ends
   * exactly where the other starts, do not overlap.
   *
   * @param other the other edit
   * @return {@code true} if the edits conflict
   */
  public boolean overlaps(TextEdit other) {
    if (start == end && other.start == other.end) {
      return start == other.start;
    }
    if (start == end) {
      return start > other.start && start < other.end;
    }
    if (other.start == other.end) {
      return other.start > start && other.start < end;
    }
    return start < other.end && other.start < end;
  }
}
