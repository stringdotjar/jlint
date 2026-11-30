/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeParameterTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.doc.BlockTag;
import io.github.stringdotjar.jlint.doc.DocComment;
import io.github.stringdotjar.jlint.doc.InlineTag;
import io.github.stringdotjar.jlint.doc.Span;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;

/** Checks that the block tags of a documentation comment match the declaration it documents. */
final class DocTags implements Rule {

  static final RuleMeta META = RuleMeta.builder("doc-tags")
      .category(Category.DOCS)
      .level(Level.WARN)
      .summary("Documentation comments must document every parameter, return value and thrown exception.")
      .description("""
          A documentation comment that lists some parameters but forgets others is worse than none, because readers \
          trust it to be complete. For every documented method, constructor, type and record this rule checks that:

          - every parameter has a @param tag, and so does every type parameter (written as @param <T>) when \
          require-type-params is on. Record components count as parameters of the \
          record;
          - a method that returns a value has an @return tag (or an inline return tag) when require-return is on;
          - every type in the throws clause has a @throws or @exception tag when require-throws is on;
          - no @param tag names something that does not exist, and no tag is written twice.

          @throws tags for exceptions that are not in the throws clause are always accepted, since they usually \
          document unchecked exceptions. Comments that contain an inheritDoc tag are skipped, and so are \
          declarations without a documentation comment (see missing-javadoc for those).

          Only declarations that are visible enough (see scope, which works like the option of missing-javadoc) are \
          checked, so internal helpers are not forced to repeat every parameter. A declaration's visibility is \
          capped by the types around it. Methods that override another method are skipped by default, because \
          they usually only repeat the contract of the method they override: a method with an Override annotation \
          always counts, and when typed analysis is on, a method that overrides a supertype method counts too.""")
      .option(OptionSpec.choice("scope", "public", "The least visible declarations whose tags are checked.",
          "public", "protected", "package", "private"))
      .option(OptionSpec.bool("skip-overrides", true, "Skip methods that override another method."))
      .option(OptionSpec.bool("require-type-params", true, "Require a param tag for every type parameter."))
      .option(OptionSpec.bool("require-return", true, "Require a return tag on methods that do not return void."))
      .option(OptionSpec.bool("require-throws", true, "Require a throws tag for every type in a throws clause."))
      .example(CodeExample.good("""
          public class Math2 {
            /**
             * Adds two numbers.
             *
             * @param a the first number
             * @param b the second number
             * @return the sum
             */
            public int add(int a, int b) {
              return a + b;
            }
          }
          """))
      .example(CodeExample.bad("""
          public class Math2 {
            /**
             * Adds two numbers.
             *
             * @param a the first number
             */
            public int add(int a, int b) {
              return a + b;
            }
          }
          """, "The parameter b and the return value are not documented."))
      .build();

  private static final Set<Tree.Kind> KINDS =
      Set.of(Tree.Kind.CLASS, Tree.Kind.INTERFACE, Tree.Kind.ENUM, Tree.Kind.ANNOTATION_TYPE, Tree.Kind.RECORD,
          Tree.Kind.METHOD);

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public FileCheck start(RuleContext context) {
    return new Check(context);
  }

  private static boolean inherits(DocComment doc) {
    for (InlineTag tag : doc.inlineTags()) {
      if (tag.name().equals("inheritDoc")) {
        return true;
      }
    }
    return false;
  }

  private static boolean hasInlineReturn(DocComment doc) {
    for (InlineTag tag : doc.inlineTags()) {
      if (tag.name().equals("return")) {
        return true;
      }
    }
    return false;
  }

  private static boolean overrides(RuleContext context, TreePath path, MethodTree tree) {
    if (Decls.hasAnnotation(tree.getModifiers(), "Override")) {
      return true;
    }
    if (!context.typed() || context.trees().isEmpty() || context.elements().isEmpty() || context.types().isEmpty()
        || tree.getName().contentEquals("<init>")) {
      return false;
    }
    Element element = context.trees().get().getElement(path);
    if (!(element instanceof ExecutableElement method) || method.getModifiers().contains(Modifier.STATIC)
        || !(method.getEnclosingElement() instanceof TypeElement owner)) {
      return false;
    }
    Elements elements = context.elements().get();
    Types types = context.types().get();
    Deque<TypeMirror> pending = new ArrayDeque<>(types.directSupertypes(owner.asType()));
    Set<String> seen = new HashSet<>();
    while (!pending.isEmpty()) {
      TypeMirror next = pending.poll();
      if (!(types.asElement(next) instanceof TypeElement supertype)
          || !seen.add(supertype.getQualifiedName().toString())) {
        continue;
      }
      for (Element member : supertype.getEnclosedElements()) {
        if (member instanceof ExecutableElement candidate && candidate.getSimpleName().equals(method.getSimpleName())
            && elements.overrides(method, candidate, owner)) {
          return true;
        }
      }
      pending.addAll(types.directSupertypes(next));
    }
    return false;
  }

  private static String lastSegment(String name) {
    int dot = name.lastIndexOf('.');
    return dot < 0 ? name : name.substring(dot + 1);
  }

