/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import com.sun.source.tree.DoWhileLoopTree;
import com.sun.source.tree.EnhancedForLoopTree;
import com.sun.source.tree.ForLoopTree;
import com.sun.source.tree.IfTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.WhileLoopTree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Requires braces around the body of {@code if}, {@code else}, {@code for}, {@code while} and {@code do} statements.
 *
 * <p>Without braces, adding a second statement to the body looks like it belongs to the condition but is actually
 * run every time. This is a classic source of bugs: indentation suggests one thing and the compiler does another.
 * Braces make the structure explicit, so the code means what it looks like.
 *
 * <p>An {@code else if} chain is fine, because the {@code if} after {@code else} is the whole body. Two options
 * relax the rule: {@code allow-single-line-if} lets a whole {@code if} statement stay braceless when it fits on one
 * line, and {@code allow-empty-loop-body} lets a loop such as {@code while (poll());} keep its bare semicolon.
 *
 * <p>The fix adds the braces. It is only offered when the header of the statement ends in a plain closing
 * parenthesis, {@code else} or {@code do}, with no comment in between.
 */
public final class NeedBracesRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "need-braces";

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STYLE)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.WARN)
      .summary("Requires braces around the bodies of if, else, for, while and do statements.")
      .description("""
          A statement body without braces is easy to break: adding a second line to it silently moves that line \
          outside of the condition or loop. The rule reports every body that is not a block. An else directly \
          followed by an if is accepted, so else-if chains stay flat. The fix wraps the body in braces.""")
      .option(OptionSpec.bool("allow-single-line-if", false, """
          Whether an if statement (including its else part) that fits on a single line may omit the braces, as in \
          "if (done) return;"."""))
      .option(OptionSpec.bool("allow-empty-loop-body", false, """
          Whether a for or while loop may have an empty body written as a single semicolon, as in \
          "while (queue.poll() != null);"."""))
      .example(CodeExample.good("""
          class Walker {

            int walk(int[] steps) {
              int total = 0;
              for (int step : steps) {
                if (step > 0) {
                  total += step;
                } else if (step < 0) {
                  total -= step;
                }
              }
              return total;
            }
          }
          """))
      .example(CodeExample.bad("""
          class Walker {

            int walk(int[] steps) {
              int total = 0;
              for (int step : steps)
                total += step;
              return total;
            }
          }
          """, "Put the loop body in braces."))
      .example(CodeExample.bad("""
          class Walker {

            boolean check(int value) {
              if (value > 0) return true;
              else return false;
            }
          }
          """, "Both the if body and the else body need braces."))
      .build();

  /** Creates the rule. */
  public NeedBracesRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public FileCheck start(RuleContext ctx) {
    return new Check(ctx, ctx.options().bool("allow-single-line-if"), ctx.options().bool("allow-empty-loop-body"));
  }

  private static final class Check implements FileCheck {

    private final RuleContext ctx;
    private final boolean singleLineIf;
    private final boolean emptyLoop;

    Check(RuleContext ctx, boolean singleLineIf, boolean emptyLoop) {
      this.ctx = ctx;
      this.singleLineIf = singleLineIf;
      this.emptyLoop = emptyLoop;
    }

    @Override
    public Set<Tree.Kind> kinds() {
      return Set.of(Tree.Kind.IF, Tree.Kind.FOR_LOOP, Tree.Kind.ENHANCED_FOR_LOOP, Tree.Kind.WHILE_LOOP,
          Tree.Kind.DO_WHILE_LOOP);
    }

    @Override
    public void enter(TreePath path) {
      switch (path.getLeaf()) {
        case IfTree tree -> ifStatement(tree);
        case ForLoopTree tree -> loop("for", tree.getStatement());
        case EnhancedForLoopTree tree -> loop("for", tree.getStatement());
        case WhileLoopTree tree -> loop("while", tree.getStatement());
        case DoWhileLoopTree tree -> loop("do", tree.getStatement());
        default -> {}
      }
    }

    private void ifStatement(IfTree tree) {
      if (singleLineIf && ctx.lines().line(ctx.startOf(tree)) == ctx.lines().line(ctx.endOf(tree) - 1)) {
        return;
      }
      body("if", tree.getThenStatement());
      StatementTree otherwise = tree.getElseStatement();
      if (otherwise != null && otherwise.getKind() != Tree.Kind.IF) {
        body("else", otherwise);
      }
    }

    private void loop(String keyword, StatementTree body) {
      if (emptyLoop && body.getKind() == Tree.Kind.EMPTY_STATEMENT) {
        return;
      }
      body(keyword, body);
    }

    private void body(String keyword, StatementTree body) {
      if (body.getKind() == Tree.Kind.BLOCK) {
        return;
      }
      String what = keyword.equals("for") || keyword.equals("while") || keyword.equals("do")
          ? "the '" + keyword + "' loop" : "'" + keyword + "'";
      String message = body.getKind() == Tree.Kind.EMPTY_STATEMENT
          ? "The body of " + what + " is an empty statement; use an empty block {} instead."
          : "The body of " + what + " needs braces.";
      ctx.report(message, body, fix(body));
    }

    private @Nullable Fix fix(StatementTree body) {
      String s = ctx.source();
      int start = ctx.startOf(body);
      int end = ctx.endOf(body);
      if (body.getKind() == Tree.Kind.EMPTY_STATEMENT) {
        String text = start > 0 && s.charAt(start - 1) == ')' ? " {}" : "{}";
        return Fix.of("Replace the empty statement with an empty block.", TextEdit.replace(start, end, text));
      }
      int header = start;
      while (header > 0 && Character.isWhitespace(s.charAt(header - 1))) {
        header--;
      }
      boolean plainHeader = header > 0 && (s.charAt(header - 1) == ')' || Source.endsWithWord(s, header, "else")
          || Source.endsWithWord(s, header, "do"));
      if (!plainHeader) {
        return null;
      }
      boolean sameLine = s.indexOf('\n', header) < 0 || s.indexOf('\n', header) >= start;
      List<TextEdit> edits;
      if (sameLine) {
        edits = List.of(TextEdit.insert(start, "{ "), TextEdit.insert(end, " }"));
      } else {
        String indent = Source.indent(s, header - 1);
        edits = List.of(TextEdit.insert(header, " {"), TextEdit.insert(end, "\n" + indent + "}"));
      }
      return new Fix("Add braces around the body.", edits);
    }
  }
}
