/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.SourcePositions;
import io.github.stringdotjar.jlint.api.CommentKind;
import io.github.stringdotjar.jlint.api.LineIndex;
import io.github.stringdotjar.jlint.api.SourceComment;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Collects and applies the suppressions of one file.
 *
 * <p>Two forms exist, and both can name several rules or the special id {@code all}:
 *
 * <ul>
 *   <li><b>Comment form.</b> {@code // jlint:ignore rule-a, rule-b -- reason}. The ids are separated by commas and the
 *       reason follows two hyphens that are surrounded by spaces. If the comment is trailing (code comes before it on
 *       the same line), it suppresses findings that start on that line. Otherwise it suppresses findings that start
 *       on the next line that is neither blank nor made only of comments. A missing reason, a missing id or an
 *       unknown id produces a {@code jlint/suppression} finding, but the known ids still suppress. Only line
 *       comments are directives.
 *   <li><b>Annotation form.</b> {@code @SuppressWarnings("jlint:rule-a")} or
 *       {@code @SuppressWarnings({"jlint:rule-a", "jlint:all", "unchecked"})} on a class, method, field or
 *       variable. It suppresses findings that start between the start and the end of that declaration, including its
 *       modifiers and body. Strings without the {@code jlint:} prefix are left to the compiler. No reason is needed.
 * </ul>
 *
 * <p>Every id of a suppression that did not suppress a single finding is reported as unused. Findings of the
 * engine's own rules (see {@link EngineRules}) cannot be suppressed.
 */
final class Suppressions {

  private static final Pattern DELIMITER = Pattern.compile("(?:^|\\s)--(?:\\s|$)");
  private static final String PREFIX = "jlint:";
  private static final String DIRECTIVE = "jlint:ignore";

  private final List<Entry> entries = new ArrayList<>();
  private final List<Problem> problems = new ArrayList<>();
  private final Predicate<String> known;

  Suppressions(Predicate<String> known) {
    this.known = known;
  }

  void scanComments(String source, LineIndex lines, List<SourceComment> comments) {
    for (int i = 0; i < comments.size(); i++) {
      SourceComment comment = comments.get(i);
      if (comment.kind() != CommentKind.LINE) {
        continue;
      }
      String body = comment.text().substring(2).strip();
      if (!body.startsWith(DIRECTIVE) || (body.length() > DIRECTIVE.length()
          && !Character.isWhitespace(body.charAt(DIRECTIVE.length())))) {
        continue;
      }
      directive(source, lines, comments, i, body.substring(DIRECTIVE.length()).strip());
    }
  }

  void scanTree(Tree tree, CompilationUnitTree unit, SourcePositions positions) {
    List<? extends AnnotationTree> annotations = switch (tree) {
      case ClassTree t -> t.getModifiers().getAnnotations();
      case MethodTree t -> t.getModifiers().getAnnotations();
      case VariableTree t -> t.getModifiers().getAnnotations();
      default -> List.of();
    };
    for (AnnotationTree annotation : annotations) {
      String type = annotation.getAnnotationType().toString();
      if (!type.equals("SuppressWarnings") && !type.equals("java.lang.SuppressWarnings")) {
        continue;
      }
      long from = positions.getStartPosition(unit, tree);
      long to = positions.getEndPosition(unit, tree);
      if (from < 0 || to < from) {
        continue;
      }
      for (ExpressionTree argument : annotation.getArguments()) {
        ExpressionTree value = argument instanceof AssignmentTree assignment
            && assignment.getVariable() instanceof IdentifierTree name && name.getName().contentEquals("value")
            ? assignment.getExpression() : argument;
        literals(value, (int) from, (int) to, unit, positions);
      }
    }
  }

  boolean suppresses(String ruleId, int start) {
    if (EngineRules.IDS.contains(ruleId)) {
      return false;
    }
    boolean hit = false;
    for (Entry entry : entries) {
      if ((entry.ruleId.equals(ruleId) || entry.ruleId.equals("all")) && start >= entry.from && start < entry.to) {
        entry.used = true;
        hit = true;
      }
    }
    return hit;
  }

  private void directive(String source, LineIndex lines, List<SourceComment> comments, int index, String rest) {
    SourceComment comment = comments.get(index);
    String idPart = rest;
    String reason = "";
    Matcher matcher = DELIMITER.matcher(rest);
    if (matcher.find()) {
      idPart = rest.substring(0, matcher.start());
      reason = rest.substring(matcher.end()).strip();
    }
    List<String> ids = new ArrayList<>();
    for (String piece : idPart.split(",")) {
      String id = piece.strip();
      if (!id.isEmpty()) {
        ids.add(id);
      }
    }
    if (ids.isEmpty()) {
      problems.add(new Problem("A jlint:ignore comment must name at least one rule id.", comment.start(),
          comment.end()));
      return;
    }
    if (reason.isEmpty()) {
      problems.add(new Problem("A jlint:ignore comment needs a reason: write '// jlint:ignore " + String.join(", ", ids)
          + " -- <why>'.", comment.start(), comment.end()));
    }
    int line = lines.line(comment.start());
    int target = trailing(source, lines, comment) ? line : nextCodeLine(source, lines, comments, index);
    int from = 0;
    int to = 0;
    if (target > 0) {
      from = lines.lineStart(target);
      to = target < lines.lineCount() ? lines.lineStart(target + 1) : source.length() + 1;
    }
    for (String id : ids) {
      if (!known.test(id)) {
        problems.add(new Problem("Unknown rule id '" + id + "' in a jlint:ignore comment.", comment.start(),
            comment.end()));
        continue;
      }
      entries.add(new Entry(id, from, to, comment.start(), comment.end()));
    }
  }

  private static boolean trailing(String source, LineIndex lines, SourceComment comment) {
    int lineStart = lines.lineStart(lines.line(comment.start()));
    for (int i = lineStart; i < comment.start(); i++) {
      if (!Character.isWhitespace(source.charAt(i))) {
        return true;
      }
    }
    return false;
  }

  private static int nextCodeLine(String source, LineIndex lines, List<SourceComment> comments, int index) {
    int commentIndex = index;
    for (int line = lines.line(comments.get(index).start()) + 1; line <= lines.lineCount(); line++) {
      int start = lines.lineStart(line);
      int end = line < lines.lineCount() ? lines.lineStart(line + 1) : source.length();
      int first = start;
      while (first < end && Character.isWhitespace(source.charAt(first))) {
        first++;
      }
      if (first >= end) {
        continue;
      }
      int last = end;
      while (last > first && Character.isWhitespace(source.charAt(last - 1))) {
        last--;
      }
      while (commentIndex < comments.size() && comments.get(commentIndex).end() <= first) {
        commentIndex++;
      }
      boolean onlyComment = commentIndex < comments.size() && comments.get(commentIndex).start() <= first
          && comments.get(commentIndex).end() >= last;
      if (!onlyComment) {
        return line;
      }
    }
    return 0;
  }

  private void literals(ExpressionTree value, int from, int to, CompilationUnitTree unit, SourcePositions positions) {
    if (value instanceof NewArrayTree array && array.getInitializers() != null) {
      for (ExpressionTree item : array.getInitializers()) {
        literals(item, from, to, unit, positions);
      }
    } else if (value instanceof LiteralTree literal && literal.getValue() instanceof String text
        && text.startsWith(PREFIX)) {
      String id = text.substring(PREFIX.length()).strip();
      int start = (int) positions.getStartPosition(unit, literal);
      int end = (int) positions.getEndPosition(unit, literal);
      if (known.test(id)) {
        entries.add(new Entry(id, from, to, start, end));
      } else {
        problems.add(new Problem("Unknown rule id '" + id + "' in a SuppressWarnings annotation.", start, end));
      }
    }
  }

  List<Entry> entries() {
    return entries;
  }

  List<Problem> problems() {
    return problems;
  }

  /** One rule id of one suppression, together with the part of the file it covers. */
  static final class Entry {

    final String ruleId;
    final int from;
    final int to;
    final int anchorStart;
    final int anchorEnd;
    boolean used;

    Entry(String ruleId, int from, int to, int anchorStart, int anchorEnd) {
      this.ruleId = ruleId;
      this.from = from;
      this.to = to;
      this.anchorStart = anchorStart;
      this.anchorEnd = anchorEnd;
    }
  }

  /**
   * A problem with a suppression, reported as a {@code jlint/suppression} finding.
   *
   * @param message what is wrong
   * @param start the offset where the finding starts
   * @param end the offset where the finding ends
   */
  record Problem(String message, int start, int end) {}
}
