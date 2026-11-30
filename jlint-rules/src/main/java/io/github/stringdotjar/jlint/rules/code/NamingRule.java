/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.PackageTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeParameterTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionException;
import io.github.stringdotjar.jlint.api.OptionProblem;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Checks that the names of packages, types, members and variables follow a pattern for their kind.
 *
 * <p>Consistent names are the road signs of a codebase: when every constant is {@code UPPER_SNAKE_CASE} and every
 * local variable is {@code camelCase}, a reader knows what something is before looking at its declaration. One rule
 * covers every kind of name, and the {@code patterns} option maps a kind to a regular expression.
 *
 * <p>The kinds are {@code package}, {@code class}, {@code interface}, {@code enum}, {@code record},
 * {@code annotation} (annotation types), {@code type-parameter}, {@code method}, {@code field} (instance fields),
 * {@code constant} (static final fields and interface fields), {@code static-field} (static fields that are not
 * final), {@code enum-constant}, {@code local}, {@code local-final}, {@code parameter}, {@code lambda-parameter},
 * {@code catch-parameter}, {@code pattern-variable} and {@code record-component}. Kinds missing from the option keep
 * their default pattern.
 *
 * <p>A name is valid when its kind's pattern is found in it, so anchor patterns with {@code ^} and {@code $}.
 * Unnamed variables ({@code _}) are never checked, and neither are constructors. Fields named
 * {@code serialVersionUID} and {@code serialPersistentFields} are accepted as constants.
 *
 * <p>An unknown kind or an invalid regular expression makes the rule fail with a clear message.
 */
