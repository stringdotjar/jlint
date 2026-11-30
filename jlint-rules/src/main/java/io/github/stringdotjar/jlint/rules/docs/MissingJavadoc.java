/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.lang.model.element.Modifier;

/** Reports declarations that have no documentation comment. */
final class MissingJavadoc implements Rule {

  static final RuleMeta META = RuleMeta.builder("missing-javadoc")
      .category(Category.DOCS)
      .level(Level.WARN)
      .summary("Visible declarations must have a documentation comment.")
      .description("""
          Documentation comments are the handbook of your API. This rule reports a declaration that is visible \
          enough (see scope) and has no documentation comment before it. Both classic and Markdown comments count.

          A declaration's visibility is capped by the types around it, so a public method of a private class is \
          treated as private. Members of interfaces and annotation types are public, and enum constants are \
          public. Local and anonymous classes are never checked, and neither are record components, which are \
          documented with param tags on the record.

          Methods with an Override annotation are skipped by default, because they inherit their documentation. \
          Trivial getters and setters (a getter that only returns a field, a setter that only assigns its \
          parameter) are skipped by default too. To leave out whole files, such as tests, use path overrides in \
          the configuration.""")
      .option(OptionSpec.choice("scope", "public", "The least visible declarations that need documentation.",
          "public", "protected", "package", "private"))
      .option(OptionSpec.stringList("kinds", List.of("types", "methods", "constructors", "fields", "enum-constants"),
          "The declaration kinds to check: types, methods, constructors, fields and enum-constants."))
      .option(OptionSpec.bool("skip-overrides", true, "Skip methods that carry an Override annotation."))
      .option(OptionSpec.bool("skip-simple-accessors", true,
          "Skip trivial getters and setters, recognized by the shape of their body."))
      .example(CodeExample.good("""
          /** A point in the plane. */
          public class Point {
            /** The horizontal position. */
            public int x;
          }
          """))
      .example(CodeExample.bad("""
          public class Point {
            public int x;
          }
          """, "Both the class and the public field have no documentation comment."))
      .build();

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public FileCheck start(RuleContext context) {
    Access least = Access.parse(context.options().choice("scope"));
    Set<String> kinds = new HashSet<>();
    for (String kind : context.options().stringList("kinds")) {
      kinds.add(kind.strip().toLowerCase(Locale.ROOT));
    }
    boolean skipOverrides = context.options().bool("skip-overrides");
    boolean skipAccessors = context.options().bool("skip-simple-accessors");
    Docs docs = new Docs(context);
    return new FileCheck() {
      @Override
      public Set<Tree.Kind> kinds() {
        return Decls.DECLARATIONS;
      }

      @Override
      public void enter(TreePath path) {
        Tree leaf = path.getLeaf();
        String kind;
        String name;
        String shown;
        switch (leaf) {
          case ClassTree type -> {
            kind = "types";
            shown = switch (type.getKind()) {
              case INTERFACE -> "interface";
              case ENUM -> "enum";
              case RECORD -> "record";
              case ANNOTATION_TYPE -> "annotation type";
              default -> "class";
            };
            name = type.getSimpleName().toString();
            if (name.isEmpty()) {
              return;
            }
          }
          case MethodTree method -> {
            name = method.getName().toString();
            kind = name.equals("<init>") ? "constructors" : "methods";
            shown = name.equals("<init>") ? "constructor" : "method";
            if (context.isGenerated(method)) {
              return;
            }
            if (skipOverrides && Decls.hasAnnotation(method.getModifiers(), "Override")
                || skipAccessors && Decls.simpleAccessor(method)) {
              return;
            }
          }
          case VariableTree variable -> {
            name = variable.getName().toString();
            TreePath parent = path.getParentPath();
            if (parent.getLeaf().getKind() == Tree.Kind.RECORD
                && !variable.getModifiers().getFlags().contains(Modifier.STATIC)) {
              return;
            }
            boolean constant = Decls.isEnumConstant(context, path);
            kind = constant ? "enum-constants" : "fields";
            shown = constant ? "enum constant" : "field";
          }
          default -> {
            return;
          }
        }
        Access access = Decls.access(context, path);
        if (access == null || access.compareTo(least) < 0 || !kinds.contains(kind)) {
          return;
        }
        if (docs.before(context.startOf(leaf)) != null) {
          return;
        }
        if (name.equals("<init>")) {
          name = ((ClassTree) path.getParentPath().getLeaf()).getSimpleName().toString();
        }
        int[] range = Decls.nameRange(context, leaf, name);
        context.report("Missing documentation comment for " + access.word() + " " + shown + " '" + name + "'.",
            range[0], range[1]);
      }
    };
  }
}
