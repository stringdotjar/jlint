/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.performance;

import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.util.TreeScanner;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Glob;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionProblem;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Reports the use of reflection.
 *
 * <p>Reflection looks things up by name while the program runs. That is slow, hides code from tools that shrink or
 * precompile a program (ahead-of-time compilers, minifiers, native images), and breaks quietly when a name changes.
 * Think of it as asking a stranger to find a book by its title instead of walking to the shelf yourself.
 *
 * <p>The rule reports imports of {@code java.lang.reflect}, uses of its types by their full name, and calls it can
 * recognize without type information: {@code Class.forName}, the {@code getDeclared...} family, {@code getMethod},
 * {@code getField}, {@code getConstructor} and their plural forms (on a class literal or a {@code getClass()} call,
 * or with literal arguments that name the member), {@code setAccessible}, {@code MethodHandles.lookup()} and the
 * {@code find...} methods of a lookup. Files that match a pattern in {@code allow-in} are skipped. There is no fix.
 */
public final class NoReflectionRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "no-reflection";

  private static final Set<String> DECLARED = Set.of("getDeclaredMethod", "getDeclaredMethods", "getDeclaredField",
      "getDeclaredFields", "getDeclaredConstructor", "getDeclaredConstructors", "getDeclaredClasses",
      "getEnclosingMethod");

  private static final Set<String> MEMBERS = Set.of("getMethod", "getMethods", "getField", "getFields",
      "getConstructor", "getConstructors");

  private static final Set<String> NAMED = Set.of("getMethod", "getField");

  private static final Set<String> FINDERS = Set.of("findVirtual", "findStatic", "findConstructor", "findGetter",
      "findSetter", "findStaticGetter", "findStaticSetter", "findVarHandle", "findStaticVarHandle", "findClass",
      "findSpecial", "unreflect", "unreflectGetter", "unreflectSetter", "unreflectConstructor");

  private static final String PACKAGE = "java.lang.reflect";

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.PERFORMANCE)
      .tier(Tier.SYNTAX)
      .level(Level.OFF)
      .summary("Reports imports and calls that use reflection.")
      .description("""
          Reflection is slow, breaks on platforms that compile ahead of time or shrink code, and fails silently when \
          names change. The rule reports imports of java.lang.reflect, uses of its types, Class.forName, the \
          getDeclared family, getMethod, getField, getConstructor, setAccessible and method handle lookups. It is \
          off in the presets because many projects need reflection somewhere; turn it on and list the exceptions \
          in allow-in. There is no fix.""")
      .option(OptionSpec.stringList("allow-in", List.of(), """
          Glob patterns of files that may use reflection, such as "**/plugin/**"."""))
      .example(CodeExample.good("""
          class Names {

            String name(Object value) {
              return value.toString();
            }
          }
          """))
      .example(CodeExample.bad("""
          import java.lang.reflect.Method;

          class Names {

            Object call(Object target) throws Exception {
              Method method = target.getClass().getDeclaredMethod("run");
              return method.invoke(target);
            }
          }
          """, "Both the import and the lookup use reflection."))
      .build();

  /** Creates the rule. */
  public NoReflectionRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public List<OptionProblem> validate(RuleOptions options) {
    return OptionProblem.invalidGlobs("allow-in", options.stringList("allow-in"));
  }

  @Override
  public @Nullable FileCheck start(RuleContext ctx) {
    if (Glob.matchesAny(ctx.options().stringList("allow-in"), ctx.file())) {
      return null;
    }
    return new FileCheck() {
      @Override
      public void finish() {
        new TreeScanner<Void, Void>() {
          @Override
          public Void visitImport(ImportTree node, Void unused) {
            String name = node.getQualifiedIdentifier().toString();
            if (name.equals(PACKAGE) || name.startsWith(PACKAGE + ".")) {
              ctx.report("Reflection is not allowed: import of '" + name + "'.", node);
            }
            return null;
          }

          @Override
          public Void visitMemberSelect(MemberSelectTree node, Void unused) {
            if (node.getExpression().toString().equals(PACKAGE)) {
              ctx.report("Reflection is not allowed: type '" + node + "'.", node);
              return null;
            }
            return super.visitMemberSelect(node, unused);
          }

          @Override
          public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
            String problem = problem(node);
            if (problem != null) {
              ctx.report("Reflection is not allowed: " + problem + ".", node);
            }
            return super.visitMethodInvocation(node, unused);
          }
        }.scan(ctx.compilationUnit(), null);
      }
    };
  }

  private static @Nullable String problem(MethodInvocationTree call) {
    if (!(call.getMethodSelect() instanceof MemberSelectTree select)) {
      return null;
    }
    String name = select.getIdentifier().toString();
    String owner = select.getExpression().toString();
    if (name.equals("forName") && (owner.equals("Class") || owner.equals("java.lang.Class"))) {
      return "call to 'Class.forName'";
    }
    if (name.equals("lookup") && (owner.equals("MethodHandles") || owner.equals("java.lang.invoke.MethodHandles"))) {
      return "call to 'MethodHandles.lookup'";
    }
    if (DECLARED.contains(name) || name.equals("setAccessible") || name.equals("trySetAccessible")) {
      return "call to '" + name + "'";
    }
    if (FINDERS.contains(name) && !isLookup(select.getExpression())) {
      return "method handle lookup with '" + name + "'";
    }
    if (MEMBERS.contains(name) && (isClassValue(select.getExpression()) || namesMember(name, call))) {
      return "call to '" + name + "'";
    }
    return null;
  }

  private static boolean isLookup(ExpressionTree expression) {
    return expression instanceof MethodInvocationTree call && call.getMethodSelect() instanceof MemberSelectTree select
        && select.getIdentifier().contentEquals("lookup");
  }

  private static boolean isClassValue(ExpressionTree expression) {
    if (expression instanceof MemberSelectTree select) {
      return select.getIdentifier().contentEquals("class");
    }
    return expression instanceof MethodInvocationTree call && call.getMethodSelect() instanceof MemberSelectTree select
        && (select.getIdentifier().contentEquals("getClass") || select.getIdentifier().contentEquals("forName"));
  }

  private static boolean namesMember(String name, MethodInvocationTree call) {
    List<? extends ExpressionTree> args = call.getArguments();
    if (NAMED.contains(name)) {
      return !args.isEmpty() && args.getFirst() instanceof LiteralTree literal && literal.getValue() instanceof String;
    }
    if (args.isEmpty()) {
      return false;
    }
    for (ExpressionTree arg : args) {
      if (!(arg instanceof MemberSelectTree select && select.getIdentifier().contentEquals("class"))) {
        return false;
      }
    }
    return true;
  }
}
