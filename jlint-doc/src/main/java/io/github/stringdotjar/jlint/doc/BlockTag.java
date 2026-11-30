/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import org.jspecify.annotations.Nullable;

/**
 * A block tag such as {@code @param name text} or {@code @return text}.
 *
 * <p>The tag name, the optional argument and the description each have their own source range, so a rule can point
 * at just the part it cares about. Tags with an argument are {@code @param}, {@code @throws}, {@code @exception},
 * {@code @provides}, {@code @uses}, {@code @serialField} and {@code @see}; for {@code @see} the argument is the
 * reference, a quoted string or an anchor. Every other tag, including unknown ones, has no argument and keeps all of
 * its text as the description.
 *
 * @param name the tag name without the at sign
 * @param argument the argument text, or {@code null} when the tag has none
 * @param span the source range of the whole tag from the at sign to the end of its last line of text
 * @param nameSpan the source range of the name, without the at sign
 * @param argumentSpan the source range of the argument, or {@code null} when the tag has none
 * @param description the source range of the description; empty when the tag has no description
 */
public record BlockTag(
    String name, @Nullable String argument, Span span, Span nameSpan, @Nullable Span argumentSpan, Span description) {}
