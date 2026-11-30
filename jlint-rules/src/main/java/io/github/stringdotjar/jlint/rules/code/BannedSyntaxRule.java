/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import com.sun.source.tree.CaseLabelTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.ConstantCaseLabelTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LabeledStatementTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.SwitchTree;
import com.sun.source.tree.Tree;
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
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Bans chosen language constructs, so a team can keep code to the subset of Java it wants to read.
 *
 * <p>Some constructs are legal but unwelcome in a given codebase, for example classic {@code case X:} labels that
 * fall through by accident. This rule lets you list the constructs to ban in the {@code constructs} option. It does
 * nothing until you list at least one, which is why it is off in the presets.
 *
 * <p>The constructs are defined by syntax alone:
 *
 * <ul>
 *   <li>{@code colon-case}: a {@code case} or {@code default} label that uses a colon, in a switch statement or a
 *       switch expression. The arrow form {@code case X ->} is not reported.
 *   <li>{@code labeled-statement}: a statement with a label, such as {@code outer: for (...)}.
 *   <li>{@code var}: a variable declared with {@code var}, including {@code var} lambda parameters.
 *   <li>{@code assert}: an {@code assert} statement.
 *   <li>{@code ternary}: any conditional expression {@code a ? b : c}.
 *   <li>{@code ternary-nesting}: a conditional expression nested anywhere inside another one (lambda bodies start
 *       a new context and do not count).
 *   <li>{@code string-switch}: a switch statement or expression with at least one string literal as a case label.
 *       Because the rule sees syntax only, a switch on a string that uses constants as labels is not detected.
 * </ul>
 */
