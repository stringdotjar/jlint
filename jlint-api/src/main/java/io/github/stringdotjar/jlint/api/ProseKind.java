/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

/**
 * Where a piece of {@link Prose} comes from.
 *
 * <p>Grammar rules often treat these differently: a Javadoc summary must be a full sentence, while a line comment may
 * be a short note.
 */
public enum ProseKind {

  /** The first sentence of a documentation comment. */
  JAVADOC_SUMMARY,

  /** The rest of the main description of a documentation comment, after the summary sentence. */
  JAVADOC_BODY,

  /** The description part of a block tag such as {@code @param} or {@code @return}. */
  TAG_DESCRIPTION,

  /** The text of a {@code //} comment. */
  LINE_COMMENT,

  /** The text of a block comment that is not a documentation comment. */
  BLOCK_COMMENT
}
