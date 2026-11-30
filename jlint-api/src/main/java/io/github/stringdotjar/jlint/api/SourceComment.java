/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.Objects;

/**
 * One comment found in a source file.
 *
 * <p>The text is the raw comment exactly as written, including its delimiters ({@code //}, {@code /*} and the closing
 * marker, or every {@code ///} prefix of a Markdown comment) and any line breaks inside it. Offsets are zero-based
 * and the end is exclusive, so {@code source.substring(start, end)} equals {@code text}.
 *
 * @param kind the form of the comment
 * @param text the raw comment text including delimiters
 * @param start the offset of the first character of the comment
 * @param end the offset just after the last character of the comment
 */
public record SourceComment(CommentKind kind, String text, int start, int end) {

  /**
   * Creates and validates a comment.
   *
   * @param kind the form of the comment
   * @param text the raw text
   * @param start the start offset
   * @param end the end offset
   * @throws IllegalArgumentException if the offsets are invalid or do not match the text length
   */
  public SourceComment {
    Objects.requireNonNull(kind, "kind");
    if (start < 0 || end - start != text.length()) {
      throw new IllegalArgumentException("Comment offsets [" + start + ", " + end + ") do not match its text.");
    }
  }
}
