/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.performance;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.DoWhileLoopTree;
import com.sun.source.tree.EnhancedForLoopTree;
import com.sun.source.tree.ForLoopTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.WhileLoopTree;
import com.sun.source.util.TreeScanner;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.RuleContext;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Walks a syntax tree and keeps track of whether the code under the cursor is "hot".
 *
 * <p>Hot code is code that runs over and over: the condition, the update and the body of a loop, and the whole body of
 * a method that is marked hot by name (option {@code methods}) or by annotation (option {@code annotations}). The
 * code of a loop's initializer, and of the expression an enhanced for loop iterates over, runs once and is not hot
 * by itself. A lambda or an inner class inherits the state of the place where it is written: inside hot code it is
 * hot, elsewhere it is not (until it contains a loop of its own).
 *
 * <p>Subclasses override the {@code visit} methods of the nodes they care about and call {@link #hot()} to ask
 * whether the node is in hot code, and for a short description of why.
 */
abstract class HotScanner extends TreeScanner<Void, Void> {

  static final String METHODS = "methods";
  static final String ANNOTATIONS = "annotations";

  final RuleContext ctx;

  private final Set<String> methods;
  private final Set<String> annotations;
  private @Nullable String hot;

  HotScanner(RuleContext ctx) {
    this.ctx = ctx;
    this.methods = new HashSet<>(ctx.options().stringList(METHODS));
    this.annotations = new HashSet<>();
    for (String name : ctx.options().stringList(ANNOTATIONS)) {
      annotations.add(name.startsWith("@") ? name.substring(1) : name);
    }
  }

  static OptionSpec methodsOption() {
    return OptionSpec.stringList(METHODS, List.of(), """
        Names of methods whose whole body counts as hot code, such as "update" or "render". Loops count as hot \
        code without being listed.""");
  }

  static OptionSpec annotationsOption() {
    return OptionSpec.stringList(ANNOTATIONS, List.of(), """
        Simple names of annotations that mark a method as hot code, such as "HotPath". The name may be written \
        with or without the at sign.""");
  }

  @Nullable String hot() {
    return hot;
  }

  void enterMethod(MethodTree node) {}

  void exitMethod(MethodTree node) {}

  void enhancedFor(EnhancedForLoopTree node) {}

  @Override
  public Void visitMethod(MethodTree node, Void unused) {
    String before = hot;
    if (before == null && isHotMethod(node)) {
      hot = "method '" + node.getName() + "'";
    }
    enterMethod(node);
    super.visitMethod(node, unused);
    exitMethod(node);
    hot = before;
    return null;
  }

  @Override
  public Void visitForLoop(ForLoopTree node, Void unused) {
    String before = hot;
    scan(node.getInitializer(), unused);
    hot = before == null ? "loop" : before;
    scan(node.getCondition(), unused);
    scan(node.getUpdate(), unused);
    scan(node.getStatement(), unused);
    hot = before;
    return null;
  }

  @Override
  public Void visitEnhancedForLoop(EnhancedForLoopTree node, Void unused) {
    String before = hot;
    enhancedFor(node);
    scan(node.getVariable(), unused);
    scan(node.getExpression(), unused);
    hot = before == null ? "loop" : before;
    scan(node.getStatement(), unused);
    hot = before;
    return null;
  }

  @Override
  public Void visitWhileLoop(WhileLoopTree node, Void unused) {
    String before = hot;
    hot = before == null ? "loop" : before;
    super.visitWhileLoop(node, unused);
    hot = before;
    return null;
  }

  @Override
  public Void visitDoWhileLoop(DoWhileLoopTree node, Void unused) {
    String before = hot;
    hot = before == null ? "loop" : before;
    super.visitDoWhileLoop(node, unused);
    hot = before;
    return null;
  }

  private boolean isHotMethod(MethodTree node) {
    if (methods.contains(node.getName().toString())) {
      return true;
    }
    for (AnnotationTree annotation : node.getModifiers().getAnnotations()) {
      String name = annotation.getAnnotationType().toString();
      if (annotations.contains(name.substring(name.lastIndexOf('.') + 1))) {
        return true;
      }
    }
    return false;
  }
}
