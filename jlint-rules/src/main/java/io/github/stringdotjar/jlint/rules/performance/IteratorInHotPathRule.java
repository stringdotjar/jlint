/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.performance;

import com.sun.source.tree.ArrayAccessTree;
import com.sun.source.tree.ArrayTypeTree;
import com.sun.source.tree.EnhancedForLoopTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreeScanner;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Reports enhanced for loops over collections in code that runs over and over.
 *
 * <p>An enhanced for loop over an array compiles to a plain index loop, but over any other {@code Iterable} it asks
 * the collection for an iterator object first. That object is garbage after every loop, which adds up when the loop
 * itself sits in a hot place. Think of walking through a hallway: an indexed loop just counts doors, while an iterator
 * hires a guide every time you enter.
 *
 * <p>Hot code is defined as in {@code hot-path-allocation}: loop bodies, plus the bodies of methods listed in
 * {@code methods} or marked with an annotation from {@code annotations}. Without types the rule guesses what is
 * iterated: an array is assumed when the expression is a name declared somewhere in the file with an array type,
 * a {@code new} array, a cast to an array type, an array element, or a call to {@code clone()}, {@code toCharArray()},
 * {@code getBytes()}, {@code split(...)}, {@code toArray()} or {@code values()} on a capitalized type name. Anything
 * else is assumed to be an iterator, except that a name declared both as an array and as something else is given the
 * benefit of the doubt. There is no fix.
 */
public final class IteratorInHotPathRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "iterator-in-hot-path";

  private static final Set<String> ARRAY_CALLS = Set.of("clone", "toCharArray", "getBytes", "split", "toArray");

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.PERFORMANCE)
      .tier(Tier.SYNTAX)
      .level(Level.OFF)
      .summary("Reports enhanced for loops over collections in hot code.")
      .description("""
          Looping over a collection with for-each creates an iterator object each time the loop starts. In code \
          that runs many times per second, such as inside another loop or in a method named in the methods option, \
          prefer an indexed loop. Arrays are fine, because for-each over an array is an index loop. The rule has no \
          type information, so it guesses which expressions are arrays; see the description of the checks for the \
          exact guess. It is off in the presets because most loops are not performance critical. There is no fix.""")
      .option(HotScanner.methodsOption())
      .option(HotScanner.annotationsOption())
      .example(CodeExample.good("""
          import java.util.List;

          class Summer {

            int sum(List<Integer> values, int[] extra) {
              int total = 0;
              for (int value : values) {
                total += value;
              }
              for (int i = 0; i < values.size(); i++) {
                for (int e : extra) {
                  total += e + values.get(i);
                }
              }
              return total;
            }
          }
          """, "The first loop runs once, and the inner loop goes over an array."))
      .example(CodeExample.bad("""
          import java.util.List;

          class Summer {

            int sum(int[][] grid, List<Integer> extras) {
              int total = 0;
              for (int[] row : grid) {
                for (int extra : extras) {
                  total += extra + row.length;
                }
              }
              return total;
            }
          }
          """, "The inner loop creates an iterator for every row."))
      .build();

  /** Creates the rule. */
  public IteratorInHotPathRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public FileCheck start(RuleContext ctx) {
    return new FileCheck() {
      @Override
      public void finish() {
        Set<String> arrays = new HashSet<>();
        new TreeScanner<Void, Void>() {
          @Override
          public Void visitVariable(VariableTree node, Void unused) {
            if (node.getType() instanceof ArrayTypeTree) {
              arrays.add(node.getName().toString());
            }
            return super.visitVariable(node, unused);
          }
        }.scan(ctx.compilationUnit(), null);
        new HotScanner(ctx) {
          @Override
          void enhancedFor(EnhancedForLoopTree node) {
            if (hot() != null && !isArray(node.getExpression(), arrays)) {
              ctx.report("Enhanced for loop creates an iterator in hot code (" + hot() + ").", node.getExpression());
            }
          }
        }.scan(ctx.compilationUnit(), null);
      }
    };
  }

  private static boolean isArray(ExpressionTree expression, Set<String> arrays) {
    return switch (expression) {
      case ParenthesizedTree parens -> isArray(parens.getExpression(), arrays);
      case NewArrayTree _, ArrayAccessTree _ -> true;
      case TypeCastTree cast -> cast.getType() instanceof ArrayTypeTree;
      case IdentifierTree id -> arrays.contains(id.getName().toString());
      case MemberSelectTree select -> arrays.contains(select.getIdentifier().toString());
      case MethodInvocationTree call -> isArrayCall(call);
      default -> false;
    };
  }

  private static boolean isArrayCall(MethodInvocationTree call) {
    if (!(call.getMethodSelect() instanceof MemberSelectTree select)) {
      return false;
    }
    String name = select.getIdentifier().toString();
    if (ARRAY_CALLS.contains(name)) {
      return true;
    }
    return name.equals("values") && select.getExpression() instanceof IdentifierTree owner
        && Character.isUpperCase(owner.getName().charAt(0)) && !owner.getName().toString().equals(
            owner.getName().toString().toUpperCase(Locale.ROOT));
  }
}
