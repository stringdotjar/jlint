/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ExpressionStatementTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.PrimitiveTypeTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.RuleContext;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import javax.lang.model.element.Modifier;
import javax.lang.model.type.TypeKind;
import org.jspecify.annotations.Nullable;

/** Helpers that answer questions about declarations in the syntax tree. */
final class Decls {

  static final Set<Tree.Kind> DECLARATIONS = EnumSet.of(Tree.Kind.CLASS, Tree.Kind.INTERFACE,
      Tree.Kind.ENUM, Tree.Kind.ANNOTATION_TYPE, Tree.Kind.RECORD, Tree.Kind.METHOD, Tree.Kind.VARIABLE);

  private Decls() {}

  static boolean isType(Tree tree) {
    return switch (tree.getKind()) {
      case CLASS, INTERFACE, ENUM, ANNOTATION_TYPE, RECORD -> true;
      default -> false;
    };
  }

  static @Nullable Access access(RuleContext context, TreePath path) {
    Tree leaf = path.getLeaf();
    TreePath parentPath = path.getParentPath();
    if (parentPath == null) {
      return null;
    }
    Tree parent = parentPath.getLeaf();
    if (parent.getKind() == Tree.Kind.COMPILATION_UNIT) {
      return isType(leaf) ? declared(leaf, parent, false) : null;
    }
    if (!isType(parent)) {
      return null;
    }
    Access outer = access(context, parentPath);
    if (outer == null) {
      return null;
    }
    Access own = declared(leaf, parent, isEnumConstant(context, path));
    return own.compareTo(outer) < 0 ? own : outer;
  }

  static boolean isEnumConstant(RuleContext context, TreePath path) {
    if (!(path.getLeaf() instanceof VariableTree variable) || variable.getType() == null) {
      return false;
    }
    TreePath parentPath = path.getParentPath();
    if (parentPath == null || parentPath.getLeaf().getKind() != Tree.Kind.ENUM) {
      return false;
    }
    long typeStart = context.positions().getStartPosition(context.compilationUnit(), variable.getType());
    String name = variable.getName().toString();
    return typeStart >= 0 && context.source().startsWith(name, (int) typeStart)
        && variable.getModifiers().getFlags().containsAll(Set.of(Modifier.PUBLIC, Modifier.STATIC, Modifier.FINAL));
  }

  static boolean isCompactConstructor(RuleContext context, MethodTree method) {
    if (!method.getName().contentEquals("<init>") || method.getParameters().isEmpty()) {
      return false;
    }
    long own = context.positions().getStartPosition(context.compilationUnit(), method);
    long first = context.positions().getStartPosition(context.compilationUnit(), method.getParameters().get(0));
    return first >= 0 && first < own;
  }

  private static Access declared(Tree leaf, Tree parent, boolean enumConstant) {
    ModifiersTree modifiers = modifiers(leaf);
    Set<Modifier> flags = modifiers == null ? Set.of() : modifiers.getFlags();
    if (flags.contains(Modifier.PUBLIC)) {
      return Access.PUBLIC;
    }
    if (flags.contains(Modifier.PROTECTED)) {
      return Access.PROTECTED;
    }
    if (flags.contains(Modifier.PRIVATE)) {
      return Access.PRIVATE;
    }
    if (enumConstant) {
      return Access.PUBLIC;
    }
    Tree.Kind outer = parent.getKind();
    if (outer == Tree.Kind.INTERFACE || outer == Tree.Kind.ANNOTATION_TYPE) {
      return Access.PUBLIC;
    }
    if (outer == Tree.Kind.ENUM && leaf instanceof MethodTree method && method.getName().contentEquals("<init>")) {
      return Access.PRIVATE;
    }
    return Access.PACKAGE;
  }

  static @Nullable ModifiersTree modifiers(Tree tree) {
    return switch (tree) {
      case ClassTree c -> c.getModifiers();
      case MethodTree m -> m.getModifiers();
      case VariableTree v -> v.getModifiers();
      default -> null;
    };
  }

  static boolean hasAnnotation(@Nullable ModifiersTree modifiers, String simpleName) {
    if (modifiers == null) {
      return false;
    }
    for (AnnotationTree annotation : modifiers.getAnnotations()) {
      String name = annotation.getAnnotationType().toString();
      if (name.equals(simpleName) || name.endsWith("." + simpleName)) {
        return true;
      }
    }
    return false;
  }

  static boolean isVoid(@Nullable Tree type) {
    return type instanceof PrimitiveTypeTree primitive && primitive.getPrimitiveTypeKind() == TypeKind.VOID;
  }

  static String simpleName(Tree type) {
    return switch (type) {
      case IdentifierTree id -> id.getName().toString();
      case MemberSelectTree select -> select.getIdentifier().toString();
      default -> {
        String text = type.toString();
        int lt = text.indexOf('<');
        text = lt < 0 ? text : text.substring(0, lt);
        int dot = text.lastIndexOf('.');
        yield dot < 0 ? text : text.substring(dot + 1);
      }
    };
  }

  static int[] nameRange(RuleContext context, Tree tree, String name) {
    String source = context.source();
    int start = context.startOf(tree);
    int from = start;
    Tree before = switch (tree) {
      case MethodTree m -> m.getReturnType() != null ? m.getReturnType() : m.getModifiers();
      case VariableTree v -> v.getType();
      case ClassTree c -> c.getModifiers();
      default -> null;
    };
    if (before != null) {
      long end = context.positions().getEndPosition(context.compilationUnit(), before);
      if (end > from) {
        from = (int) end;
      }
    }
    int at = from;
    while (true) {
      at = source.indexOf(name, at);
      if (at < 0) {
        return new int[] {start, Math.min(source.length(), start + Math.max(1, name.length()))};
      }
      boolean left = at == 0 || !Character.isJavaIdentifierPart(source.charAt(at - 1));
      int after = at + name.length();
      boolean right = after >= source.length() || !Character.isJavaIdentifierPart(source.charAt(after));
      if (left && right) {
        return new int[] {at, after};
      }
      at++;
    }
  }

  static boolean simpleAccessor(MethodTree method) {
    BlockTree body = method.getBody();
    if (body == null) {
      return false;
    }
    List<? extends StatementTree> statements = body.getStatements();
    int params = method.getParameters().size();
    if (params == 0) {
      return statements.size() == 1 && statements.get(0) instanceof ReturnTree ret && fieldRef(ret.getExpression());
    }
    if (params != 1 || statements.isEmpty() || statements.size() > 2) {
      return false;
    }
    if (statements.size() == 2 && !(statements.get(1) instanceof ReturnTree ret && ret.getExpression() != null
        && ret.getExpression().toString().equals("this"))) {
      return false;
    }
    String param = method.getParameters().get(0).getName().toString();
    return statements.get(0) instanceof ExpressionStatementTree statement
        && statement.getExpression() instanceof AssignmentTree assign && fieldRef(assign.getVariable())
        && assign.getExpression() instanceof IdentifierTree id && id.getName().contentEquals(param);
  }

  private static boolean fieldRef(@Nullable ExpressionTree tree) {
    if (tree instanceof IdentifierTree) {
      return true;
    }
    return tree instanceof MemberSelectTree select && select.getExpression() instanceof IdentifierTree id
        && id.getName().contentEquals("this");
  }
}
