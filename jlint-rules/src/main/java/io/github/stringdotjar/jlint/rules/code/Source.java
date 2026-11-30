/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

/**
 * Small helpers for reading raw source text around syntax tree nodes.
 *
 * <p>The javac tree knows where nodes start and end, but not where the keywords between them are. These helpers
 * walk over whitespace and comments so a rule can find the next real token.
 */
final class Source {

  private Source() {}

  static int skipTrivia(String s, int pos, int limit) {
    int i = pos;
    while (i < limit) {
      char c = s.charAt(i);
      if (Character.isWhitespace(c)) {
        i++;
      } else if (c == '/' && i + 1 < limit && s.charAt(i + 1) == '/') {
        while (i < limit && s.charAt(i) != '\n') {
          i++;
        }
      } else if (c == '/' && i + 1 < limit && s.charAt(i + 1) == '*') {
        int close = s.indexOf("*/", i + 2);
        i = close < 0 || close + 2 > limit ? limit : close + 2;
      } else {
        break;
      }
    }
    return i;
  }

  static int identEnd(String s, int pos, int limit) {
    int i = pos;
    if (i < limit && Character.isJavaIdentifierStart(s.charAt(i))) {
      i++;
      while (i < limit && Character.isJavaIdentifierPart(s.charAt(i))) {
        i++;
      }
    }
    return i;
  }

  static int findIdentifier(String s, int from, int limit, String name) {
    int i = from;
    while (i < limit) {
      i = skipTrivia(s, i, limit);
      if (i >= limit) {
        break;
      }
      int end = identEnd(s, i, limit);
      if (end == i) {
        i++;
      } else {
        if (end - i == name.length() && s.startsWith(name, i)) {
          return i;
        }
        i = end;
      }
    }
    return -1;
  }

  static int matchParen(String s, int open, int limit) {
    int depth = 0;
    int i = open;
    while (i < limit) {
      char c = s.charAt(i);
      if (c == '(') {
        depth++;
        i++;
      } else if (c == ')') {
        depth--;
        i++;
        if (depth == 0) {
          return i;
        }
      } else if (c == '"') {
        i = skipString(s, i, limit);
      } else if (c == '\'') {
        i = skipChar(s, i, limit);
      } else if (c == '/' && i + 1 < limit && (s.charAt(i + 1) == '/' || s.charAt(i + 1) == '*')) {
        i = skipTrivia(s, i, limit);
      } else {
        i++;
      }
    }
    return limit;
  }

  static int skipString(String s, int quote, int limit) {
    if (s.startsWith("\"\"\"", quote)) {
      int i = quote + 3;
      while (i < limit) {
        if (s.charAt(i) == '\\') {
          i += 2;
        } else if (s.startsWith("\"\"\"", i)) {
          return i + 3;
        } else {
          i++;
        }
      }
      return limit;
    }
    int i = quote + 1;
    while (i < limit) {
      char c = s.charAt(i);
      if (c == '\\') {
        i += 2;
      } else if (c == '"' || c == '\n') {
        return i + 1;
      } else {
        i++;
      }
    }
    return limit;
  }

  static int skipChar(String s, int quote, int limit) {
    int i = quote + 1;
    while (i < limit) {
      char c = s.charAt(i);
      if (c == '\\') {
        i += 2;
      } else if (c == '\'' || c == '\n') {
        return i + 1;
      } else {
        i++;
      }
    }
    return limit;
  }

  static int lineStart(String s, int offset) {
    int i = Math.min(offset, s.length());
    while (i > 0 && s.charAt(i - 1) != '\n') {
      i--;
    }
    return i;
  }

  static String indent(String s, int offset) {
    int start = lineStart(s, offset);
    int end = start;
    while (end < s.length() && (s.charAt(end) == ' ' || s.charAt(end) == '\t')) {
      end++;
    }
    return s.substring(start, end);
  }

  static boolean endsWithWord(String s, int end, String word) {
    int start = end - word.length();
    return start >= 0 && s.startsWith(word, start)
        && (start == 0 || !Character.isJavaIdentifierPart(s.charAt(start - 1)));
  }
}
