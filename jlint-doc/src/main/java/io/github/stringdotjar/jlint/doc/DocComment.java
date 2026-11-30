/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import io.github.stringdotjar.jlint.api.CommentKind;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.ProseText;
import io.github.stringdotjar.jlint.api.SourceComment;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A parsed documentation comment, either in the classic style or in the Markdown style.
 *
 * <p>Documentation comments are easiest to check when both styles look the same. This class strips the comment
 * syntax (the opening delimiter, the leading star of each line, the triple-slash prefixes) and reads the rest
 * as one model: a main description whose first sentence is the summary, block tags such as {@code @param}, inline
 * tags such as <code>{&#64;code x}</code>, links, and code. It works purely on text, so no javac tree is needed.
 *
 * <p>Every range is a {@link Span} of source offsets, and {@link #sourceStart(int)} maps each character of the
 * stripped {@link #content()} back to the source exactly. Think of the comment as a gift box: the stripped content
 * is what is inside, and the offset map tells you where each item sat in the wrapping paper.
 *
 * <p>Typical use:
 *
 * <pre>{@code
 * DocComment doc = DocComment.parse(comment, source);
 * for (LinkRef link : doc.links()) {
 *   if (link.qualified()) {
 *     // report link.span()
 *   }
 * }
 * }</pre>
 *
 * <p>The summary follows javadoc's rule: it ends at the first period that is followed by whitespace or the end of
 * the text, outside code and inline tags, or at the first paragraph break or block tag. As a small courtesy a few
 * abbreviations ({@code e.g.}, {@code i.e.}, {@code vs.}, {@code cf.} and similar) do not end the sentence.
 */
public final class DocComment {

  private static final Set<String> ABBREVIATIONS =
      Set.of("e.g", "i.e", "vs", "cf", "approx", "resp", "viz", "ca", "mr", "mrs", "ms", "dr", "prof", "inc", "ltd");

  private static final Set<String> ARGUMENT_TAGS =
      Set.of("param", "throws", "exception", "provides", "uses", "serialField");

  private static final Set<String> NON_PROSE_TAGS =
      Set.of("author", "version", "since", "see", "hidden", "serial", "serialField", "spec");

  private final SourceComment comment;
  private final DocScanner scan;
  private final Stripped body;
  private final Span description;
  private final @Nullable Span summary;
  private final List<BlockTag> tags = new ArrayList<>();
  private final List<InlineTag> inlineTags = new ArrayList<>();
  private final List<LinkRef> links = new ArrayList<>();
  private final List<Span> code = new ArrayList<>();
  private final List<Prose> prose = new ArrayList<>();
  private final boolean markdown;

  private DocComment(SourceComment comment) {
    this.comment = comment;
    this.markdown = comment.kind() == CommentKind.MARKDOWN_DOC;
    this.body = markdown ? Stripped.markdown(comment.text(), comment.start())
        : Stripped.classic(comment.text(), comment.start(), 3);
    this.scan = new DocScanner(body.text(), markdown);
    scan.run();
    String t = body.text();
    int n = t.length();
    int descEnd = scan.tagStarts.isEmpty() ? n : scan.tagStarts.get(0);
    int a = skipSpace(t, 0, descEnd);
    int b = trimEnd(t, a, descEnd);
    this.description = span(a, b);
    Visible dv = Visible.build(body, scan, a, b);
    this.summary = splitDescription(dv);
    for (DocScanner.InlineInfo info : scan.inlineTags) {
      inlineTags.add(new InlineTag(info.name(), span(info.start(), info.end()),
          span(info.contentStart(), info.contentEnd())));
    }
    for (DocScanner.LinkInfo info : scan.links) {
      links.add(link(info.kind(), info.start(), info.end(), info.labelStart(), info.labelEnd()));
    }
    for (int[] range : scan.code) {
      code.add(span(range[0], range[1]));
    }
    for (int k = 0; k < scan.tagStarts.size(); k++) {
      int from = scan.tagStarts.get(k);
      int to = k + 1 < scan.tagStarts.size() ? scan.tagStarts.get(k + 1) : n;
      parseTag(from, trimEnd(t, from, to));
    }
    links.sort(Comparator.comparingInt(l -> l.span().start()));
  }

  /**
   * Parses a documentation comment.
   *
   * @param comment a comment whose kind is {@link CommentKind#JAVADOC} or {@link CommentKind#MARKDOWN_DOC}
   * @return the parsed comment
   * @throws IllegalArgumentException if the comment is not a documentation comment
   */
  public static DocComment parse(SourceComment comment) {
    if (!comment.kind().doc()) {
      throw new IllegalArgumentException("Not a documentation comment: " + comment.kind() + ".");
    }
    return new DocComment(comment);
  }

  /**
   * Parses a documentation comment and checks that it really sits at its offsets in the source.
   *
   * @param comment a comment whose kind is {@link CommentKind#JAVADOC} or {@link CommentKind#MARKDOWN_DOC}
   * @param source the full source text the comment was scanned from
   * @return the parsed comment
   * @throws IllegalArgumentException if the comment is not a documentation comment or does not match the source
   */
  public static DocComment parse(SourceComment comment, String source) {
    Objects.requireNonNull(source, "source");
    if (!source.startsWith(comment.text(), comment.start())) {
      throw new IllegalArgumentException("The comment text does not match the source at offset " + comment.start());
    }
    return parse(comment);
  }

  /**
   * Returns the comment text with its syntax removed.
   *
   * <p>Lines are separated by {@code '\n'}. Each character maps to the source with {@link #sourceStart(int)}.
   *
   * @return the stripped text
   */
  public String content() {
    return body.text();
  }

  /**
   * Maps a character of {@link #content()} to its source offset.
   *
   * <p>For a line break the offset is that of the first character of the original break.
   *
   * @param index an index into {@link #content()}, from {@code 0} to its length inclusive
   * @return the source offset of that character; for the length, the offset just after the last one
   */
  public int sourceStart(int index) {
    Objects.checkIndex(index, body.length() + 1);
    return body.start(index);
  }

  /**
   * Maps the end of a character of {@link #content()} to a source offset.
   *
   * @param index an index into {@link #content()}, from {@code 0} to its length minus one
   * @return the source offset just after that character
   */
  public int sourceEnd(int index) {
    Objects.checkIndex(index, body.length());
    return body.end(index);
  }

  /**
   * Returns the source text a span covers.
   *
   * @param span a span inside this comment
   * @return the text of the comment between the span's offsets
   * @throws IllegalArgumentException if the span reaches outside the comment
   */
  public String slice(Span span) {
    if (span.start() < comment.start() || span.end() > comment.end()) {
      throw new IllegalArgumentException("The span is outside the comment.");
    }
    return comment.text().substring(span.start() - comment.start(), span.end() - comment.start());
  }

  /**
   * Returns the block tags in source order.
   *
   * @return an unmodifiable list of tags
   */
  public List<BlockTag> tags() {
    return Collections.unmodifiableList(tags);
  }

  /**
   * Returns the inline tags in source order, found in the description and in tag descriptions.
   *
   * @return an unmodifiable list of tags
   */
  public List<InlineTag> inlineTags() {
    return Collections.unmodifiableList(inlineTags);
  }

  /**
   * Returns every reference to a Java element, sorted by position.
   *
   * <p>This includes {@code {@link}} and {@code {@linkplain}} tags, {@code @see} references and Markdown reference
   * links whose reference looks like a Java element (such as {@code [String]} or {@code [Foo#bar(int)]}).
   *
   * @return an unmodifiable list of references
   */
  public List<LinkRef> links() {
    return Collections.unmodifiableList(links);
  }

  /**
   * Returns the ranges that hold code and are left out of prose.
   *
   * <p>These are {@code {@code}} and {@code {@snippet}} tags, Markdown code spans, fenced and indented code blocks,
   * {@code <pre>} blocks and {@code <code>} elements.
   *
   * @return an unmodifiable list of ranges in source order of discovery
   */
  public List<Span> codeRanges() {
    return Collections.unmodifiableList(code);
  }

  /**
   * Returns the prose of this comment: the summary, the rest of the description and the tag descriptions.
   *
   * <p>Block tags that do not hold natural language ({@code @author}, {@code @version}, {@code @since},
   * {@code @see}, {@code @hidden}, {@code @serial}, {@code @serialField} and {@code @spec}) are skipped. Paragraphs
   * and list items inside one prose are separated by a single {@code '\n'}; code, HTML tags and Markdown or link
   * syntax are removed, and a link keeps its label or, without a label, the simple name of its target.
   *
   * @return an unmodifiable list of prose in source order
   */
  public List<Prose> prose() {
    return Collections.unmodifiableList(prose);
  }

  private @Nullable Span splitDescription(Visible v) {
    int len = v.length();
    int end = len;
    for (int k = 0; k < len; k++) {
      char c = v.charAt(k);
      if (c == '\n') {
        end = k;
        break;
      }
      boolean stop = k + 1 == len || v.charAt(k + 1) == ' ' || v.charAt(k + 1) == '\n';
      if (c == '.' && stop && !abbreviation(v, k)) {
        end = k + 1;
        break;
      }
    }
    ProseText first = v.slice(ProseKind.JAVADOC_SUMMARY, null, 0, end);
    if (first != null) {
      prose.add(first);
    }
    int rest = end;
    while (rest < len && (v.charAt(rest) == ' ' || v.charAt(rest) == '\n')) {
      rest++;
    }
    ProseText second = v.slice(ProseKind.JAVADOC_BODY, null, rest, len);
    if (second != null) {
      prose.add(second);
    }
    return end > 0 ? new Span(v.start(0), v.end(end - 1)) : null;
  }

  private static boolean abbreviation(Visible v, int period) {
    int from = period;
    while (from > 0 && v.charAt(from - 1) != ' ' && v.charAt(from - 1) != '\n') {
      from--;
    }
    StringBuilder word = new StringBuilder();
    for (int k = from; k < period; k++) {
      word.append(v.charAt(k));
    }
    String w = Markup.lower(word.toString());
    while (!w.isEmpty() && "(\"'".indexOf(w.charAt(0)) >= 0) {
      w = w.substring(1);
    }
    return ABBREVIATIONS.contains(w);
  }

  private void parseTag(int from, int to) {
    String t = body.text();
    int nameStart = from + 1;
    int p = nameStart;
    while (p < to && Markup.isNameChar(t.charAt(p))) {
      p++;
    }
    String name = t.substring(nameStart, p);
    int q = skipSpace(t, p, to);
    String argument = null;
    Span argumentSpan = null;
    int descStart = q;
    if (ARGUMENT_TAGS.contains(name) && q < to) {
      int e = q;
      while (e < to && !Character.isWhitespace(t.charAt(e))) {
        e++;
      }
      argument = t.substring(q, e);
      argumentSpan = span(q, e);
      descStart = skipSpace(t, e, to);
    } else if (name.equals("see") && q < to) {
      descStart = parseSee(q, to);
      argument = t.substring(q, trimEnd(t, q, descStart));
      argumentSpan = span(q, trimEnd(t, q, descStart));
      descStart = skipSpace(t, descStart, to);
    }
    Span descSpan = span(descStart, to);
    tags.add(new BlockTag(name, argument, span(from, to), span(nameStart, p), argumentSpan, descSpan));
    if (!NON_PROSE_TAGS.contains(name)) {
      Visible v = Visible.build(body, scan, descStart, to);
      ProseText text = v.slice(ProseKind.TAG_DESCRIPTION, name, 0, v.length());
      if (text != null) {
        prose.add(text);
      }
    }
  }

  private int parseSee(int q, int to) {
    String t = body.text();
    char c = t.charAt(q);
    if (c == '"') {
      int close = t.indexOf('"', q + 1);
      return close < 0 || close >= to ? to : close + 1;
    }
    if (c == '<') {
      int close = Markup.indexOfIgnoreCase(t, "</a>", q);
      return close < 0 || close >= to ? to : close + 4;
    }
    int e = Markup.refEnd(t, q, to);
    links.add(link(LinkKind.SEE, q, e, -1, -1));
    return e;
  }

  private LinkRef link(LinkKind kind, int start, int end, int labelStart, int labelEnd) {
    String t = body.text();
    boolean label = labelStart >= 0;
    return new LinkRef(kind, t.substring(start, end), span(start, end), label ? t.substring(labelStart, labelEnd) : null,
        label ? span(labelStart, labelEnd) : null);
  }

  private Span span(int from, int to) {
    int s = body.start(from);
    return to > from ? new Span(s, body.end(to - 1)) : new Span(s, s);
  }

  private static int skipSpace(String t, int from, int to) {
    int i = from;
    while (i < to && Character.isWhitespace(t.charAt(i))) {
      i++;
    }
    return i;
  }

  private static int trimEnd(String t, int from, int to) {
    int i = to;
    while (i > from && Character.isWhitespace(t.charAt(i - 1))) {
      i--;
    }
    return i;
  }

  /**
   * Returns the comment this model was parsed from.
   *
   * @return the original comment
   */
  public SourceComment comment() {
    return comment;
  }

  /**
   * Tells whether this is a Markdown comment.
   *
   * @return {@code true} for {@code ///} comments, {@code false} for classic comments
   */
  public boolean markdown() {
    return markdown;
  }

  /**
   * Returns the main description, which is everything before the first block tag.
   *
   * @return the source range of the description without surrounding whitespace; empty when there is none
   */
  public Span description() {
    return description;
  }

  /**
   * Returns the summary sentence of the description.
   *
   * @return the source range of the summary, or {@code null} when the description has no visible text
   */
  public @Nullable Span summary() {
    return summary;
  }

  Stripped stripped() {
    return body;
  }

  DocScanner scanner() {
    return scan;
  }

}
