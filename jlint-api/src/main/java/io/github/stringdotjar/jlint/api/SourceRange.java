/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

/**
 * A range of a source file, given both as character offsets and as line and column numbers.
 *
 * <p>Offsets are zero-based and the end offset is exclusive. Lines and columns are one-based, and the end position is
 * the position of the end offset, so a range covering the word {@code int} at the start of a file runs from line 1,
 * column 1 to line 1, column 4. See {@link LineIndex} for how columns are counted.
 *
 * @param start the offset of the first character
 * @param end the offset just after the last character
 * @param startLine the line of {@code start}
 * @param startColumn the column of {@code start}
 * @param endLine the line of {@code end}
 * @param endColumn the column of {@code end}
 */
public record SourceRange(int start, int end, int startLine, int startColumn, int endLine, int endColumn) {

  /**
   * Creates and validates a range.
   *
   * @param start the start offset
   * @param end the end offset
   * @param startLine the start line
   * @param startColumn the start column
   * @param endLine the end line
   * @param endColumn the end column
   * @throws IllegalArgumentException if an offset is negative, the end comes before the start, or a line or column is
   *     below one
   */
  public SourceRange {
    if (start < 0 || end < start) {
      throw new IllegalArgumentException("Invalid offset range [" + start + ", " + end + ").");
    }
    if (startLine < 1 || startColumn < 1 || endLine < startLine || endColumn < 1
        || (endLine == startLine && endColumn < startColumn)) {
      throw new IllegalArgumentException("Invalid position range " + startLine + ":" + startColumn + " to "
          + endLine + ":" + endColumn + ".");
    }
  }

  /**
   * Creates a range from offsets, computing lines and columns with an index.
   *
   * @param lines the index of the source text the offsets refer to
   * @param start the start offset
   * @param end the end offset
   * @return the new range
   * @throws IndexOutOfBoundsException if an offset is outside the text
   * @throws IllegalArgumentException if {@code end} is before {@code start}
   */
  public static SourceRange of(LineIndex lines, int start, int end) {
    if (end < start) {
      throw new IllegalArgumentException("Invalid offset range [" + start + ", " + end + ").");
    }
    return new SourceRange(start, end, lines.line(start), lines.column(start), lines.line(end), lines.column(end));
  }

  /**
   * Returns the number of characters in the range.
   *
   * @return {@code end - start}
   */
  public int length() {
    return end - start;
  }
}
