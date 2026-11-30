/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Plurals;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks that overloads sit next to each other and go from the fewest parameters to the most.
 *
 * <p>Think of a dictionary: every sense of a word is listed under that word, from the simplest to the most detailed.
 * Methods with the same name (and constructors, which are compared only with each other) should be written the same
 * way, so a reader finds every overload in one place and sees the simplest one first. Overloads with the same number
 * of parameters keep their source order.
 *
 * <p>There is no fix, because moving methods around is a design decision.
 */
public final class OverloadOrderRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "overload-order";

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STRUCTURE)
      .tier(Tier.SYNTAX)
      .level(Level.OFF)
      .summary("Requires overloads to appear together, ordered by parameter count.")
      .description("""
          Methods with the same name, and constructors, are overloads. They must follow each other without another \
          member in between, and their parameter counts must not decrease from top to bottom. The rule is \
          opinionated, so the presets leave it off. It reports each overload that breaks either condition. There \
          is no fix.""")
      .example(CodeExample.good("""
          class Printer {

            void print() {}

            void print(String text) {}

            void print(String text, int copies) {}

            void flush() {}
          }
          """))
      .example(CodeExample.bad("""
          class Printer {

            void print(String text, int copies) {}

            void print() {}
          }
          """, "The overload with fewer parameters should come first."))
      .example(CodeExample.bad("""
          class Printer {

            void print() {}

            void flush() {}

            void print(String text) {}
          }
          """, "The overloads of print are separated by another method."))
      .build();

  /** Creates the rule. */
  public OverloadOrderRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public FileCheck start(RuleContext ctx) {
    return new FileCheck() {
      @Override
      public Set<Tree.Kind> kinds() {
        return Members.TYPES;
      }

      @Override
      public void enter(TreePath path) {
        ClassTree type = (ClassTree) path.getLeaf();
        Map<String, Integer> lastIndex = new HashMap<>();
        Map<String, Integer> lastCount = new HashMap<>();
        List<? extends Tree> members = type.getMembers();
        for (int i = 0; i < members.size(); i++) {
          if (!(members.get(i) instanceof MethodTree method) || ctx.isGenerated(method)) {
            continue;
          }
          boolean constructor = method.getName().contentEquals("<init>");
          String key = constructor ? "<init>" : method.getName().toString();
          String label = constructor ? "constructor" : "method '" + key + "'";
          int count = method.getParameters().size();
          Integer previous = lastIndex.get(key);
          if (previous != null && previous != i - 1) {
            ctx.report("Overloads of " + label + " should be next to each other.", method);
          } else if (previous != null && count < lastCount.get(key)) {
            ctx.report("Overload of " + label + " with " + Plurals.count(count, "parameter")
                + " should come before the one with " + lastCount.get(key) + ".", method);
          }
          lastIndex.put(key, i);
          lastCount.merge(key, count, Math::max);
        }
      }
    };
  }
}
