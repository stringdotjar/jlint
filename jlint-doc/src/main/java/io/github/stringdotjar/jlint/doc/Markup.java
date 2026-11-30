/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import java.util.Locale;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Small text-scanning helpers shared by the comment scanner and the style converters.
 *
 * <p>Every method takes the text and an index and returns an index (or {@code -1}), so callers never allocate
 * intermediate substrings just to look ahead.
 */
final class Markup {

  private static final Pattern REF = Pattern.compile(
      "(?:[\\w$.]+/)?(?:[A-Za-z_$][\\w$]*(?:\\.[A-Za-z_$][\\w$]*)*)?"
          + "(?:#[A-Za-z_$][\\w$]*(?:\\([^()\\[\\]]*\\))?)?");

  private Markup() {}

  static int braceEnd(String s, int i) {
    int depth = 0;
    for (int p = i; p < s.length(); p++) {
      char c = s.charAt(p);
      if (c == '{') {
        depth++;
      } else if (c == '}' && --depth == 0) {
        return p + 1;
      }
    }
    return -1;
  }

  static boolean blankLineAt(String s, int p) {
    int k = p;
    while (k < s.length() && (s.charAt(k) == ' ' || s.charAt(k) == '\t')) {
      k++;
    }
    return k >= s.length() || s.charAt(k) == '\n';
  }

  static int run(String s, int i, char c) {
    int k = 0;
    while (i + k < s.length() && s.charAt(i + k) == c) {
      k++;
    }
    return k;
  }

  static int codeClose(String s, int i, int k) {
    int p = i + k;
    while (p < s.length()) {
      char c = s.charAt(p);
      if (c == '\n' && blankLineAt(s, p + 1)) {
        return -1;
      }
      if (c == '`') {
        int q = run(s, p, '`');
        if (q == k) {
          return p;
        }
        p += q;
      } else {
        p++;
      }
    }
    return -1;
  }

  static int closeBracket(String s, int i) {
    return closeDelimiter(s, i, '[', ']');
  }

  static int closeParen(String s, int i) {
    return closeDelimiter(s, i, '(', ')');
  }

  private static int closeDelimiter(String s, int i, char open, char close) {
    int depth = 1;
    int p = i + 1;
    while (p < s.length()) {
      char c = s.charAt(p);
      if (c == '\\') {
        p += 2;
        continue;
      }
      if (c == open) {
        depth++;
      } else if (c == close && --depth == 0) {
        return p;
      } else if (c == '\n' && blankLineAt(s, p + 1)) {
        return -1;
      }
      p++;
    }
    return -1;
  }

  /**
   * Finds the end of an emphasis span that opens at {@code i}.
   *
   * @param s the text
   * @param i the index of the first emphasis character
   * @return {@code {runLength, closerIndex}}, or {@code null} when the characters at {@code i} do not open emphasis
   */
  static int @Nullable [] emphasis(String s, int i) {
    char c = s.charAt(i);
    int k = run(s, i, c);
    boolean allowed = c == '~' ? k == 2 : k <= 3;
    int n = s.length();
    if (!allowed || i + k >= n || Character.isWhitespace(s.charAt(i + k))) {
      return null;
    }
    if (c == '_' && i > 0 && Character.isLetterOrDigit(s.charAt(i - 1))) {
      return null;
    }
    int p = i + k;
    while (p < n) {
      char ch = s.charAt(p);
      if (ch == '\n' && blankLineAt(s, p + 1)) {
        return null;
      }
      if (ch == '`') {
        int q = run(s, p, '`');
        int close = codeClose(s, p, q);
        p = close < 0 ? p + q : close + q;
      } else if (ch == '\\') {
        p += 2;
      } else if (ch == c) {
        int m = run(s, p, c);
        boolean wordEnd = c != '_' || p + m >= n || !Character.isLetterOrDigit(s.charAt(p + m));
        if (m == k && p > i + k && !Character.isWhitespace(s.charAt(p - 1)) && wordEnd) {
          return new int[] {k, p};
        }
        p += m;
      } else {
        p++;
      }
    }
    return null;
  }

