/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

/**
 * The syntactic form of a comment.
 *
 * <p>See {@link CommentScanner} for exactly how each form is recognized.
 */
public enum CommentKind {

  /** A comment that starts with {@code //} and runs to the end of the line. */
  LINE,

  /** A comment between {@code /*} and the closing marker that is not a documentation comment. */
  BLOCK,

  /** A classic documentation comment that starts with {@code /**}. */
  JAVADOC,

  /** A Markdown documentation comment made of one or more consecutive lines that start with {@code ///}. */
  MARKDOWN_DOC;

  /**
   * Tells whether this kind is a documentation comment.
   *
   * @return {@code true} for {@link #JAVADOC} and {@link #MARKDOWN_DOC}
   */
  public boolean doc() {
    return this == JAVADOC || this == MARKDOWN_DOC;
  }
}
