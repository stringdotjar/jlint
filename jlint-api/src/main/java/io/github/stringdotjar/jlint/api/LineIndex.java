/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.Arrays;

/**
 * Converts between character offsets and line and column numbers of one source text.
 *
 * <p>Lines and columns are one-based, matching what editors show. A column counts UTF-16 code units (Java
 * {@code char}s) from the start of the line, and a tab counts as one column. This differs from javac's own
 * {@code LineMap}, which expands tabs, so tools should use this class whenever they print positions. Lines end at
 * {@code \n}, {@code \r\n} or a lone {@code \r}.
 *
 * <p>Building an index scans the text once; every lookup afterwards is a binary search. Instances are immutable and
 * safe to share between threads.
 */
public final class LineIndex {

  private final int length;
  private final int[] lineStarts;

  private LineIndex(int length, int[] lineStarts) {
    this.length = length;
    this.lineStarts = lineStarts;
  }

  /**
   * Builds the index of a source text.
   *
   * @param text the complete source text
   * @return the index
   */
  public static LineIndex of(CharSequence text) {
    int[] starts = new int[16];
    int count = 1;
    int length = text.length();
    for (int i = 0; i < length; i++) {
      char c = text.charAt(i);
      if (c == '\n' || c == '\r') {
        if (c == '\r' && i + 1 < length && text.charAt(i + 1) == '\n') {
          i++;
        }
        if (count == starts.length) {
          starts = Arrays.copyOf(starts, count * 2);
        }
        starts[count++] = i + 1;
      }
    }
    return new LineIndex(length, Arrays.copyOf(starts, count));
  }

  /**
   * Returns the line that contains an offset.
   *
   * @param offset a character offset from {@code 0} to the text length, inclusive
   * @return the one-based line number
   * @throws IndexOutOfBoundsException if {@code offset} is outside the text
   */
  public int line(int offset) {
    checkOffset(offset);
    int found = Arrays.binarySearch(lineStarts, offset);
    return found >= 0 ? found + 1 : -found - 1;
  }

  /**
   * Returns the column of an offset within its line.
   *
   * @param offset a character offset from {@code 0} to the text length, inclusive
   * @return the one-based column number
   * @throws IndexOutOfBoundsException if {@code offset} is outside the text
   */
  public int column(int offset) {
    return offset - lineStarts[line(offset) - 1] + 1;
  }

  /**
   * Returns the offset of the first character of a line.
   *
   * @param line the one-based line number
   * @return the offset where the line starts
   * @throws IndexOutOfBoundsException if the text has no such line
   */
  public int lineStart(int line) {
    if (line < 1 || line > lineStarts.length) {
      throw new IndexOutOfBoundsException("Line " + line + " is outside 1.." + lineStarts.length + ".");
    }
    return lineStarts[line - 1];
  }

  /**
   * Returns the offset of a line and column.
   *
   * @param line the one-based line number
   * @param column the one-based column number
   * @return the matching offset
   * @throws IndexOutOfBoundsException if the text has no such line or the resulting offset is outside the text
   */
  public int offset(int line, int column) {
    int offset = lineStart(line) + column - 1;
    checkOffset(offset);
    return offset;
  }

  private void checkOffset(int offset) {
    if (offset < 0 || offset > length) {
      throw new IndexOutOfBoundsException("Offset " + offset + " is outside 0.." + length + ".");
    }
  }

  /**
   * Returns the number of lines.
   *
   * <p>An empty text has one line, and a text that ends with a line break has an empty last line.
   *
   * @return the line count, at least {@code 1}
   */
  public int lineCount() {
    return lineStarts.length;
  }

  /**
   * Returns the length of the indexed text.
   *
   * @return the number of characters
   */
  public int length() {
    return length;
  }
}