  static boolean looksLikeRef(String ref, boolean strict) {
    String r = ref.strip();
    if (r.isEmpty() || r.endsWith("/") || !REF.matcher(r).matches()) {
      return false;
    }
    if (!strict) {
      return true;
    }
    return r.indexOf('#') >= 0 || r.indexOf('.') >= 0 || Character.isUpperCase(r.charAt(0));
  }

  static int refEnd(String s, int from, int limit) {
    int depth = 0;
    int p = from;
    while (p < limit) {
      char c = s.charAt(p);
      if (c == '(') {
        depth++;
      } else if (c == ')') {
        depth--;
      } else if (Character.isWhitespace(c) && depth <= 0) {
        break;
      }
      p++;
    }
    return p;
  }

  static int[] simpleName(String t, int a, int b) {
    String r = t.substring(a, b);
    int start = r.lastIndexOf('/') + 1;
    int hash = r.indexOf('#', start);
    if (hash >= 0) {
      int ms = hash + 1;
      int me = r.indexOf('(', ms);
      if (me < 0) {
        me = r.length();
      }
      if (me > ms) {
        return new int[] {a + ms, a + me};
      }
    }
    int te = hash >= 0 ? hash : r.length();
    int ts = start;
    int dot = te > 0 ? r.lastIndexOf('.', te - 1) : -1;
    if (dot >= ts) {
      ts = dot + 1;
    }
    return te > ts ? new int[] {a + ts, a + te} : new int[] {a, b};
  }

  /**
   * Parses an HTML tag that starts at {@code i}.
   *
   * @param s the text
   * @param i the index of the opening angle bracket
   * @return {@code {nameStart, nameEnd, endExclusive, closing}} or {@code null} when it is not a tag
   */
  static int @Nullable [] tag(String s, int i) {
    int n = s.length();
    int p = i + 1;
    boolean closing = false;
    if (p < n && s.charAt(p) == '/') {
      closing = true;
      p++;
    }
    if (p >= n || !isLetter(s.charAt(p))) {
      return null;
    }
    int ns = p;
    while (p < n && (isLetter(s.charAt(p)) || Character.isDigit(s.charAt(p)))) {
      p++;
    }
    if (p >= n) {
      return null;
    }
    char after = s.charAt(p);
    if (after != '>' && after != '/' && !Character.isWhitespace(after)) {
      return null;
    }
    int ne = p;
    char quote = 0;
    while (p < n) {
      char c = s.charAt(p);
      if (quote != 0) {
        if (c == quote) {
          quote = 0;
        }
      } else if (c == '"' || c == '\'') {
        quote = c;
      } else if (c == '>') {
        return new int[] {ns, ne, p + 1, closing ? 1 : 0};
      }
      p++;
    }
    return null;
  }

  static int indexOfIgnoreCase(String s, String needle, int from) {
    for (int p = Math.max(from, 0); p + needle.length() <= s.length(); p++) {
      if (s.regionMatches(true, p, needle, 0, needle.length())) {
        return p;
      }
    }
    return -1;
  }

  static String lower(String s) {
    return s.toLowerCase(Locale.ROOT);
  }

  static char decodeEntity(String name) {
    switch (name) {
      case "lt":
        return '<';
      case "gt":
        return '>';
      case "amp":
        return '&';
      case "quot":
        return '"';
      case "apos":
        return '\'';
      case "nbsp":
        return ' ';
      default:
        break;
    }
    if (name.length() > 1 && name.charAt(0) == '#') {
      try {
        boolean hex = name.charAt(1) == 'x' || name.charAt(1) == 'X';
        int cp = hex ? Integer.parseInt(name.substring(2), 16) : Integer.parseInt(name.substring(1));
        return cp > 0 && cp < 0xD800 ? (char) cp : 0;
      } catch (NumberFormatException e) {
        return 0;
      }
    }
    return 0;
  }

  static boolean isLetter(char c) {
    return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
  }

  static boolean isPunct(char c) {
    return c > ' ' && c < 127 && !Character.isLetterOrDigit(c);
  }

  static boolean isNameChar(char c) {
    return Character.isLetterOrDigit(c) || c == '.' || c == '-' || c == ':' || c == '_';
  }
}
