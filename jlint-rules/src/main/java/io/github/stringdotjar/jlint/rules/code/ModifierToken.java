/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

/**
 * One modifier or annotation found in the source text of a declaration.
 *
 * @param text the exact source text, for example {@code public} or {@code @Override}
 * @param start the zero-based offset of the first character
 * @param end the offset just after the last character
 * @param annotation whether this token is an annotation rather than a keyword modifier
 */
record ModifierToken(String text, int start, int end, boolean annotation) {

  String name() {
    if (!annotation) {
      return text;
    }
    int paren = text.indexOf('(');
    return (paren < 0 ? text : text.substring(0, paren)).strip();
  }
}