public final class BannedSyntaxRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "banned-syntax";

  private static final Map<String, Object> EXAMPLE_OPTIONS = Map.of("constructs",
      List.of("colon-case", "labeled-statement", "var", "assert", "ternary-nesting", "string-switch"));

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STYLE)
      .tier(Tier.SYNTAX)
      .level(Level.OFF)
      .summary("Bans the language constructs listed in the constructs option.")
      .description("""
          Reports the language constructs that you list in the constructs option. Nothing is banned by default. \
          The available constructs are colon-case (classic case labels with a colon), labeled-statement, var, \
          assert, ternary (any conditional expression), ternary-nesting (a conditional expression inside another \
          one) and string-switch (a switch with a string literal as a case label).""")
      .option(OptionSpec.stringList("constructs", List.of(), """
          The constructs to ban. Allowed entries: colon-case, labeled-statement, var, assert, ternary, \
          ternary-nesting, string-switch."""))
      .example(CodeExample.good("""
          class Dispatcher {

            int code(int kind) {
              return switch (kind) {
                case 1 -> 10;
                case 2 -> 20;
                default -> 0;
              };
            }
          }
          """, "Arrow cases are fine.").with(EXAMPLE_OPTIONS))
      .example(CodeExample.bad("""
          class Dispatcher {

            int code(int kind, String name, boolean flag) {
              assert kind >= 0;
              var local = kind;
              outer:
              for (int i = 0; i < 3; i++) {
                break outer;
              }
              switch (name) {
                case "a":
                  local++;
                  break;
                default:
                  break;
              }
              int nested = flag ? (kind > 0 ? 1 : 2) : 3;
              return local + nested;
            }
          }
          """, "Each line shows one banned construct.").with(EXAMPLE_OPTIONS))
      .build();

  /** Creates the rule. */
  public BannedSyntaxRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public List<OptionProblem> validate(RuleOptions options) {
    return OptionProblem.collect(() -> parse(options));
  }

  @Override
  public @Nullable FileCheck start(RuleContext ctx) {
    EnumSet<Construct> banned = parse(ctx.options());
    return banned.isEmpty() ? null : new Check(ctx, banned);
  }

  private static EnumSet<Construct> parse(RuleOptions options) {
    EnumSet<Construct> banned = EnumSet.noneOf(Construct.class);
    for (String id : options.stringList("constructs")) {
      Construct found = null;
      for (Construct construct : Construct.values()) {
        if (construct.id().equals(id)) {
          found = construct;
        }
      }
      if (found == null) {
        List<String> known = new ArrayList<>();
        for (Construct construct : Construct.values()) {
          known.add(construct.id());
        }
        throw new OptionException("constructs",
            "Option 'constructs' of rule '" + ID + "' lists the unknown construct '" + id + "'. Known: " + known + ".");
      }
      banned.add(found);
    }
    return banned;
  }

  private static final class Check implements FileCheck {

    private final RuleContext ctx;
    private final EnumSet<Construct> banned;

    Check(RuleContext ctx, EnumSet<Construct> banned) {
      this.ctx = ctx;
      this.banned = banned;
    }

    @Override
    public Set<Tree.Kind> kinds() {
      Set<Tree.Kind> kinds = EnumSet.noneOf(Tree.Kind.class);
      for (Construct construct : banned) {
        switch (construct) {
          case COLON_CASE -> kinds.add(Tree.Kind.CASE);
          case LABELED_STATEMENT -> kinds.add(Tree.Kind.LABELED_STATEMENT);
          case VAR -> kinds.add(Tree.Kind.VARIABLE);
          case ASSERT -> kinds.add(Tree.Kind.ASSERT);
          case TERNARY, TERNARY_NESTING -> kinds.add(Tree.Kind.CONDITIONAL_EXPRESSION);
          case STRING_SWITCH -> {
            kinds.add(Tree.Kind.SWITCH);
            kinds.add(Tree.Kind.SWITCH_EXPRESSION);
          }
        }
      }
      return kinds;
    }

    @Override
    public void enter(TreePath path) {
      Tree leaf = path.getLeaf();
      switch (leaf) {
        case CaseTree tree -> {
          if (banned.contains(Construct.COLON_CASE) && tree.getCaseKind() == CaseTree.CaseKind.STATEMENT) {
            colonCase(tree);
          }
        }
        case LabeledStatementTree tree -> {
          int start = ctx.startOf(tree);
          ctx.report(Construct.LABELED_STATEMENT.message(), start, start + tree.getLabel().length());
        }
        case VariableTree tree -> variable(tree);
        case SwitchTree tree -> stringSwitch(tree, tree.getExpression(), tree.getCases());
        case SwitchExpressionTree tree -> stringSwitch(tree, tree.getExpression(), tree.getCases());
        default -> {
          if (leaf.getKind() == Tree.Kind.ASSERT) {
            int start = ctx.startOf(leaf);
            ctx.report(Construct.ASSERT.message(), start, start + "assert".length());
          } else if (leaf.getKind() == Tree.Kind.CONDITIONAL_EXPRESSION) {
            ternary(path);
          }
        }
      }
    }

    private void colonCase(CaseTree tree) {
      int end = ctx.startOf(tree);
      for (CaseLabelTree label : tree.getLabels()) {
        end = Math.max(end, ctx.endOf(label));
      }
      if (tree.getGuard() != null) {
        end = Math.max(end, ctx.endOf(tree.getGuard()));
      }
      ctx.report(Construct.COLON_CASE.message(), ctx.startOf(tree), end);
    }

    private void variable(VariableTree tree) {
      if (!banned.contains(Construct.VAR) || tree.getType() != null || Declarations.end(ctx, tree) < 0) {
        return;
      }
      String s = ctx.source();
      int modsEnd = Declarations.end(ctx, tree.getModifiers());
      int from = modsEnd >= 0 ? modsEnd : Declarations.start(ctx, tree);
      int word = Source.skipTrivia(s, from, s.length());
      int wordEnd = Source.identEnd(s, word, s.length());
      if (wordEnd - word != 3 || !s.startsWith("var", word)) {
        return;
      }
      int next = Source.skipTrivia(s, wordEnd, s.length());
      if (Source.identEnd(s, next, s.length()) > next) {
        ctx.report(Construct.VAR.message(), word, wordEnd);
      }
    }

    private void ternary(TreePath path) {
      if (banned.contains(Construct.TERNARY)) {
        ctx.report(Construct.TERNARY.message(), path.getLeaf());
      }
      if (banned.contains(Construct.TERNARY_NESTING)) {
        TreePath parent = path.getParentPath();
        while (parent != null && parent.getLeaf() instanceof ExpressionTree
            && parent.getLeaf().getKind() != Tree.Kind.LAMBDA_EXPRESSION) {
          if (parent.getLeaf().getKind() == Tree.Kind.CONDITIONAL_EXPRESSION) {
            ctx.report(Construct.TERNARY_NESTING.message(), path.getLeaf());
            return;
          }
          parent = parent.getParentPath();
        }
      }
    }

    private void stringSwitch(Tree tree, ExpressionTree selector, List<? extends CaseTree> cases) {
      if (!banned.contains(Construct.STRING_SWITCH)) {
        return;
      }
      for (CaseTree caseTree : cases) {
        for (CaseLabelTree label : caseTree.getLabels()) {
          if (label instanceof ConstantCaseLabelTree constant
              && constant.getConstantExpression().getKind() == Tree.Kind.STRING_LITERAL) {
            ctx.report(Construct.STRING_SWITCH.message(), ctx.startOf(tree), ctx.endOf(selector));
            return;
          }
        }
      }
    }
  }

  private enum Construct {
    COLON_CASE("Classic 'case' labels with a colon are banned; use the arrow form 'case X ->'."),
    LABELED_STATEMENT("Labeled statements are banned."),
    VAR("Declaring variables with 'var' is banned; write the type."),
    ASSERT("Assert statements are banned."),
    TERNARY("Conditional expressions (a ? b : c) are banned; use an if statement."),
    TERNARY_NESTING("Nested conditional expressions are banned; use an if statement."),
    STRING_SWITCH("Switching on strings is banned.");

    private final String message;

    Construct(String message) {
      this.message = message;
    }

    String id() {
      return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    String message() {
      return message;
    }
  }
}
