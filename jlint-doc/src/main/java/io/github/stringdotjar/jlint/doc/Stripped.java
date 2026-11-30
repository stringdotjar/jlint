/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import java.util.Arrays;

/**
 * Comment text with its syntax removed and an exact offset for every remaining character.
 *
 * <p>Every character of {@link #text()} is one character of the source, so the map is a plain array of source
 * offsets. Line breaks are kept as a single {@code '\n'} that maps to the first character of the original break.
 */
final class Stripped {

  private final int base;
  private final int[] map;
  private final String text;

  private Stripped(String text, int[] map, int base) {
    this.text = text;
    this.map = map;
    this.base = base;
  }

  static Stripped classic(String raw, int base, int prefix) {
    Builder out = new Builder();
    int contentEnd = raw.length();
    if (raw.length() >= prefix + 2 && raw.endsWith("*/")) {
      contentEnd = raw.length() - 2;
    }
    int ls = 0;
    boolean first = true;
    while (true) {
      int le = lineEnd(raw, ls);
      int limit = Math.min(le, contentEnd);
      int from;
      if (first) {
        from = prefix;
        while (from < limit && raw.charAt(from) == '*') {
          from++;
        }
      } else {
        from = ls;
        while (from < limit && blank(raw.charAt(from))) {
          from++;
        }
        if (from >= limit) {
          from = limit;
        } else if (raw.charAt(from) == '*') {
          while (from < limit && raw.charAt(from) == '*') {
            from++;
          }
        } else {
          from = ls;
        }
      }
      from = Math.min(from, limit);
      for (int k = from; k < limit; k++) {
        out.add(raw.charAt(k), base + k);
      }
      if (le >= contentEnd) {
        break;
      }
      out.add('\n', base + le);
      ls = skipBreak(raw, le);
      first = false;
    }
    return out.build(base);
  }

  static Stripped markdown(String raw, int base) {
    int count = 0;
    int[] froms = new int[8];
    int[] tos = new int[8];
    int ls = 0;
    while (true) {
      int le = lineEnd(raw, ls);
      int j = ls;
      while (j < le && blank(raw.charAt(j))) {
        j++;
      }
      if (count == froms.length) {
        froms = Arrays.copyOf(froms, count * 2);
        tos = Arrays.copyOf(tos, count * 2);
      }
      froms[count] = Math.min(j + 3, le);
      tos[count] = le;
      count++;
      if (le >= raw.length()) {
        break;
      }
      ls = skipBreak(raw, le);
    }
    int common = Integer.MAX_VALUE;
    for (int k = 0; k < count; k++) {
      int j = froms[k];
      while (j < tos[k] && blank(raw.charAt(j))) {
        j++;
      }
      if (j < tos[k]) {
        common = Math.min(common, j - froms[k]);
      }
    }
    if (common == Integer.MAX_VALUE) {
      common = 0;
    }
    Builder out = new Builder();
    for (int k = 0; k < count; k++) {
      int from = froms[k];
      int skip = 0;
      while (skip < common && from + skip < tos[k] && blank(raw.charAt(from + skip))) {
        skip++;
      }
      for (int p = from + skip; p < tos[k]; p++) {
        out.add(raw.charAt(p), base + p);
      }
      if (k + 1 < count) {
        out.add('\n', base + tos[k]);
      }
    }
    return out.build(base);
  }

  String text() {
    return text;
  }

  int length() {
    return text.length();
  }

  int start(int i) {
    if (i < text.length()) {
      return map[i];
    }
    return text.isEmpty() ? base : map[text.length() - 1] + 1;
  }

  int end(int i) {
    return map[i] + 1;
  }

  int bodyIndex(int sourceOffset) {
    int lo = 0;
    int hi = text.length();
    while (lo < hi) {
      int mid = (lo + hi) >>> 1;
      if (map[mid] < sourceOffset) {
        lo = mid + 1;
      } else {
        hi = mid;
      }
    }
    return lo;
  }

  private static boolean blank(char c) {
    return c == ' ' || c == '\t' || c == '\f';
  }

  private static int lineEnd(String s, int from) {
    int i = from;
    while (i < s.length() && s.charAt(i) != '\n' && s.charAt(i) != '\r') {
      i++;
    }
    return i;
  }

  private static int skipBreak(String s, int at) {
    if (s.charAt(at) == '\r' && at + 1 < s.length() && s.charAt(at + 1) == '\n') {
      return at + 2;
    }
    return at + 1;
  }

  static final class Builder {

    private final StringBuilder text = new StringBuilder();
    private int[] map = new int[64];

    void add(char c, int offset) {
      if (text.length() == map.length) {
        map = Arrays.copyOf(map, map.length * 2);
      }
      map[text.length()] = offset;
      text.append(c);
    }

    int length() {
      return text.length();
    }

    Stripped build(int base) {
      return new Stripped(text.toString(), Arrays.copyOf(map, text.length()), base);
    }
  }
}
