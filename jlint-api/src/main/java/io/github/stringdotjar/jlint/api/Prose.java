/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import org.jspecify.annotations.Nullable;

/**
 * Natural-language text extracted from a comment, with a map back to the source.
 *
 * <p>Prose is what grammar and wording rules read. It is the comment text with the comment syntax removed: no
 * {@code //} or {@code *} prefixes, no HTML or Markdown markup, no inline tags such as {@code {@code ...}} or
 * {@code {@link ...}}, and no code blocks. How removed parts are represented is up to the producer; a producer may
 * drop them or put a neutral placeholder word in their place so that the surrounding sentence still reads naturally.
 * Line breaks inside a paragraph are turned into single spaces.
 *
 * <p>Because the text no longer matches the source character for character, every index into {@link #text()} can
 * be mapped back to a source offset with {@link #sourceStart(int)} and {@link #sourceEnd(int)}. Use
 * {@code sourceStart(i)} for the start of a range and {@code sourceEnd(j)} for its exclusive end:
 *
 * <pre>{@code
 * int at = prose.text().indexOf("teh");
 * context.report("Misspelled word.", prose.sourceStart(at), prose.sourceEnd(at + 3));
 * }</pre>
 *
 * <p>Implementations must be immutable. {@link ProseText} is the standard implementation.
 */
public interface Prose {

  /**
   * Returns where this prose comes from.
   *
   * @return the kind
   */
  ProseKind kind();

  /**
   * Returns the plain text.
   *
   * @return the text with comment syntax, markup and code removed
   */
  String text();

  /**
   * Returns the block tag this prose describes, for {@link ProseKind#TAG_DESCRIPTION} prose.
   *
   * @return the tag name without the at sign, such as {@code "param"}, or {@code null} for other kinds
   */
  @Nullable String tag();

  /**
   * Maps the start of a text index to a source offset.
   *
   * @param index an index into {@link #text()} from {@code 0} to its length, inclusive
   * @return the source offset of the character at {@code index}, or the offset just after the last character when
   *     {@code index} equals the text length
   * @throws IndexOutOfBoundsException if {@code index} is outside the text
   */
  int sourceStart(int index);

  /**
   * Maps the exclusive end of a text range to a source offset.
   *
   * @param index an index into {@link #text()} from {@code 0} to its length, inclusive
   * @return the source offset just after the character at {@code index - 1}, or the offset of the first character
   *     when {@code index} is {@code 0}
   * @throws IndexOutOfBoundsException if {@code index} is outside the text
   */
  int sourceEnd(int index);
}
