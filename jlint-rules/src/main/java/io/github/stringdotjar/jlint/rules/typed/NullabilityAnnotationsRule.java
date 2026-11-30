/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.typed;

import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.Trees;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.lang.model.AnnotatedConstruct;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import org.jspecify.annotations.Nullable;

/**
 * Requires a nullness annotation on the parameters and return values of the public API.
 *
 * <p>Whether a value may be {@code null} is part of a method's contract, and a reader should not have to guess it.
 * The rule asks every parameter and every non-primitive return value of an API method or constructor to say so with
 * one of the annotations of the {@code annotations} option, such as {@code @Nullable} or {@code @NonNull}. Both
 * declaration annotations and type-use annotations (also on array element types) count.
 *
 * <p>Many projects instead mark a whole scope as non-null by default, as JSpecify's {@code @NullMarked} does. A
 * marker annotation of the {@code marker-annotations} option on a type, on any enclosing type, on the package (in
 * {@code package-info.java}) or on the module satisfies the rule for everything inside. The package and module
 * annotations are only seen when their file is part of the checked sources or on the class path of typed analysis.
 *
 * <p>The rule needs typed analysis, so it only runs when typed analysis is enabled. Generated members (such as an
 * implicit default constructor) and, with {@code skip-overrides}, methods annotated with {@code @Override} are
 * skipped. Methods of local and anonymous classes are never API.
 */
