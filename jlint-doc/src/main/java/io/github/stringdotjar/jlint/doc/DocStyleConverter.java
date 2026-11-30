/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

import io.github.stringdotjar.jlint.api.CommentKind;
import io.github.stringdotjar.jlint.api.DocStyle;
import io.github.stringdotjar.jlint.api.SourceComment;
import io.github.stringdotjar.jlint.api.TextEdit;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Converts a documentation comment between the classic and the Markdown style.
 *
 * <p>Some projects want every comment as {@code ///} Markdown, others want classic Javadoc. This class does the
 * rewrite for a fix, and it is careful: a construct is translated only when the meaning stays exactly the same.
 * Anything else (headings, tables, nested lists, a stray asterisk that would become emphasis, a label-less
 * linkplain tag, and so on) makes the result a refusal with a reason, so a rule can skip the fix instead of damaging
 * the comment.
 *
 * <p>Supported translations, classic on the left:
 *
 * <ul>
 *   <li>{@code {@code x}} and a Markdown code span;
 *   <li>{@code {@link Foo}} and {@code [Foo]}, both shown in code font;
 *       {@code {@linkplain Foo label}} and {@code [label][Foo]}, both shown in the current font;
 *       {@code {@link Foo label}} and {@code [`label`][Foo]}, both shown in code font (the forms follow the
 *       Markdown documentation comment specification, JEP 467);
 *   <li>{@code <p>} paragraphs and blank-line paragraphs;
 *   <li>{@code <pre>{@code ...}</pre>} and a fenced code block (a fence info string such as {@code java} is dropped
 *       when converting back);
 *   <li>{@code <ul>} and {@code <ol>} lists of single-paragraph items and {@code -} or numbered lists;
 *   <li>{@code <em>}, {@code <i>} and {@code _x_}; {@code <strong>}, {@code <b>} and {@code **x**};
 *   <li>{@code <a href="url">text</a>} and {@code [text](url)};
 *   <li>block tags, kept as they are, and other inline tags such as {@code {@value}}, kept verbatim.
 * </ul>
 *
 * <p>The comment must start its own line; the indentation of that line is reused for every output line. Line
 * breaks follow the comment being replaced. The result is the full text for the comment's source range, ready to be
 * used as a {@link TextEdit} (see {@link Result#edit(SourceComment)}).
 *
 * <p>Usage:
 *
 * <pre>{@code
 * DocStyleConverter.Result result = DocStyleConverter.toMarkdown(comment, source);
 * if (result.ok()) {
 *   edits.add(result.edit(comment));
 * } else {
 *   log(result.reason());
 * }
 * }</pre>
 */
public final class DocStyleConverter {

  private DocStyleConverter() {}

  /**
   * Converts a comment to the given style.
   *
   * @param comment the documentation comment to convert
   * @param source the full source text the comment was scanned from
   * @param target {@link DocStyle#MARKDOWN} or {@link DocStyle#CLASSIC}
   * @return the converted text, or a refusal with a reason
   * @throws IllegalArgumentException if {@code target} is {@link DocStyle#EITHER}
   */
  public static Result convert(SourceComment comment, String source, DocStyle target) {
    return switch (target) {
      case MARKDOWN -> toMarkdown(comment, source);
      case CLASSIC -> toClassic(comment, source);
      case EITHER -> throw new IllegalArgumentException("The target style must be markdown or classic.");
    };
  }

  /**
   * Converts a classic Javadoc comment to {@code ///} Markdown lines.
   *
   * @param comment a documentation comment; a comment that is already Markdown is returned unchanged
   * @param source the full source text the comment was scanned from
   * @return the converted text, or a refusal with a reason
   */
  public static Result toMarkdown(SourceComment comment, String source) {
    if (comment.kind() == CommentKind.MARKDOWN_DOC) {
      return Result.of(comment.text());
    }
    return run(comment, source, true);
  }

  /**
   * Converts a {@code ///} Markdown comment to a classic Javadoc comment.
   *
   * @param comment a documentation comment; a comment that is already classic is returned unchanged
   * @param source the full source text the comment was scanned from
   * @return the converted text, or a refusal with a reason
   */
  public static Result toClassic(SourceComment comment, String source) {
    if (comment.kind() == CommentKind.JAVADOC) {
      return Result.of(comment.text());
    }
    return run(comment, source, false);
  }

  private static Result run(SourceComment comment, String source, boolean markdown) {
    Objects.requireNonNull(source, "source");
    if (!comment.kind().doc()) {
      throw new IllegalArgumentException("Not a documentation comment: " + comment.kind() + ".");
    }
    String indent = indent(source, comment.start());
    if (indent == null) {
      return Result.refused("The comment does not start its own line.");
    }
    String eol = comment.text().contains("\r\n") ? "\r\n" : "\n";
    try {
      DocComment doc = DocComment.parse(comment, source);
      List<String> lines = markdown ? ClassicToMarkdown.convert(doc) : MarkdownToClassic.convert(doc);
      return Result.of(markdown ? markdown(lines, indent, eol) : classic(lines, indent, eol));
    } catch (NotConvertible e) {
      return Result.refused(Objects.requireNonNull(e.getMessage()));
    }
  }

  private static String markdown(List<String> lines, String indent, String eol) {
    int last = lines.size();
    while (last > 0 && lines.get(last - 1).isEmpty()) {
      last--;
    }
    if (last == 0) {
      return "///";
    }
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < last; i++) {
      if (i > 0) {
        sb.append(eol).append(indent);
      }
      String line = lines.get(i).stripTrailing();
      sb.append(line.isEmpty() ? "///" : "/// " + line);
    }
    return sb.toString();
  }

  private static String classic(List<String> lines, String indent, String eol) {
    int last = lines.size();
    while (last > 0 && lines.get(last - 1).isEmpty()) {
      last--;
    }
    if (last == 0) {
      return "/** */";
    }
    if (last == 1) {
      return "/** " + lines.get(0).strip() + " */";
    }
    StringBuilder sb = new StringBuilder("/**");
    for (int i = 0; i < last; i++) {
      String line = lines.get(i).stripTrailing();
      sb.append(eol).append(indent).append(line.isEmpty() ? " *" : " * " + line);
    }
    sb.append(eol).append(indent).append(" */");
    return sb.toString();
  }

  private static @Nullable String indent(String source, int offset) {
    int i = offset;
    while (i > 0 && source.charAt(i - 1) != '\n' && source.charAt(i - 1) != '\r') {
      i--;
    }
    String before = source.substring(i, offset);
    return before.isBlank() ? before : null;
  }

  /**
   * The outcome of a conversion: the new comment text, or the reason it was refused.
   *
   * @param text the full replacement text for the comment, or {@code null} when the conversion was refused
   * @param reason why the comment could not be converted, or {@code null} when it was converted
   */
  public record Result(@Nullable String text, @Nullable String reason) {

    static Result of(String text) {
      return new Result(text, null);
    }

    static Result refused(String reason) {
      return new Result(null, reason);
    }

    /**
     * Tells whether the comment was converted.
     *
     * @return {@code true} when {@link #text()} holds the new comment
     */
    public boolean ok() {
      return text != null;
    }

    /**
     * Builds the edit that replaces the comment with the converted text.
     *
     * @param comment the comment that was converted
     * @return an edit over the comment's source range
     * @throws IllegalStateException if the conversion was refused
     */
    public TextEdit edit(SourceComment comment) {
      String replacement = text;
      if (replacement == null) {
        throw new IllegalStateException("The conversion was refused: " + reason);
      }
      return TextEdit.replace(comment.start(), comment.end(), replacement);
    }
  }
}
