/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePath;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import javax.lang.model.element.Element;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import org.jspecify.annotations.Nullable;

/**
 * Everything a rule may read about the file being checked, plus the way to report findings.
 *
 * <p>The engine creates one context per rule and file. It is only valid during the call to
 * {@link Rule#start(RuleContext)} and the life of the {@link FileCheck} that call returns, and it must only be used
 * from the thread that called {@code start}.
 *
 * <p>All offsets are zero-based indexes into {@link #source()} counted in UTF-16 code units. Findings are reported
 * with the level configured for this rule and file; a rule never chooses its own level.
 *
 * <p>Think of the context as the clipboard a building inspector gets for one house: it holds the plans (the syntax
 * tree and the source), the notes left by earlier visitors (the comments and their prose) and the checklist settings
 * (the options), and it has the form to write findings on. A typical rule reads its options once in
 * {@code start(...)} and reports from its file check:
 *
 * <pre>{@code
 * public FileCheck start(RuleContext context) {
 *   int max = context.options().integer("max");
 *   return new FileCheck() {
 *     public Set<Tree.Kind> kinds() {
 *       return EnumSet.of(Tree.Kind.METHOD);
 *     }
 *
 *     public void enter(TreePath path) {
 *       MethodTree method = (MethodTree) path.getLeaf();
 *       if (method.getParameters().size() > max) {
 *         context.report("Method '" + method.getName() + "' has more than " + max + " parameters.", method);
 *       }
 *     }
 *   };
 * }
 * }</pre>
 */
public interface RuleContext {

  /**
   * Returns the metadata of the rule this context belongs to.
   *
   * @return the rule metadata
   */
  RuleMeta meta();

  /**
   * Returns the path of the file being checked, as given to the engine.
   *
   * @return the file path
   */
  Path file();

  /**
   * Returns the complete source text of the file.
   *
   * @return the source text
   */
  String source();

  /**
   * Returns the line index of {@link #source()}, for converting offsets to lines and columns.
   *
   * @return the line index
   */
  LineIndex lines();

  /**
   * Returns the parsed syntax tree of the file.
   *
   * @return the compilation unit
   */
  CompilationUnitTree compilationUnit();

  /**
   * Returns the source positions of tree nodes in {@link #compilationUnit()}.
   *
   * @return the source positions
   */
  SourcePositions positions();

  /**
   * Returns the javac tree utilities for the compilation, including documentation comment trees.
   *
   * <p>The engine always provides this when it parsed the file with javac, which the standard engine always does.
   * Tools that build contexts from another parser may return an empty optional. Even when present, symbol and type
   * lookups only give useful answers when {@link #typed()} is {@code true}.
   *
   * @return the tree utilities, or an empty optional if they are not available
   */
  Optional<DocTrees> trees();

  /**
   * Returns the javac element utilities of the compilation, such as lookups of types by name and override checks.
   *
   * <p>Like {@link #trees()}, this only gives useful answers when {@link #typed()} is {@code true}. The default
   * implementation returns an empty optional, so contexts built by other tools stay valid.
   *
   * @return the element utilities, or an empty optional if they are not available
   */
  default Optional<Elements> elements() {
    return Optional.empty();
  }

  /**
   * Returns the javac type utilities of the compilation, such as erasure and subtype checks.
   *
   * <p>Like {@link #trees()}, this only gives useful answers when {@link #typed()} is {@code true}. The default
   * implementation returns an empty optional, so contexts built by other tools stay valid.
   *
   * @return the type utilities, or an empty optional if they are not available
   */
  default Optional<Types> types() {
    return Optional.empty();
  }

  /**
   * Tells whether the compilation unit was attributed, so that symbols and types can be resolved.
   *
   * <p>{@link Tier#TYPED} rules are only started when this is {@code true}, so they may rely on it.
   *
   * @return {@code true} if symbol and type information is available
   */
  boolean typed();

  /**
   * Returns every comment in the file, in source order.
   *
   * @return the comments, as produced by {@link CommentScanner}
   */
  List<SourceComment> comments();

  /**
   * Returns the prose extracted from every comment and documentation comment, in source order.
   *
   * @return the prose pieces
   */
  List<Prose> prose();

  /**
   * Returns the configured options of this rule for this file.
   *
   * @return the options, with defaults filled in
   */
  RuleOptions options();

  /**
   * Returns the configured level of this rule for this file.
   *
   * @return the level, never {@link Level#OFF}
   */
  Level level();

  /**
   * Returns the project-wide settings.
   *
   * @return the settings
   */
  LintSettings settings();

