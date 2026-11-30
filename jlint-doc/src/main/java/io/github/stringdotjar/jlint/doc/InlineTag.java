/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

/**
 * An inline tag such as {@code {@code x}} or {@code {@link Foo}}.
 *
 * <p>Inline tags are found in the description and in block tag descriptions, in classic and in Markdown comments
 * alike. Braces nest, so {@code {@code a { b } c}} is a single tag.
 *
 * @param name the tag name without the at sign, such as {@code "code"}
 * @param span the source range of the whole tag, braces included
 * @param content the source range of the text after the name and its following whitespace, braces excluded
 */
public record InlineTag(String name, Span span, Span content) {}
