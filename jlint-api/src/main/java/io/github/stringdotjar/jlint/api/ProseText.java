/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.Arrays;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The standard immutable implementation of {@link Prose}.
 *
 * <p>Each character of the text remembers the source range it came from. Most characters map to exactly one source
 * character, but some map to several (an HTML entity such as {@code &amp;} becomes one {@code &}) and
 * synthetic characters, such as the space that replaces a line break and comment prefix, map to an empty range.
 *
 * <p>Example, building the prose of the comment {@code // Hello world} that starts at offset 10:
 *
 * <pre>{@code
 * Prose prose = ProseText.builder(ProseKind.LINE_COMMENT)
 *     .append("Hello world", 13)
 *     .build();
 * }</pre>
 */
public final class ProseText implements Prose {

  private final ProseKind kind;
  private final String text;
  private final @Nullable String tag;
  private final int[] starts;
  private final int[] ends;

  private ProseText(ProseKind kind, String text, @Nullable String tag, int[] starts, int[] ends) {
    this.kind = kind;
    this.text = text;
    this.tag = tag;
    this.starts = starts;
    this.ends = ends;
  }

  /**
   * Starts building prose.
   *
   * @param kind where the prose comes from
   * @return a new builder
   */
  public static Builder builder(ProseKind kind) {
    return new Builder(kind);
  }

  /**
   * Creates prose whose text was copied unchanged from one contiguous stretch of source.
   *
   * @param kind where the prose comes from
   * @param text the text
   * @param sourceStart the source offset of the first character of {@code text}
   * @return the new prose
   */
  public static ProseText of(ProseKind kind, String text, int sourceStart) {
    return builder(kind).append(text, sourceStart).build();
  }

  @Override
  public ProseKind kind() {
    return kind;
  }

  @Override
  public String text() {
    return text;
  }

  @Override
  public @Nullable String tag() {
    return tag;
  }

  @Override
  public int sourceStart(int index) {
    Objects.checkIndex(index, text.length() + 1);
    return index == text.length() ? ends[text.length()] : starts[index];
  }

  @Override
  public int sourceEnd(int index) {
    Objects.checkIndex(index, text.length() + 1);
    return index == 0 ? starts[0] : ends[index];
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof ProseText that && kind == that.kind && text.equals(that.text)
        && Objects.equals(tag, that.tag) && Arrays.equals(starts, that.starts) && Arrays.equals(ends, that.ends);
  }

  @Override
  public int hashCode() {
    return Objects.hash(kind, text, tag, Arrays.hashCode(starts));
  }

  @Override
  public String toString() {
    return "ProseText[" + kind + " \"" + text + "\"]";
  }

  /**
   * Builds {@link ProseText} one piece at a time while recording source offsets.
   *
   * <p>A builder is not thread-safe and is meant to be used once.
   */
  public static final class Builder {

    private final ProseKind kind;
    private final StringBuilder text = new StringBuilder();
    private @Nullable String tag;
    private int[] starts = new int[32];
    private int[] ends = new int[32];
    private int lastEnd = -1;

    private Builder(ProseKind kind) {
      this.kind = Objects.requireNonNull(kind, "kind");
    }

    /**
     * Appends text copied unchanged from a contiguous stretch of source.
     *
     * @param chars the text
     * @param sourceStart the source offset of the first character of {@code chars}
     * @return this builder
     * @throws IllegalArgumentException if {@code sourceStart} is negative
     */
    public Builder append(CharSequence chars, int sourceStart) {
      for (int i = 0; i < chars.length(); i++) {
        append(chars.charAt(i), sourceStart + i, sourceStart + i + 1);
      }
      return this;
    }

    /**
     * Appends one character that stands for a range of source.
     *
     * <p>Use an empty range ({@code sourceStart == sourceEnd}) for synthetic characters that have no source of their
     * own, such as a space that replaces a line break.
     *
     * @param c the character
     * @param sourceStart the offset of the first source character it stands for
     * @param sourceEnd the offset just after the last source character it stands for
     * @return this builder
     * @throws IllegalArgumentException if the range is invalid or starts before the end of the previous character
     */
    public Builder append(char c, int sourceStart, int sourceEnd) {
      if (sourceStart < 0 || sourceEnd < sourceStart) {
        throw new IllegalArgumentException("Invalid source range [" + sourceStart + ", " + sourceEnd + ").");
      }
      if (sourceStart < lastEnd) {
        throw new IllegalArgumentException(
            "Source range [" + sourceStart + ", " + sourceEnd + ") goes backwards past offset " + lastEnd + ".");
      }
      int index = text.length();
      if (index + 2 > starts.length) {
        starts = Arrays.copyOf(starts, starts.length * 2);
        ends = Arrays.copyOf(ends, ends.length * 2);
      }
      starts[index] = sourceStart;
      ends[index + 1] = sourceEnd;
      if (index == 0) {
        ends[0] = sourceStart;
      }
      text.append(c);
      lastEnd = sourceEnd;
      return this;
    }

    /**
     * Returns the number of characters appended so far.
     *
     * @return the current text length
     */
    public int length() {
      return text.length();
    }

    /**
     * Creates the prose.
     *
     * <p>Empty prose is allowed; both of its mapping methods then return {@code 0}.
     *
     * @return the new prose
     */
    public ProseText build() {
      int length = text.length();
      int[] finalStarts = Arrays.copyOf(starts, length + 1);
      int[] finalEnds = Arrays.copyOf(ends, length + 1);
      if (length == 0) {
        finalStarts[0] = 0;
        finalEnds[0] = 0;
      } else {
        finalStarts[length] = finalEnds[length];
      }
      return new ProseText(kind, text.toString(), tag, finalStarts, finalEnds);
    }

    /**
     * Sets the block tag the prose describes.
     *
     * @param name the tag name without the at sign, such as {@code "param"}, or {@code null}
     * @return this builder
     */
    public Builder tag(@Nullable String name) {
      this.tag = name;
      return this;
    }

  }
}
