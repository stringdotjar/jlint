/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeParameterTree;
import com.sun.source.tree.VariableTree;
import io.github.stringdotjar.jlint.api.RuleContext;
import java.util.Set;
import javax.lang.model.element.Modifier;

/**
 * Locates names and classifies declarations, which the javac tree does not do directly.
 *
 * <p>A declaration node has a start and an end but no position for its name, so the helpers here scan the source
 * text for the name. Javac also adds nodes the author never wrote (the fields of a record, the parameters of a compact
 * constructor, the constants of an enum); the helpers recognize those so rules can skip or treat them specially.
 */
final class Declarations {

  static final Set<Tree.Kind> TYPES = Set.of(Tree.Kind.CLASS, Tree.Kind.INTERFACE, Tree.Kind.ENUM,
      Tree.Kind.RECORD, Tree.Kind.ANNOTATION_TYPE);

  private Declarations() {}

  static boolean isType(Tree tree) {
    return TYPES.contains(tree.getKind());
  }

  static boolean isInterfaceLike(Tree tree) {
    return tree.getKind() == Tree.Kind.INTERFACE || tree.getKind() == Tree.Kind.ANNOTATION_TYPE;
  }

  static int start(RuleContext ctx, Tree tree) {
    return (int) ctx.positions().getStartPosition(ctx.compilationUnit(), tree);
  }

  static int end(RuleContext ctx, Tree tree) {
    return (int) ctx.positions().getEndPosition(ctx.compilationUnit(), tree);
  }

  static boolean isStatic(VariableTree variable) {
    return variable.getModifiers().getFlags().contains(Modifier.STATIC);
  }

  static boolean isFinal(VariableTree variable) {
    return variable.getModifiers().getFlags().contains(Modifier.FINAL);
  }

  static boolean hasSource(RuleContext ctx, Tree tree) {
    return start(ctx, tree) >= 0 && end(ctx, tree) >= 0;
  }

  static boolean isEnumConstant(RuleContext ctx, VariableTree variable, Tree parent) {
    Tree type = variable.getType();
    return parent.getKind() == Tree.Kind.ENUM && type != null && end(ctx, type) < 0;
  }

  static boolean isRecordComponent(VariableTree variable, Tree parent) {
    return parent.getKind() == Tree.Kind.RECORD && !isStatic(variable);
  }

  static boolean isNamed(VariableTree variable) {
    String name = variable.getName().toString();
    return !name.isEmpty() && !name.equals("this");
  }

  static int variableName(RuleContext ctx, VariableTree variable) {
    String source = ctx.source();
    String name = variable.getName().toString();
    int end = end(ctx, variable);
    int limit = end < 0 ? source.length() : end;
    Tree type = variable.getType();
    int typeEnd = type == null ? -1 : end(ctx, type);
    int from;
    if (typeEnd >= 0) {
      from = typeEnd;
    } else {
      int modsEnd = modifiersEnd(ctx, variable.getModifiers());
      from = modsEnd >= 0 ? modsEnd : start(ctx, variable);
    }
    int at = Source.findIdentifier(source, from, limit, name);
    if (at < 0) {
      at = Source.findIdentifier(source, start(ctx, variable), limit, name);
    }
    return at;
  }

  static int methodName(RuleContext ctx, MethodTree method) {
    String source = ctx.source();
    String name = method.getName().toString();
    int limit = end(ctx, method);
    int from;
    Tree returnType = method.getReturnType();
    if (returnType != null && end(ctx, returnType) >= 0) {
      from = end(ctx, returnType);
    } else if (!method.getTypeParameters().isEmpty()) {
      from = end(ctx, method.getTypeParameters().getLast());
    } else {
      int modsEnd = modifiersEnd(ctx, method.getModifiers());
      from = modsEnd >= 0 ? modsEnd : start(ctx, method);
    }
    int at = Source.findIdentifier(source, from, limit, name);
    if (at < 0) {
      at = Source.findIdentifier(source, start(ctx, method), limit, name);
    }
    return at;
  }

  static int typeName(RuleContext ctx, ClassTree type) {
    String source = ctx.source();
    int limit = end(ctx, type);
    int modsEnd = modifiersEnd(ctx, type.getModifiers());
    int pos = modsEnd >= 0 ? modsEnd : start(ctx, type);
    while (pos < limit) {
      pos = Source.skipTrivia(source, pos, limit);
      int end = Source.identEnd(source, pos, limit);
      if (end == pos) {
        pos++;
        continue;
      }
      String word = source.substring(pos, end);
      pos = end;
      if (word.equals("class") || word.equals("interface") || word.equals("enum") || word.equals("record")) {
        int name = Source.skipTrivia(source, pos, limit);
        return Source.identEnd(source, name, limit) > name ? name : -1;
      }
    }
    return -1;
  }

  static int typeParameterName(RuleContext ctx, TypeParameterTree parameter) {
    return Source.findIdentifier(ctx.source(), start(ctx, parameter), end(ctx, parameter),
        parameter.getName().toString());
  }

  private static int modifiersEnd(RuleContext ctx, ModifiersTree mods) {
    return end(ctx, mods);
  }
}