  /**
   * Adds a remark about the whole run, such as a configuration entry that cannot match anything.
   *
   * <p>Notes are for facts that are not tied to one place in one file. They are collected over the whole run, shown
   * once each (equal messages from many files are merged) and never fail it. A rule may call this in
   * {@link Rule#start(RuleContext)} for every file without worrying about repeats. The default implementation drops
   * the note, so tools that run rules without an engine need not support it.
   *
   * @param message a sentence for the person running the linter; it should not depend on the file
   */
  default void note(String message) {}

  /**
   * Reports a finding covering a tree node, without a fix.
   *
   * @param message a sentence describing the problem
   * @param tree the node the problem is about
   * @throws IllegalArgumentException if the node has no source position or the message is blank
   */
  default void report(String message, Tree tree) {
    report(message, tree, null);
  }

  /**
   * Reports a finding covering a tree node.
   *
   * @param message a sentence describing the problem
   * @param tree the node the problem is about
   * @param fix an automatic correction, or {@code null}
   * @throws IllegalArgumentException if the node has no source position or the message is blank
   */
  default void report(String message, Tree tree, @Nullable Fix fix) {
    report(message, startOf(tree), endOf(tree), fix);
  }

  /**
   * Reports a finding over a range of the source, without a fix.
   *
   * @param message a sentence describing the problem
   * @param start the offset of the first character of the problem
   * @param end the offset just after the last character of the problem
   * @throws IllegalArgumentException if the range is invalid or outside the source, or the message is blank
   */
  default void report(String message, int start, int end) {
    report(message, start, end, null);
  }

  /**
   * Reports a finding over a range of the source.
   *
   * @param message a sentence describing the problem
   * @param start the offset of the first character of the problem
   * @param end the offset just after the last character of the problem
   * @param fix an automatic correction, or {@code null}
   * @throws IllegalArgumentException if the range is invalid or outside the source, or the message is blank
   */
  void report(String message, int start, int end, @Nullable Fix fix);

  /**
   * Returns the start offset of a tree node.
   *
   * @param tree a node of {@link #compilationUnit()}
   * @return the offset of the node's first character
   * @throws IllegalArgumentException if the node has no source position, which happens for synthetic nodes
   */
  default int startOf(Tree tree) {
    long position = positions().getStartPosition(compilationUnit(), tree);
    if (position < 0) {
      throw new IllegalArgumentException("Tree node " + tree.getKind() + " has no source position.");
    }
    return (int) position;
  }

  /**
   * Returns the end offset of a tree node.
   *
   * @param tree a node of {@link #compilationUnit()}
   * @return the offset just after the node's last character
   * @throws IllegalArgumentException if the node has no source position, which happens for synthetic nodes
   */
  default int endOf(Tree tree) {
    long position = positions().getEndPosition(compilationUnit(), tree);
    if (position < 0) {
      throw new IllegalArgumentException("Tree node " + tree.getKind() + " has no end position.");
    }
    return (int) position;
  }

  /**
   * Tells whether javac made up a tree node that the author never wrote.
   *
   * <p>Once the sources are attributed, javac inserts members into the tree: the default constructor of a class
   * without constructors, and the canonical constructor of a record that does not declare one. They are real
   * declarations for the compiler but not for a style rule, so a rule that looks at members (documentation, order,
   * naming and so on) should skip them. A node counts as generated when it has no source position, when it is a
   * method that does not end with a closing brace or a semicolon in the source (javac gives a generated constructor
   * the position of the class name), or when the element of a constructor reports an origin other than explicit.
   *
   * <pre>{@code
   * if (ctx.isGenerated(member)) {
   *   continue;
   * }
   * }</pre>
   *
   * @param tree a node of {@link #compilationUnit()}
   * @return {@code true} if the node was not written in the source
   */
  default boolean isGenerated(Tree tree) {
    long start = positions().getStartPosition(compilationUnit(), tree);
    long end = positions().getEndPosition(compilationUnit(), tree);
    if (start < 0 || end < 0) {
      return true;
    }
    if (!(tree instanceof MethodTree method)) {
      return false;
    }
    String source = source();
    if (end > source.length() || end <= start) {
      return true;
    }
    char last = source.charAt((int) end - 1);
    if (last != '}' && last != ';') {
      return true;
    }
    if (!method.getName().contentEquals("<init>") || !typed()) {
      return false;
    }
    Optional<DocTrees> trees = trees();
    Optional<Elements> elements = elements();
    if (trees.isEmpty() || elements.isEmpty()) {
      return false;
    }
    TreePath path = TreePath.getPath(compilationUnit(), tree);
    Element element = path == null ? null : trees.get().getElement(path);
    if (element == null) {
      return false;
    }
    Elements.Origin origin = elements.get().getOrigin(element);
    return origin == Elements.Origin.MANDATED || origin == Elements.Origin.SYNTHETIC;
  }
}
