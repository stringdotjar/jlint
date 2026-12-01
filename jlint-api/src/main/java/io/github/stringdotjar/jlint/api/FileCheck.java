/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import java.util.Set;

/**
 * The per-file part of a {@link Rule}, holding whatever state the rule needs while one file is checked.
 *
 * <p>The engine calls the methods of a check in this order, always on the same thread:
 *
 * <ol>
 *   <li>{@link #kinds()}, once, right after {@link Rule#start(RuleContext)} returned the check.
 *   <li>{@link #enter(TreePath)} when the shared walk reaches a node whose kind is in {@code kinds()}, before any of
 *       the node's children are visited, and {@link #leave(TreePath)} after all of them were visited. Nodes are
 *       visited in source order, so enter and leave calls nest like parentheses.
 *   <li>{@link #finish()}, once, after the walk.
 * </ol>
 *
 * <p>Every method has an empty default, so a check only overrides what it needs. A check with no kinds is never
 * called during the walk, which makes it free for text-only rules that do their work in {@code finish()}.
 *
 * <p>Think of the shared walk as a guided tour through the file: the guide (the engine) walks every room once, and
 * each check is a visitor who only asked to be told about certain rooms. A check that counts nesting keeps its
 * counter in a field, raises it on the way in and lowers it on the way out:
 *
 * <pre>{@code
 * return new FileCheck() {
 *   private int depth;
 *
 *   public Set<Tree.Kind> kinds() {
 *     return EnumSet.of(Tree.Kind.IF);
 *   }
 *
 *   public void enter(TreePath path) {
 *     if (++depth > 3) {
 *       context.report("This 'if' is nested too deeply.", path.getLeaf());
 *     }
 *   }
 *
 *   public void leave(TreePath path) {
 *     depth--;
 *   }
 * };
 * }</pre>
 */
public interface FileCheck {

  /**
   * Returns the tree node kinds this check wants to see during the shared walk.
   *
   * @return the kinds, often built with {@code EnumSet.of(...)}; empty by default
   */
  default Set<Tree.Kind> kinds() {
    return Set.of();
  }

  /**
   * Called when the walk enters a node of one of the requested kinds.
   *
   * @param path the path from the compilation unit to the node; {@link TreePath#getLeaf()} is the node itself
   */
  default void enter(TreePath path) {}

  /**
   * Called when the walk leaves a node of one of the requested kinds, after all of its children.
   *
   * @param path the same path that was passed to {@link #enter(TreePath)}
   */
  default void leave(TreePath path) {}

  /** Called once after the walk, which is the place for findings that need the whole file. */
  default void finish() {}
}
