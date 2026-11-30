/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import io.github.stringdotjar.jlint.api.RuleContext;
import java.util.Set;
import javax.lang.model.element.Modifier;

/**
 * Classifies the members of a type, hiding the nodes javac adds that the author never wrote.
 *
 * <p>The tree of an enum lists its constants as variables, and the tree of a record lists its components as
 * variables. Neither is a field the author can move, so rules skip them.
 */
final class Members {

  static final Set<Tree.Kind> TYPES = Set.of(Tree.Kind.CLASS, Tree.Kind.INTERFACE, Tree.Kind.ENUM,
      Tree.Kind.RECORD, Tree.Kind.ANNOTATION_TYPE);

  private Members() {}

  static boolean isInterfaceLike(ClassTree type) {
    return type.getKind() == Tree.Kind.INTERFACE || type.getKind() == Tree.Kind.ANNOTATION_TYPE;
  }

  static boolean isEnumConstant(RuleContext ctx, VariableTree variable, ClassTree parent) {
    Tree type = variable.getType();
    return parent.getKind() == Tree.Kind.ENUM && type != null
        && ctx.positions().getEndPosition(ctx.compilationUnit(), type) < 0;
  }

  static boolean isRecordComponent(VariableTree variable, ClassTree parent) {
    return parent.getKind() == Tree.Kind.RECORD && !variable.getModifiers().getFlags().contains(Modifier.STATIC);
  }

  static boolean isField(RuleContext ctx, Tree member, ClassTree parent) {
    return member instanceof VariableTree variable && !isEnumConstant(ctx, variable, parent)
        && !isRecordComponent(variable, parent)
        && ctx.positions().getStartPosition(ctx.compilationUnit(), variable) >= 0
        && ctx.positions().getEndPosition(ctx.compilationUnit(), variable) >= 0;
  }
}