public final class NullabilityAnnotationsRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "nullability-annotations";

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.CORRECTNESS)
      .tier(Tier.TYPED)
      .level(Level.OFF)
      .summary("Public API parameters and return values must declare their nullness.")
      .description("""
          Reports parameters and non-primitive return values of public methods and constructors that carry none of \
          the nullness annotations of the annotations option. Declaration and type-use annotations both count. A \
          marker annotation such as NullMarked, from the marker-annotations option, on a type, an enclosing type, \
          the package or the module satisfies the rule for everything inside it. The scope option widens or narrows \
          what counts as API, require-on picks parameters, returns or both, and skip-overrides ignores methods \
          annotated with Override. This rule is typed, so it only runs when typed analysis is enabled.""")
      .option(OptionSpec.stringList("annotations", List.of("Nullable", "NonNull", "NotNull"), """
          The accepted nullness annotations, as simple names such as "Nullable" or qualified names such as \
          "org.jspecify.annotations.Nullable"."""))
      .option(OptionSpec.choice("scope", "public", """
          Which members are API: "public" for public and protected members of public types, "package" to include \
          package-private members, or "all" for every member including private ones.""", "public", "package", "all"))
      .option(OptionSpec.stringList("require-on", List.of("parameters", "returns"), """
          What needs an annotation: "parameters", "returns", or both."""))
      .option(OptionSpec.bool("skip-overrides", true, """
          Skip methods annotated with @Override, because they inherit the contract of the method they override."""))
      .option(OptionSpec.stringList("marker-annotations", List.of("NullMarked"), """
          Annotations that mark everything inside a type, package or module as annotated, such as "NullMarked". \
          Simple and qualified names are accepted."""))
      .example(CodeExample.good("""
          @interface Nullable {}

          public class Test {

            public @Nullable String find(@Nullable String key) {
              return key;
            }

            public int size() {
              return 0;
            }
          }
          """))
      .example(CodeExample.bad("""
          public class Test {

            public String find(String key) {
              return key;
            }
          }
          """, "Neither the parameter nor the return value says whether it may be null."))
      .build();

  /** Creates the rule. */
  public NullabilityAnnotationsRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext ctx) {
    if (!ctx.typed() || ctx.trees().isEmpty() || ctx.elements().isEmpty()) {
      return null;
    }
    List<String> on = ctx.options().stringList("require-on");
    return new Check(ctx, ctx.trees().get(), ctx.elements().get(), ctx.options().stringList("annotations"),
        ctx.options().stringList("marker-annotations"), switch (ctx.options().choice("scope")) {
          case "all" -> 0;
          case "package" -> 1;
          default -> 2;
        }, on.contains("parameters"), on.contains("returns"), ctx.options().bool("skip-overrides"));
  }

  private static final class Check implements FileCheck {

    private final RuleContext ctx;
    private final Trees trees;
    private final Elements elements;
    private final List<String> accepted;
    private final List<String> markers;
    private final Map<Element, Boolean> marked = new HashMap<>();
    private final int minimum;
    private final boolean parameters;
    private final boolean returns;
    private final boolean skipOverrides;

    Check(RuleContext ctx, Trees trees, Elements elements, List<String> accepted, List<String> markers,
        int minimum, boolean parameters, boolean returns, boolean skipOverrides) {
      this.ctx = ctx;
      this.trees = trees;
      this.elements = elements;
      this.accepted = accepted;
      this.markers = markers;
      this.minimum = minimum;
      this.parameters = parameters;
      this.returns = returns;
      this.skipOverrides = skipOverrides;
    }

    @Override
    public Set<Tree.Kind> kinds() {
      return Set.of(Tree.Kind.METHOD);
    }

    @Override
    public void enter(TreePath path) {
      if (!(trees.getElement(path) instanceof ExecutableElement method)
          || elements.getOrigin(method) != Elements.Origin.EXPLICIT || access(method) < minimum
          || (skipOverrides && overrides(method)) || insideMarked(method)) {
        return;
      }
      MethodTree tree = (MethodTree) path.getLeaf();
      String label = method.getEnclosingElement().getSimpleName() + "#" + method.getSimpleName();
      if (parameters && tree.getParameters().size() == method.getParameters().size()) {
        for (int i = 0; i < tree.getParameters().size(); i++) {
          VariableElement parameter = method.getParameters().get(i);
          VariableTree parameterTree = tree.getParameters().get(i);
          if (needs(parameter.asType()) && !annotated(parameter, parameter.asType())) {
            ctx.report("The parameter '" + parameterTree.getName() + "' of '" + label
                + "' has no nullness annotation (" + names() + ").", parameterTree);
          }
        }
      }
      TypeMirror result = method.getReturnType();
      if (returns && tree.getReturnType() != null && needs(result) && !annotated(method, result)) {
        ctx.report("The return value of '" + label + "' has no nullness annotation (" + names() + ").",
            tree.getReturnType());
      }
    }

    private String names() {
      StringBuilder text = new StringBuilder();
      for (String name : accepted) {
        text.append(text.isEmpty() ? "" : ", ").append('@').append(name);
      }
      return text.toString();
    }

    private static boolean needs(TypeMirror type) {
      TypeKind kind = type.getKind();
      return !kind.isPrimitive() && kind != TypeKind.VOID && kind != TypeKind.NONE;
    }

    private static boolean overrides(ExecutableElement method) {
      for (AnnotationMirror mirror : method.getAnnotationMirrors()) {
        if (mirror.getAnnotationType().toString().equals("java.lang.Override")) {
          return true;
        }
      }
      return false;
    }

    private boolean annotated(Element element, TypeMirror type) {
      if (hasAny(element, accepted)) {
        return true;
      }
      for (TypeMirror t = type; t != null; t = t instanceof ArrayType array ? array.getComponentType() : null) {
        if (hasAny(t, accepted)) {
          return true;
        }
      }
      return false;
    }

    private static boolean hasAny(AnnotatedConstruct construct, List<String> names) {
      for (AnnotationMirror mirror : construct.getAnnotationMirrors()) {
        if (matches(mirror, names)) {
          return true;
        }
      }
      return false;
    }

    private static boolean matches(AnnotationMirror mirror, List<String> names) {
      Element annotation = mirror.getAnnotationType().asElement();
      String simple = annotation.getSimpleName().toString();
      String qualified = annotation instanceof TypeElement type ? type.getQualifiedName().toString() : simple;
      for (String name : names) {
        if (name.equals(simple) || name.equals(qualified)) {
          return true;
        }
      }
      return false;
    }

    private boolean insideMarked(Element element) {
      if (markers.isEmpty()) {
        return false;
      }
      for (Element e = element.getEnclosingElement(); e != null; e = e.getEnclosingElement()) {
        Boolean known = marked.get(e);
        if (known == null) {
          known = hasAny(e, markers);
          marked.put(e, known);
        }
        if (known) {
          return true;
        }
      }
      return false;
    }

    private static int access(Element element) {
      int lowest = 3;
      for (Element e = element; e instanceof TypeElement || e instanceof ExecutableElement;
          e = e.getEnclosingElement()) {
        if (e instanceof TypeElement type && type.getNestingKind() != NestingKind.TOP_LEVEL
            && type.getNestingKind() != NestingKind.MEMBER) {
          return -1;
        }
        lowest = Math.min(lowest, own(e));
      }
      return lowest;
    }

    private static int own(Element e) {
      Set<Modifier> modifiers = e.getModifiers();
      boolean implicitPublic = e.getEnclosingElement() != null
          && (e.getEnclosingElement().getKind() == ElementKind.INTERFACE
              || e.getEnclosingElement().getKind() == ElementKind.ANNOTATION_TYPE);
      if (modifiers.contains(Modifier.PRIVATE)) {
        return 0;
      }
      if (modifiers.contains(Modifier.PUBLIC) || implicitPublic) {
        return 3;
      }
      return modifiers.contains(Modifier.PROTECTED) ? 2 : 1;
    }
  }
}
