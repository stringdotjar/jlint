/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.typed;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.Trees;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.RuleContext;
import java.util.Set;
import java.util.function.Supplier;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import org.jspecify.annotations.Nullable;

/**
 * Base class of checks that look at every place where code uses a type, method, constructor or field.
 *
 * <p>It visits identifiers, member selections, method references, constructor calls and static imports, resolves the
 * element each one refers to, and hands it to {@link #use(Element, Supplier, TreePath)}. Imports of types and package
 * names are skipped, because every real use is reported on its own.
 */
abstract class UseCheck implements FileCheck {

  final RuleContext ctx;

  final Trees trees;
  final Elements elements;
  final Types types;
  private static final Set<Tree.Kind> KINDS = Set.of(Tree.Kind.IDENTIFIER, Tree.Kind.MEMBER_SELECT,
      Tree.Kind.MEMBER_REFERENCE, Tree.Kind.NEW_CLASS, Tree.Kind.IMPORT);

  UseCheck(RuleContext ctx) {
    this.ctx = ctx;
    this.trees = ctx.trees().orElseThrow();
    this.elements = ctx.elements().orElseThrow();
    this.types = ctx.types().orElseThrow();
  }

  /**
   * Tells whether a name could possibly matter, so resolving its element can be skipped.
   *
   * @param simpleName the simple name used in the source
   * @return {@code true} to resolve the element
   */
  boolean interested(CharSequence simpleName) {
    return true;
  }

  /**
   * Called for every use of a type, method, constructor or field.
   *
   * @param used the element that is used
   * @param receiver gives the static type of the object or type the member is used on, or {@code null} if unknown
   * @param path the path of the node that uses the element
   */
  abstract void use(Element used, Supplier<@Nullable TypeMirror> receiver, TreePath path);

  /**
   * Called for every static import of a named member.
   *
   * @param owner the type the member is imported from
   * @param name the imported name
   * @param tree the import
   */
  void staticImport(TypeElement owner, String name, ImportTree tree) {}

  /**
   * Called for every plain import of a type and every import on demand of a package.
   *
   * @param imported the imported type, or the package of an import on demand
   * @param tree the import
   */
  void typeImport(Element imported, ImportTree tree) {}

  @Override
  public Set<Tree.Kind> kinds() {
    return KINDS;
  }

  @Override
  public void enter(TreePath path) {
    Tree leaf = path.getLeaf();
    switch (leaf) {
      case ImportTree tree -> importOf(path, tree);
      case IdentifierTree tree -> {
        if (interested(tree.getName()) && !inHeader(path)) {
          resolve(path, () -> implicitReceiver(path, trees.getElement(path)));
        }
      }
      case MemberSelectTree tree -> {
        if (interested(tree.getIdentifier()) && !inHeader(path)) {
          resolve(path, () -> typeOf(path, tree.getExpression()));
        }
      }
      case MemberReferenceTree tree -> {
        if (interested(tree.getName())) {
          resolve(path, () -> typeOf(path, tree.getQualifierExpression()));
        }
      }
      case NewClassTree _ -> {
        if (interested("<init>")) {
          resolve(path, () -> null);
        }
      }
      default -> {}
    }
  }

  /**
   * Reports a finding on the name part of the node at a path.
   *
   * <p>For a member selection only the member name is covered, not the expression in front of it, and for a
   * constructor call only the type name.
   *
   * @param message the message
   * @param path the path of a node that was passed to {@link #use(Element, Supplier, TreePath)}
   */
  void report(String message, TreePath path) {
    Tree leaf = path.getLeaf();
    switch (leaf) {
      case MemberSelectTree select -> {
        int end = ctx.endOf(select);
        int start = Math.max(ctx.startOf(select), end - select.getIdentifier().length());
        ctx.report(message, start, end);
      }
      case NewClassTree creation -> ctx.report(message, creation.getIdentifier());
      default -> ctx.report(message, leaf);
    }
  }

  /**
   * Finds the type that encloses a node.
   *
   * @param path a path inside a class
   * @return the innermost enclosing type, or {@code null} outside any class
   */
  @Nullable TypeElement enclosingType(TreePath path) {
    for (TreePath p = path; p != null; p = p.getParentPath()) {
      if (p.getLeaf() instanceof ClassTree && trees.getElement(p) instanceof TypeElement type) {
        return type;
      }
    }
    return null;
  }

  private void resolve(TreePath path, Supplier<@Nullable TypeMirror> receiver) {
    Element element = trees.getElement(path);
    if (element == null) {
      return;
    }
    switch (element.getKind()) {
      case CLASS, INTERFACE, ENUM, ANNOTATION_TYPE, RECORD, METHOD, CONSTRUCTOR, FIELD, ENUM_CONSTANT ->
          use(element, receiver, path);
      default -> {}
    }
  }

  private void importOf(TreePath path, ImportTree tree) {
    if (!(tree.getQualifiedIdentifier() instanceof MemberSelectTree select)) {
      return;
    }
    String name = select.getIdentifier().toString();
    TreePath selectPath = new TreePath(path, select);
    if (!tree.isStatic()) {
      Element imported = trees.getElement(name.equals("*") ? new TreePath(selectPath, select.getExpression())
          : selectPath);
      if (imported != null) {
        typeImport(imported, tree);
      }
      return;
    }
    if (!name.equals("*") && !interested(name)) {
      return;
    }
    if (trees.getElement(new TreePath(selectPath, select.getExpression())) instanceof TypeElement type) {
      staticImport(type, name, tree);
    }
  }

  private boolean inHeader(TreePath path) {
    TreePath p = path.getParentPath();
    while (p != null && p.getLeaf() instanceof MemberSelectTree) {
      p = p.getParentPath();
    }
    return p != null && (p.getLeaf().getKind() == Tree.Kind.IMPORT || p.getLeaf().getKind() == Tree.Kind.PACKAGE);
  }

  private @Nullable TypeMirror typeOf(TreePath path, ExpressionTree expression) {
    TypeMirror type = trees.getTypeMirror(new TreePath(path, expression));
    return type == null || type.getKind() == TypeKind.ERROR ? null : type;
  }

  private @Nullable TypeMirror implicitReceiver(TreePath path, @Nullable Element member) {
    if (member == null || !(member.getEnclosingElement() instanceof TypeElement owner)) {
      return null;
    }
    TypeMirror ownerType = types.erasure(owner.asType());
    for (TreePath p = path; p != null; p = p.getParentPath()) {
      if (p.getLeaf() instanceof ClassTree && trees.getElement(p) instanceof TypeElement type
          && types.isSubtype(types.erasure(type.asType()), ownerType)) {
        return type.asType();
      }
    }
    return null;
  }
}
