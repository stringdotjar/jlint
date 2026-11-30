/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import org.jspecify.annotations.Nullable;

/**
 * A reference to a Java element found in a documentation comment.
 *
 * <p>Both comment styles produce the same record: {@code {@link java.util.List}}, {@code @see Foo#bar(int)} and the
 * Markdown form {@code [java.util.List]} all become a {@code LinkRef}. Rules such as "prefer short links" or "links
 * must resolve" read {@link #target()} and use {@link #span()} to point at exactly the reference text.
 *
 * <p>The accessors split the target into its parts. For {@code java.base/java.util.Map.Entry#getKey()} the type is
 * {@code java.util.Map.Entry}, the member is {@code getKey()} and the simple name is {@code getKey}.
 *
 * @param kind the syntax the link was written in
 * @param target the reference text exactly as written, such as {@code Foo#bar(int)}
 * @param span the source range of {@code target}
 * @param label the visible label, or {@code null} when the link has none
 * @param labelSpan the source range of {@code label}, or {@code null} when the link has none
 */
public record LinkRef(LinkKind kind, String target, Span span, @Nullable String label, @Nullable Span labelSpan) {

  /**
   * Returns the type part of the target, without any module prefix.
   *
   * @return the text before {@code #} (the whole target when it has no member); empty for a bare {@code #member}
   */
  public String type() {
    String t = target;
    int slash = t.indexOf('/');
    if (slash >= 0) {
      t = t.substring(slash + 1);
    }
    int hash = t.indexOf('#');
    return hash < 0 ? t : t.substring(0, hash);
  }

  /**
   * Returns the member part of the target.
   *
   * @return the text after {@code #}, including any parameter list, or {@code null} when the target has no member
   */
  public @Nullable String member() {
    int hash = target.indexOf('#');
    return hash < 0 ? null : target.substring(hash + 1);
  }

  /**
   * Returns the short name a reader would see for a label-less link.
   *
   * @return the member name without parameters when there is a member, otherwise the last segment of the type
   */
  public String simpleName() {
    String m = member();
    if (m != null && !m.isEmpty()) {
      int paren = m.indexOf('(');
      return paren < 0 ? m : m.substring(0, paren);
    }
    String t = type();
    int dot = t.lastIndexOf('.');
    return dot < 0 ? t : t.substring(dot + 1);
  }

  /**
   * Tells whether the type is written with its package.
   *
   * <p>A type is fully qualified when it has a dot and starts with a lower-case letter, like
   * {@code java.util.List}. A nested type such as {@code Map.Entry} and a bare member such as {@code #size()} are
   * not qualified.
   *
   * @return {@code true} when the type includes a package name
   */
  public boolean qualified() {
    String t = type();
    return !t.isEmpty() && t.indexOf('.') >= 0 && Character.isLowerCase(t.charAt(0));
  }
}
