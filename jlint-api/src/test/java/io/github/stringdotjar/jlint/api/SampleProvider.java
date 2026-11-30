/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class SampleProvider implements RuleProvider {

  static final RuleMeta LITERALS = RuleMeta.builder("no-string-literals")
      .category(Category.STYLE)
      .summary("Flags string literals.")
      .build();

  static final RuleMeta NOTHING = RuleMeta.builder("does-nothing")
      .category(Category.STYLE)
      .summary("Does nothing.")
      .level(Level.OFF)
      .build();

  @Override
  public String id() {
    return "sample";
  }

  @Override
  public List<Rule> rules() {
    return List.of(new LiteralRule(), new NothingRule());
  }

  static final class LiteralRule implements Rule {

    @Override
    public RuleMeta meta() {
      return LITERALS;
    }

    @Override
    public FileCheck start(RuleContext context) {
      return new FileCheck() {
        @Override
        public Set<Tree.Kind> kinds() {
          return EnumSet.of(Tree.Kind.STRING_LITERAL);
        }

        @Override
        public void enter(TreePath path) {
          LiteralTree literal = (LiteralTree) path.getLeaf();
          context.report("String literal " + literal.getValue() + ".", literal);
        }
      };
    }
  }

  static final class NothingRule implements Rule {

    @Override
    public RuleMeta meta() {
      return NOTHING;
    }

    @Override
    public @Nullable FileCheck start(RuleContext context) {
      return null;
    }
  }
}