  private static final class Check implements FileCheck {

    private final RuleContext context;
    private final Docs docs;
    private final Access least;
    private final boolean typeParams;
    private final boolean requireReturn;
    private final boolean requireThrows;
    private final boolean skipOverrides;

    Check(RuleContext context) {
      this.context = context;
      this.typeParams = context.options().bool("require-type-params");
      this.requireReturn = context.options().bool("require-return");
      this.requireThrows = context.options().bool("require-throws");
      this.skipOverrides = context.options().bool("skip-overrides");
      this.least = Access.parse(context.options().choice("scope"));
      this.docs = new Docs(context);
    }

    @Override
    public Set<Tree.Kind> kinds() {
      return KINDS;
    }

    @Override
    public void enter(TreePath path) {
      Tree leaf = path.getLeaf();
      DocComment doc = docs.before(context.startOf(leaf));
      if (doc == null || inherits(doc)) {
        return;
      }
      Set<String> valid = new LinkedHashSet<>();
      Set<String> required = new LinkedHashSet<>();
      List<String> thrown = new ArrayList<>();
      boolean value = false;
      String name;
      Access access = Decls.access(context, path);
      if (access == null || access.compareTo(least) < 0) {
        return;
      }
      if (leaf instanceof MethodTree method) {
        if (Decls.isCompactConstructor(context, method) || context.isGenerated(method)
            || skipOverrides && overrides(context, path, method)) {
          return;
        }
        name = method.getName().toString();
        if (name.equals("<init>")) {
          name = ((ClassTree) path.getParentPath().getLeaf()).getSimpleName().toString();
        }
        for (TypeParameterTree p : method.getTypeParameters()) {
          valid.add("<" + p.getName() + ">");
          if (typeParams) {
            required.add("<" + p.getName() + ">");
          }
        }
        for (VariableTree p : method.getParameters()) {
          valid.add(p.getName().toString());
          required.add(p.getName().toString());
        }
        for (ExpressionTree t : method.getThrows()) {
          thrown.add(Decls.simpleName(t));
        }
        boolean annotationElement = path.getParentPath().getLeaf().getKind() == Tree.Kind.ANNOTATION_TYPE;
        value = !method.getName().contentEquals("<init>") && !Decls.isVoid(method.getReturnType())
            && !annotationElement;
      } else {
        ClassTree type = (ClassTree) leaf;
        name = type.getSimpleName().toString();
        for (TypeParameterTree p : type.getTypeParameters()) {
          valid.add("<" + p.getName() + ">");
          if (typeParams) {
            required.add("<" + p.getName() + ">");
          }
        }
        if (type.getKind() == Tree.Kind.RECORD) {
          for (Tree member : type.getMembers()) {
            if (member instanceof VariableTree v && !v.getModifiers().getFlags().contains(Modifier.STATIC)) {
              valid.add(v.getName().toString());
              required.add(v.getName().toString());
            }
          }
        }
      }
      check(doc, leaf, name, valid, required, thrown, value && requireReturn, requireThrows);
    }

    private void check(DocComment doc, Tree leaf, String name, Set<String> valid, Set<String> required,
        List<String> thrown, boolean needReturn, boolean needThrows) {
      Set<String> seenParams = new HashSet<>();
      Set<String> seenThrows = new HashSet<>();
      boolean seenReturn = false;
      for (BlockTag tag : doc.tags()) {
        Span arg = tag.argumentSpan();
        switch (tag.name()) {
          case "param" -> {
            String argument = tag.argument();
            if (argument == null || arg == null) {
              continue;
            }
            if (!seenParams.add(argument)) {
              report("Duplicate param tag for '" + argument + "'.", arg);
            } else if (!valid.contains(argument)) {
              report("The param tag documents '" + argument + "', which is not a parameter of '" + name + "'.", arg);
            }
          }
          case "return" -> {
            if (seenReturn) {
              report("Duplicate return tag.", new Span(tag.span().start(), tag.nameSpan().end()));
            }
            seenReturn = true;
          }
          case "throws", "exception" -> {
            String argument = tag.argument();
            if (argument == null || arg == null) {
              continue;
            }
            if (!seenThrows.add(lastSegment(argument))) {
              report("Duplicate throws tag for '" + argument + "'.", arg);
            }
          }
          default -> {}
        }
      }
      for (String label : required) {
        if (!seenParams.contains(label)) {
          reportAt(leaf, name, label.startsWith("<") ? "Missing param tag for type parameter '" + label + "'."
              : "Missing param tag for parameter '" + label + "'.");
        }
      }
      if (needReturn && !seenReturn && !hasInlineReturn(doc)) {
        reportAt(leaf, name, "Missing return tag.");
      }
      if (needThrows) {
        for (String type : thrown) {
          if (!seenThrows.contains(type)) {
            reportAt(leaf, name, "Missing throws tag for '" + type + "'.");
          }
        }
      }
    }


    private void report(String message, Span span) {
      context.report(message, span.start(), span.end());
    }

    private void reportAt(Tree leaf, String name, String message) {
      int[] range = Decls.nameRange(context, leaf, name);
      context.report(message, range[0], range[1]);
    }
  }
}
