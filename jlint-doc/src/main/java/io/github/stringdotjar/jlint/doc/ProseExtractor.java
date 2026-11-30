/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import io.github.stringdotjar.jlint.api.CommentKind;
import io.github.stringdotjar.jlint.api.CommentScanner;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.ProseText;
import io.github.stringdotjar.jlint.api.SourceComment;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Turns every comment of a file into {@link Prose} for grammar and wording rules.
 *
 * <p>Documentation comments (classic and Markdown) are read with {@link DocComment#prose()}: the summary sentence,
 * the rest of the description and each tag description become separate prose. Ordinary {@code //} and block comments
 * become one prose each. Think of this class as a sieve: whatever is not natural language is kept out, and the
 * natural language that remains still knows exactly where it came from.
 *
 * <p>Rules for ordinary comments:
 *
 * <ul>
 *   <li>Consecutive {@code //} comments on adjacent lines are merged into one prose. A comment that follows code on
 *       its own line is never merged.
 *   <li>Comments that are directives for tools are skipped: the text starts with {@code jlint:} (for example
 *       {@code // jlint:ignore line-length}), {@code noinspection}, {@code @formatter:}, {@code CHECKSTYLE:},
 *       {@code NOPMD}, {@code NOSONAR} or {@code spotless:}. Such a line also ends a merged group.
 *   <li>Legal notices are skipped: a block comment or a group of {@code //} comments whose text starts with
 *       {@code Copyright}, {@code Licensed}, {@code SPDX-} or {@code (c)} (ignoring letter case) is a license
 *       header, not documentation, and names and legal wording in it would only produce false alarms.
 *   <li>Commented-out code is skipped by a heuristic. A line looks like code when it ends with a semicolon or an
 *       opening brace, starts with a closing brace, is an annotation, a control statement such as an {@code if}
 *       with a parenthesized condition, a declaration that starts with a modifier and contains a parenthesis or an
 *       equals sign, or a call like {@code foo.bar(1, 2)} with the parenthesis directly after the name. When half or
 *       more of the non-blank lines of a comment look like code the whole comment is skipped; otherwise only the
 *       code-like lines are left out. The heuristic favors keeping real sentences, so unusual code may still be
 *       treated as prose.
 *   <li>Comments with no letters or digits (separator lines) produce nothing.
 * </ul>
 *
 * <p>Usage:
 *
 * <pre>{@code
 * List<SourceComment> comments = CommentScanner.scan(source);
 * List<Prose> prose = ProseExtractor.extract(path, source, comments);
 * }</pre>
 */
public final class ProseExtractor {

  private static final String[] DIRECTIVES =
      {"jlint:", "noinspection", "@formatter:", "CHECKSTYLE:", "NOPMD", "NOSONAR", "spotless:"};

  private static final String[] LEGAL = {"copyright", "licensed", "spdx-", "(c)"};

  private static final Pattern ANNOTATION = Pattern.compile("@[A-Za-z_$][\\w$.]*(?:\\(.*\\))?");
  private static final Pattern CONTROL =
      Pattern.compile("(?:(?:if|for|while|switch|catch|synchronized)\\s*\\(.*|(?:else|try|finally|do)\\s*\\{?)");
  private static final Pattern DECLARATION = Pattern.compile(
      "(?:public|private|protected|static|final|abstract|class|interface|enum|record)\\b.*");
  private static final Pattern CALL = Pattern.compile("[\\w$.]+\\(.*\\)");

  private ProseExtractor() {}

  /**
   * Extracts the prose of all comments in a file.
   *
   * @param file the file the comments come from; used only to identify the source, it is not read
   * @param source the full source text
   * @param comments the comments of {@code source} in source order, as returned by
   *     {@link CommentScanner#scan(CharSequence)}
   * @return the prose in source order; empty when the comments contain no natural language
   */
  public static List<Prose> extract(Path file, String source, List<SourceComment> comments) {
    List<Prose> out = new ArrayList<>();
    int i = 0;
    while (i < comments.size()) {
      SourceComment c = comments.get(i);
      if (c.kind() == CommentKind.LINE) {
        i = lineGroup(source, comments, i, out);
      } else if (c.kind() == CommentKind.BLOCK) {
        block(c, out);
        i++;
      } else {
        out.addAll(DocComment.parse(c, source).prose());
        i++;
      }
    }
    return out;
  }

  /**
   * Tells whether a single comment line looks like commented-out code.
   *
   * @param line one line of comment text with the comment syntax removed
   * @return {@code true} when the line matches the code heuristic described on this class
   */
  public static boolean looksLikeCode(String line) {
    String s = line.strip();
    if (s.isEmpty()) {
      return false;
    }
    char last = s.charAt(s.length() - 1);
    if (last == ';' || last == '{' || s.charAt(0) == '}') {
      return true;
    }
    if (ANNOTATION.matcher(s).matches() || CONTROL.matcher(s).matches()) {
      return true;
    }
    if (DECLARATION.matcher(s).matches() && (s.indexOf('(') >= 0 || s.indexOf('=') >= 0)) {
      return true;
    }
    return CALL.matcher(s).matches();
  }

  private static int lineGroup(String source, List<SourceComment> comments, int first, List<Prose> out) {
    SourceComment head = comments.get(first);
    int last = first;
    if (directive(content(head))) {
      return first + 1;
    }
    List<String> lines = new ArrayList<>();
    List<Integer> starts = new ArrayList<>();
    add(head, lines, starts);
    if (!trailing(source, head)) {
      while (last + 1 < comments.size()) {
        SourceComment next = comments.get(last + 1);
        if (next.kind() != CommentKind.LINE || trailing(source, next) || directive(content(next))
            || !adjacent(source, comments.get(last), next)) {
          break;
        }
        add(next, lines, starts);
        last++;
      }
    }
    if (legal(lines.getFirst())) {
      return last + 1;
    }
    prose(lines, starts, comments.get(last).end(), out);
    return last + 1;
  }

  private static void add(SourceComment c, List<String> lines, List<Integer> starts) {
    starts.add(c.start() + 2);
    lines.add(c.text().substring(2));
  }

  private static void block(SourceComment c, List<Prose> out) {
    Stripped s = Stripped.classic(c.text(), c.start(), 2);
    String text = s.text();
    if (directive(text.strip()) || legal(text)) {
      return;
    }
    String[] lines = text.split("\n", -1);
    boolean[] code = codeLines(lines);
    Stripped.Builder b = new Stripped.Builder();
    int at = 0;
    for (int k = 0; k < lines.length; k++) {
      for (int p = 0; p < lines[k].length() && !code[k]; p++) {
        b.add(lines[k].charAt(p), s.start(at + p));
      }
      at += lines[k].length();
      if (k + 1 < lines.length) {
        b.add('\n', s.start(at));
        at++;
      }
    }
    emit(b.build(c.start()), ProseKind.BLOCK_COMMENT, out);
  }

  private static void prose(List<String> lines, List<Integer> starts, int endOffset, List<Prose> out) {
    String[] raw = lines.toArray(new String[0]);
    boolean[] code = codeLines(raw);
    Stripped.Builder b = new Stripped.Builder();
    for (int k = 0; k < raw.length; k++) {
      int from = 0;
      while (from < raw[k].length() && raw[k].charAt(from) == '/') {
        from++;
      }
      for (int p = from; p < raw[k].length() && !code[k]; p++) {
        b.add(raw[k].charAt(p), starts.get(k) + p);
      }
      if (k + 1 < raw.length) {
        b.add('\n', starts.get(k) + raw[k].length());
      }
    }
    emit(b.build(endOffset), ProseKind.LINE_COMMENT, out);
  }

  private static boolean[] codeLines(String[] lines) {
    boolean[] code = new boolean[lines.length];
    int nonBlank = 0;
    int codeCount = 0;
    for (int k = 0; k < lines.length; k++) {
      if (!lines[k].isBlank()) {
        nonBlank++;
        code[k] = looksLikeCode(lines[k]);
        if (code[k]) {
          codeCount++;
        }
      }
    }
    if (codeCount > 0 && codeCount * 2 >= nonBlank) {
      Arrays.fill(code, true);
    }
    return code;
  }

  private static void emit(Stripped s, ProseKind kind, List<Prose> out) {
    Visible v = Visible.build(s, null, 0, s.length());
    ProseText text = v.slice(kind, null, 0, v.length());
    if (text != null) {
      out.add(text);
    }
  }

  private static String content(SourceComment c) {
    return c.text().substring(2).strip();
  }

  private static boolean directive(String text) {
    String s = text;
    int from = 0;
    while (from < s.length() && s.charAt(from) == '/') {
      from++;
    }
    s = s.substring(from).strip();
    for (String d : DIRECTIVES) {
      if (s.startsWith(d)) {
        return true;
      }
    }
    return false;
  }

  private static boolean legal(String text) {
    int from = 0;
    while (from < text.length() && (text.charAt(from) == '/' || Character.isWhitespace(text.charAt(from)))) {
      from++;
    }
    for (String start : LEGAL) {
      if (text.regionMatches(true, from, start, 0, start.length())) {
        return true;
      }
    }
    return false;
  }

  private static boolean trailing(String source, SourceComment c) {
    for (int i = c.start() - 1; i >= 0; i--) {
      char ch = source.charAt(i);
      if (ch == '\n' || ch == '\r') {
        return false;
      }
      if (ch != ' ' && ch != '\t' && ch != '\f') {
        return true;
      }
    }
    return false;
  }

  private static boolean adjacent(String source, SourceComment prev, SourceComment next) {
    int i = prev.end();
    if (source.startsWith("\r\n", i)) {
      i += 2;
    } else if (i < source.length() && (source.charAt(i) == '\n' || source.charAt(i) == '\r')) {
      i++;
    } else {
      return false;
    }
    while (i < next.start()) {
      char ch = source.charAt(i);
      if (ch != ' ' && ch != '\t' && ch != '\f') {
        return false;
      }
      i++;
    }
    return true;
  }
}
