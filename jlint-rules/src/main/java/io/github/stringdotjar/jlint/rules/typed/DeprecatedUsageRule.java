/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.typed;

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
import io.github.stringdotjar.jlint.api.Tier;
import java.util.List;
import java.util.function.Supplier;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import org.jspecify.annotations.Nullable;

/**
 * Reports uses of deprecated types, methods, constructors and fields.
 *
 * <p>Deprecated code is on its way out, so every use is future work. The compiler only warns about it when a
 * flag is set, and then drowns the build in noise; this rule reports each use as a normal finding with a level you
 * choose. It needs typed analysis, so it only runs when typed analysis is enabled.
 *
 * <p>Like the compiler, the rule stays quiet in two places: when the use is inside the same top-level type as the
 * deprecated element, and when the use is inside a declaration that is itself deprecated. An element counts as
 * deprecated when it has the {@code @Deprecated} annotation or a {@code @deprecated} documentation tag. The message
 * says whether the element is marked {@code forRemoval}, which means it will disappear in a future release.
 */
public final class DeprecatedUsageRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "deprecated-usage";

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.CORRECTNESS)
      .tier(Tier.TYPED)
      .level(Level.WARN)
      .summary("Reports uses of deprecated APIs.")
      .description("""
          Reports every use of a type, method, constructor or field that is deprecated, from another top-level \
          type than the one that declares it. Uses inside the declaring type and inside deprecated declarations are \
          not reported, as with the compiler's own deprecation warnings. The message says whether the element is \
          deprecated for removal. This rule is typed, so it only runs when typed analysis is enabled.""")
      .option(OptionSpec.bool("include-for-removal-only", false, """
          Report only elements that are deprecated for removal, which will disappear in a future release, and \
          ignore ordinarily deprecated elements."""))
      .option(OptionSpec.stringList("allow", List.of(), """
          APIs whose use is allowed even though they are deprecated. Each entry is a type such as \
          "java.util.Date", a member such as "java.lang.Thread#stop" (any overload) or a member with a descriptor \
          such as "java.lang.Character#isSpace(char)"."""))
      .example(CodeExample.good("""
          import java.util.Objects;

          class Names {

            boolean same(String a, String b) {
              return Objects.equals(a, b);
            }
          }
          """))
      .example(CodeExample.bad("""
          class Clock {

            int year() {
              return new java.util.Date().getYear();
            }
          }
          """, "Date#getYear is deprecated."))
      .build();

  /** Creates the rule. */
  public DeprecatedUsageRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext ctx) {
    if (!ctx.typed() || ctx.elements().isEmpty() || ctx.types().isEmpty()) {
      return null;
    }
    ApiSet allowed = new ApiSet(ctx.options().stringList("allow"), ctx.elements().get(), ctx.types().get());
    return new Check(ctx, allowed, ctx.options().bool("include-for-removal-only"));
  }

  private static final class Check extends UseCheck {

    private final ApiSet allowed;
    private final boolean removalOnly;

    Check(RuleContext ctx, ApiSet allowed, boolean removalOnly) {
      super(ctx);
      this.allowed = allowed;
      this.removalOnly = removalOnly;
    }

    @Override
    void use(Element used, Supplier<@Nullable TypeMirror> receiver, TreePath path) {
      if (!elements.isDeprecated(used)) {
        return;
      }
      boolean removal = forRemoval(used);
      if (removalOnly && !removal) {
        return;
      }
      TypeElement home = enclosingType(path);
      if (home != null && outermost(home).equals(outermost(used))) {
        return;
      }
      if (insideDeprecated(path) || (!allowed.isEmpty() && allowed.match(used, receiver) != null)) {
        return;
      }
      String name = ApiSet.describe(used, types);
      report(removal ? "'" + name + "' is deprecated and marked for removal; replace it before it disappears."
          : "'" + name + "' is deprecated; use its replacement instead.", path);
    }

    private boolean insideDeprecated(TreePath path) {
      for (TreePath p = path.getParentPath(); p != null; p = p.getParentPath()) {
        Tree leaf = p.getLeaf();
        if ((leaf instanceof ClassTree || leaf instanceof MethodTree || leaf instanceof VariableTree)
            && trees.getElement(p) instanceof Element element && elements.isDeprecated(element)) {
          return true;
        }
      }
      return false;
    }

    private static Element outermost(Element element) {
      Element current = element;
      while (true) {
        Element owner = current.getEnclosingElement();
        if (owner == null || owner.getKind() == ElementKind.PACKAGE || owner.getKind() == ElementKind.MODULE) {
          return current;
        }
        current = owner;
      }
    }

    private static boolean forRemoval(Element element) {
      for (AnnotationMirror mirror : element.getAnnotationMirrors()) {
        if (!((TypeElement) mirror.getAnnotationType().asElement()).getQualifiedName()
            .contentEquals("java.lang.Deprecated")) {
          continue;
        }
        for (var entry : mirror.getElementValues().entrySet()) {
          AnnotationValue value = entry.getValue();
          if (entry.getKey().getSimpleName().contentEquals("forRemoval") && Boolean.TRUE.equals(value.getValue())) {
            return true;
          }
        }
      }
      return false;
    }
  }
}
