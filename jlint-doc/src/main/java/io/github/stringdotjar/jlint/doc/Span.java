/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

/**
 * A half-open range of source offsets.
 *
 * <p>Offsets are zero-based UTF-16 indexes into the source file, the same unit used everywhere in jlint. The range
 * includes {@code start} and excludes {@code end}, so {@code source.substring(span.start(), span.end())} is the text
 * the span covers.
 *
 * @param start the first offset in the range
 * @param end the offset just after the last character of the range
 */
public record Span(int start, int end) {

  /**
   * Creates a span.
   *
   * @throws IllegalArgumentException if {@code start} is negative or {@code end} is before {@code start}
   */
  public Span {
    if (start < 0 || end < start) {
      throw new IllegalArgumentException("Invalid span [" + start + ", " + end + ").");
    }
  }

  /**
   * Returns the number of source characters covered.
   *
   * @return {@code end - start}
   */
  public int length() {
    return end - start;
  }

  /**
   * Tells whether the span covers nothing.
   *
   * @return {@code true} when {@code start == end}
   */
  public boolean isEmpty() {
    return start == end;
  }

  /**
   * Tells whether an offset lies inside the span.
   *
   * @param offset the source offset to test
   * @return {@code true} when {@code start <= offset < end}
   */
  public boolean contains(int offset) {
    return offset >= start && offset < end;
  }
}