public final class NamingRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "naming";

  private static final String CONSTANT_PATTERN = "^[A-Z][A-Z0-9]*(_[A-Z0-9]+)*$";
  private static final String MEMBER_PATTERN = "^[a-z][a-zA-Z0-9]*$";
  private static final String TYPE_PATTERN = "^[A-Z][a-zA-Z0-9]*$";

  private static final Map<String, String> DEFAULTS = defaults();

  private static final Map<String, Object> EXAMPLE_OPTIONS =
      Map.of("patterns", Map.of("field", "^_[a-z][a-zA-Z0-9]*$"));

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STYLE)
      .tier(Tier.SYNTAX)
      .level(Level.WARN)
      .summary("Checks names against a regular expression for each kind of declaration.")
      .description("""
          Every kind of name has its own regular expression, set through the patterns option. The defaults follow \
          the usual Java conventions: types in UpperCamelCase, methods, fields and variables in lowerCamelCase, \
          constants in UPPER_SNAKE_CASE, type parameters as short uppercase names and packages in lowercase. A \
          name is valid when the pattern is found in it. The kinds are package, class, interface, enum, record, \
          annotation, type-parameter, method, field, constant, enum-constant, static-field, local, local-final, \
          parameter, lambda-parameter, catch-parameter, pattern-variable and record-component.""")
      .option(OptionSpec.stringMap("patterns", DEFAULTS, """
          Regular expressions keyed by kind. Kinds that you leave out keep their default pattern. Patterns are \
          searched, not matched in full, so anchor them with ^ and $."""))
      .example(CodeExample.good("""
          package com.example.shapes;

          public class Circle {

            private static final double PI_APPROX = 3.14;

            private final double radius;

            public Circle(double radius) {
              this.radius = radius;
            }

            public double area() {
              double result = PI_APPROX * radius * radius;
              return result;
            }
          }
          """))
      .example(CodeExample.bad("""
          package com.example.shapes;

          public class circle {

            private static final double piApprox = 3.14;

            public double Area(double Radius) {
              return piApprox * Radius;
            }
          }
          """, "The class, constant, method and parameter names do not follow the conventions."))
      .example(CodeExample.good("""
          class Counter {

            private int _count;
          }
          """, "A field name with a leading underscore matches the configured pattern.")
          .with(EXAMPLE_OPTIONS))
      .example(CodeExample.bad("""
          class Counter {

            private int count;
          }
          """, "The field name has no leading underscore.")
          .with(EXAMPLE_OPTIONS))
      .build();

  private static final Map<String, Pattern> COMPILED = new ConcurrentHashMap<>();

  /** Creates the rule. */
  public NamingRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public List<OptionProblem> validate(RuleOptions options) {
    return OptionProblem.collect(() -> patterns(options));
  }

  @Override
  public FileCheck start(RuleContext ctx) {
    return new Check(ctx, patterns(ctx.options()));
  }

  private static Map<String, Pattern> patterns(RuleOptions options) {
    Map<String, String> configured = options.stringMap("patterns");
    for (String kind : configured.keySet()) {
      if (!DEFAULTS.containsKey(kind)) {
        throw new OptionException("patterns", "Option 'patterns' of rule '" + ID + "' has the unknown kind '" + kind
            + "'. Known kinds are " + DEFAULTS.keySet() + ".");
      }
    }
    Map<String, Pattern> patterns = new LinkedHashMap<>();
    for (Map.Entry<String, String> entry : DEFAULTS.entrySet()) {
      String regex = configured.getOrDefault(entry.getKey(), entry.getValue());
      try {
        patterns.put(entry.getKey(), COMPILED.computeIfAbsent(regex, Pattern::compile));
      } catch (PatternSyntaxException e) {
        throw new OptionException("patterns", "Option 'patterns' of rule '" + ID + "' has an invalid regular "
            + "expression for kind '" + entry.getKey() + "': " + e.getDescription() + ".");
      }
    }
    return patterns;
  }

  private static Map<String, String> defaults() {
    Map<String, String> map = new LinkedHashMap<>();
    map.put("package", "^[a-z][a-z0-9]*(\\.[a-z][a-z0-9_]*)*$");
    for (String kind : List.of("class", "interface", "enum", "record", "annotation")) {
      map.put(kind, TYPE_PATTERN);
    }
    map.put("type-parameter", "^[A-Z][A-Z0-9]*$");
    map.put("method", MEMBER_PATTERN);
    map.put("field", MEMBER_PATTERN);
    map.put("constant", CONSTANT_PATTERN);
    map.put("enum-constant", CONSTANT_PATTERN);
    map.put("static-field", MEMBER_PATTERN);
    for (String kind : List.of("local", "local-final", "parameter", "lambda-parameter", "catch-parameter",
        "pattern-variable", "record-component")) {
      map.put(kind, MEMBER_PATTERN);
    }
    return map;
  }

  private static final class Check implements FileCheck {

    private final RuleContext ctx;
    private final Map<String, Pattern> patterns;

    Check(RuleContext ctx, Map<String, Pattern> patterns) {
      this.ctx = ctx;
      this.patterns = patterns;
    }

    @Override
    public Set<Tree.Kind> kinds() {
      return Set.of(Tree.Kind.PACKAGE, Tree.Kind.CLASS, Tree.Kind.INTERFACE, Tree.Kind.ENUM, Tree.Kind.RECORD,
          Tree.Kind.ANNOTATION_TYPE, Tree.Kind.TYPE_PARAMETER, Tree.Kind.METHOD, Tree.Kind.VARIABLE);
    }

    @Override
    public void enter(TreePath path) {
      switch (path.getLeaf()) {
        case PackageTree tree -> {
          Tree name = tree.getPackageName();
          check("package", name.toString(), Declarations.start(ctx, name), Declarations.end(ctx, name), tree);
        }
        case ClassTree tree -> type(tree);
        case TypeParameterTree tree -> {
          int at = Declarations.typeParameterName(ctx, tree);
          check("type-parameter", tree.getName().toString(), at, at < 0 ? -1 : at + tree.getName().length(), tree);
        }
        case MethodTree tree -> method(tree);
        case VariableTree tree -> variable(tree, path.getParentPath().getLeaf());
        default -> {}
      }
    }

    private void type(ClassTree tree) {
      String name = tree.getSimpleName().toString();
      if (name.isEmpty()) {
        return;
      }
      String kind = tree.getKind() == Tree.Kind.ANNOTATION_TYPE ? "annotation"
          : tree.getKind().name().toLowerCase(Locale.ROOT);
      int at = Declarations.typeName(ctx, tree);
      check(kind, name, at, at < 0 ? -1 : at + name.length(), tree);
    }

    private void method(MethodTree tree) {
      String name = tree.getName().toString();
      if (name.equals("<init>")) {
        return;
      }
      int at = Declarations.methodName(ctx, tree);
      check("method", name, at, at < 0 ? -1 : at + name.length(), tree);
    }

    private void variable(VariableTree tree, Tree parent) {
      if (!Declarations.isNamed(tree) || Declarations.end(ctx, tree) < 0) {
        return;
      }
      String name = tree.getName().toString();
      String kind = switch (parent.getKind()) {
        case CLASS, INTERFACE, ENUM, RECORD, ANNOTATION_TYPE -> fieldKind(tree, parent);
        case METHOD -> "parameter";
        case LAMBDA_EXPRESSION -> "lambda-parameter";
        case CATCH -> "catch-parameter";
        case BINDING_PATTERN -> "pattern-variable";
        default -> Declarations.isFinal(tree) ? "local-final" : "local";
      };
      if (kind.equals("constant") && (name.equals("serialVersionUID") || name.equals("serialPersistentFields"))) {
        return;
      }
      int at = Declarations.variableName(ctx, tree);
      check(kind, name, at, at < 0 ? -1 : at + name.length(), tree);
    }

    private String fieldKind(VariableTree tree, Tree parent) {
      if (Declarations.isEnumConstant(ctx, tree, parent)) {
        return "enum-constant";
      }
      if (Declarations.isRecordComponent(tree, parent)) {
        return "record-component";
      }
      if (Declarations.isInterfaceLike(parent)) {
        return "constant";
      }
      if (Declarations.isStatic(tree)) {
        return Declarations.isFinal(tree) ? "constant" : "static-field";
      }
      return "field";
    }

    private void check(String kind, String name, int start, int end, Tree fallback) {
      Pattern pattern = patterns.get(kind);
      if (pattern.matcher(name).find()) {
        return;
      }
      String message = "The " + kind.replace('-', ' ') + " name '" + name + "' does not match the pattern '"
          + pattern.pattern() + "'.";
      if (start >= 0 && end >= start) {
        ctx.report(message, start, end);
      } else {
        ctx.report(message, fallback);
      }
    }
  }
}
