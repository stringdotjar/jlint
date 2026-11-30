/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

/**
 * The syntax a {@link LinkRef} was written in.
 */
public enum LinkKind {

  /** A classic inline link, {@code {@link Target label}}. */
  INLINE_LINK,

  /** A classic inline link in plain font, {@code {@linkplain Target label}}. */
  INLINE_LINKPLAIN,

  /** The reference of a {@code @see} block tag. */
  SEE,

  /** A Markdown reference link such as {@code [Target]} or {@code [label][Target]}. */
  MARKDOWN
}
