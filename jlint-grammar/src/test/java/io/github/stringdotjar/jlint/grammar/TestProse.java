/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import io.github.stringdotjar.jlint.api.CommentScanner;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.ProseText;
import io.github.stringdotjar.jlint.api.SourceComment;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A small stand-in for the real prose extractor, good enough to feed the grammar rules in tests.
 *
 * <p>It removes comment delimiters, inline tags in braces and simple HTML tags, joins the lines of a paragraph with
 * single spaces and keeps an exact map back to the source.
 */
final class TestProse {

  private static final Map<ProseText.Builder, Integer> LAST = new IdentityHashMap<>();

  private TestProse() {}

  static List<Prose> of(String source) {
    List<Prose> out = new ArrayList<>();
    for (SourceComment comment : CommentScanner.scan(source)) {
      switch (comment.kind()) {
        case LINE -> {
          int from = comment.start() + 2;
          int to = comment.end();
          while (from < to && source.charAt(from) == ' ') {
            from++;
          }
          ProseText.Builder builder = ProseText.builder(ProseKind.LINE_COMMENT);
          append(builder, source, from, trimEnd(source, from, to));
          add(out, builder);
        }
        case BLOCK -> {
          ProseText.Builder builder = ProseText.builder(ProseKind.BLOCK_COMMENT);
          for (int[] line : lines(source, comment.start() + 2, comment.end() - 2, "")) {
            join(builder, source, line);
          }
          add(out, builder);
        }
        case JAVADOC -> doc(out, source, comment.start() + 3, comment.end() - 2, "");
        case MARKDOWN_DOC -> doc(out, source, comment.start(), comment.end(), "///");
      }
    }
    return out;
  }

  private static void doc(List<Prose> out, String source, int from, int to, String prefix) {
    List<int[]> lines = lines(source, from, to, prefix);
    ProseText.@Nullable Builder current = null;
    boolean first = true;
    for (int[] line : lines) {
      boolean blank = line[0] >= line[1];
      boolean tag = !blank && source.charAt(line[0]) == '@';
      if (blank || tag) {
        if (current != null) {
          add(out, current);
          current = null;
        }
      }
      if (blank) {
        continue;
      }
      if (current == null) {
        if (tag) {
          int end = line[0] + 1;
          while (end < line[1] && !Character.isWhitespace(source.charAt(end))) {
            end++;
          }
          String name = source.substring(line[0] + 1, end);
          int start = skipBlanks(source, end, line[1]);
          if (name.equals("param") || name.equals("throws") || name.equals("exception")) {
            while (start < line[1] && !Character.isWhitespace(source.charAt(start))) {
              start++;
            }
            start = skipBlanks(source, start, line[1]);
          }
          current = ProseText.builder(ProseKind.TAG_DESCRIPTION).tag(name);
          line = new int[] {start, line[1]};
        } else {
          current = ProseText.builder(first ? ProseKind.JAVADOC_SUMMARY : ProseKind.JAVADOC_BODY);
          first = false;
        }
      }
      join(current, source, line);
    }
    if (current != null) {
      add(out, current);
    }
  }

  private static List<int[]> lines(String source, int from, int to, String prefix) {
    List<int[]> lines = new ArrayList<>();
    int start = from;
    while (start <= to) {
      int end = source.indexOf('\n', start);
      if (end < 0 || end > to) {
        end = to;
      }
      int a = start;
      while (a < end && (source.charAt(a) == ' ' || source.charAt(a) == '\t')) {
        a++;
      }
      if (!prefix.isEmpty() && source.startsWith(prefix, a)) {
        a += prefix.length();
      } else {
        while (a < end && source.charAt(a) == '*') {
          a++;
        }
      }
      if (a < end && source.charAt(a) == ' ') {
        a++;
      }
      lines.add(new int[] {a, trimEnd(source, a, end)});
      start = end + 1;
    }
    return lines;
  }

  private static int trimEnd(String source, int from, int to) {
    int end = to;
    while (end > from && Character.isWhitespace(source.charAt(end - 1))) {
      end--;
    }
    return end;
  }

  private static int skipBlanks(String source, int from, int to) {
    int i = from;
    while (i < to && Character.isWhitespace(source.charAt(i))) {
      i++;
    }
    return i;
  }

  private static void join(ProseText.Builder builder, String source, int[] line) {
    if (line[0] >= line[1]) {
      return;
    }
    if (builder.length() > 0) {
      builder.append(' ', LAST.get(builder), line[0]);
      LAST.put(builder, line[0]);
    }
    append(builder, source, line[0], line[1]);
  }

  private static void append(ProseText.Builder builder, String source, int from, int to) {
    int i = from;
    while (i < to) {
      char c = source.charAt(i);
      if (source.startsWith("<code>", i) || source.startsWith("<pre>", i)) {
        int close = Math.max(source.indexOf("</code>", i), source.indexOf("</pre>", i));
        i = close < 0 || close >= to ? to : source.indexOf('>', close) + 1;
      } else if (c == '{' && i + 1 < to && source.charAt(i + 1) == '@') {
        int close = source.indexOf('}', i);
        i = close < 0 || close >= to ? to : close + 1;
      } else if (c == '<' && source.indexOf('>', i) > 0 && source.indexOf('>', i) < to
          && (i + 1 < to && (Character.isLetter(source.charAt(i + 1)) || source.charAt(i + 1) == '/'))) {
        i = source.indexOf('>', i) + 1;
      } else {
        builder.append(c, i, i + 1);
        LAST.put(builder, i + 1);
        i++;
      }
    }
  }

  private static void add(List<Prose> out, ProseText.Builder builder) {
    ProseText prose = builder.build();
    if (!prose.text().isBlank()) {
      out.add(prose);
    }
  }
}
