/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.code;

import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Requires every variable to be declared in a statement of its own, so {@code int a, b;} becomes two lines.
 *
 * <p>When several variables share one declaration it is easy to overlook one of them, to misread which ones have an
 * initializer, or to mix up types in forms such as {@code int a, b[];}. One declaration per variable reads like a
 * list with one item per line.
 *
 * <p>The option {@code allow-for-init} (on by default) permits {@code for (int i = 0, n = size; i < n; i++)},
 * because a loop header cannot hold separate statements.
 *
 * <p>The fix splits a declaration of fields or local variables into separate statements. It is skipped when the
 * declaration has comments between its variables or uses the C-style array form such as {@code int a[]}.
 */
public final class OneVarPerDeclarationRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "one-var-per-declaration";

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STYLE)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.WARN)
      .summary("Requires each variable to be declared in its own statement.")
      .description("""
          Declaring several variables in one statement, as in int a, b = 2;, hides which variables have a value and \
          makes types hard to read. The rule reports every declarator after the first one in a declaration of \
          fields or local variables. The fix splits the declaration into one statement per variable.""")
      .option(OptionSpec.bool("allow-for-init", true, """
          Whether a for loop may declare several variables in its initializer, as in \
          "for (int i = 0, n = size; i < n; i++)"."""))
      .example(CodeExample.good("""
          class Point {

            private int x;
            private int y;

            int sum() {
              int total = x;
              total += y;
              return total;
            }
          }
          """))
      .example(CodeExample.good("""
          class Loops {

            void run(int size) {
              for (int i = 0, n = size; i < n; i++) {
                System.out.println(i);
              }
            }
          }
          """, "A for loop header may declare several variables by default."))
      .example(CodeExample.bad("""
          class Point {

            private int x, y;
          }
          """, "Declare x and y separately."))
      .example(CodeExample.bad("""
          class Counter {

            int run() {
              int count = 0, limit = 10;
              return count + limit;
            }
          }
          """))
      .build();

  /** Creates the rule. */
  public OneVarPerDeclarationRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public FileCheck start(RuleContext ctx) {
    return new Check(ctx, ctx.options().bool("allow-for-init"));
  }

  private static final class Check implements FileCheck {

    private final RuleContext ctx;
    private final Map<Integer, List<Entry>> groups = new LinkedHashMap<>();
    private final boolean allowForInit;

    Check(RuleContext ctx, boolean allowForInit) {
      this.ctx = ctx;
      this.allowForInit = allowForInit;
    }

    @Override
    public Set<Tree.Kind> kinds() {
      return Set.of(Tree.Kind.VARIABLE);
    }

    @Override
    public void enter(TreePath path) {
      VariableTree variable = (VariableTree) path.getLeaf();
      int start = Declarations.start(ctx, variable);
      if (start < 0 || Declarations.end(ctx, variable) < 0 || !Declarations.isNamed(variable)) {
        return;
      }
      Tree parent = path.getParentPath().getLeaf();
      if (allowForInit && parent.getKind() == Tree.Kind.FOR_LOOP) {
        return;
      }
      groups.computeIfAbsent(start, _ -> new ArrayList<>(1)).add(new Entry(variable, parent));
    }

    @Override
    public void finish() {
      for (List<Entry> group : groups.values()) {
        if (group.size() < 2) {
          continue;
        }
        Fix fix = fix(group);
        for (int i = 1; i < group.size(); i++) {
          VariableTree variable = group.get(i).variable();
          int name = Declarations.variableName(ctx, variable);
          int start = name < 0 ? Declarations.start(ctx, variable) : name;
          int end = declaratorEnd(variable);
          ctx.report("Declare the variable '" + variable.getName() + "' in its own statement.", start,
              Math.max(start, end), i == 1 ? fix : null);
        }
      }
    }

    private int declaratorEnd(VariableTree variable) {
      String s = ctx.source();
      int end = Declarations.end(ctx, variable);
      if (end > 0 && (s.charAt(end - 1) == ';' || s.charAt(end - 1) == ',')) {
        end--;
      }
      while (end > 0 && Character.isWhitespace(s.charAt(end - 1))) {
        end--;
      }
      return end;
    }

    private @Nullable Fix fix(List<Entry> group) {
      String s = ctx.source();
      Tree parent = group.getFirst().parent();
      boolean statementList = Declarations.isType(parent) || parent.getKind() == Tree.Kind.BLOCK
          || parent.getKind() == Tree.Kind.CASE;
      VariableTree first = group.getFirst().variable();
      int groupStart = Declarations.start(ctx, first);
      int firstName = Declarations.variableName(ctx, first);
      int last = Declarations.end(ctx, group.getLast().variable());
      if (!statementList || firstName < 0 || s.charAt(last - 1) != ';') {
        return null;
      }
      Tree type = first.getType();
      int typeEnd = type == null ? -1 : Declarations.end(ctx, type);
      List<String> declarators = new ArrayList<>();
      for (int i = 0; i < group.size(); i++) {
        VariableTree variable = group.get(i).variable();
        Tree variableType = variable.getType();
        int variableTypeEnd = variableType == null ? -1 : Declarations.end(ctx, variableType);
        int name = Declarations.variableName(ctx, variable);
        int end = declaratorEnd(variable);
        if (name < 0 || variableTypeEnd != typeEnd || variableTypeEnd > name) {
          return null;
        }
        String closing = s.substring(end, Declarations.end(ctx, variable)).strip();
        if (!closing.equals(",") && !closing.equals(";")) {
          return null;
        }
        if (i + 1 < group.size()) {
          int next = Declarations.variableName(ctx, group.get(i + 1).variable());
          if (next < 0 || !s.substring(Declarations.end(ctx, variable), next).isBlank()) {
            return null;
          }
        }
        declarators.add(s.substring(name, end));
      }
      String prefix = s.substring(groupStart, firstName);
      String indent = Source.indent(s, groupStart);
      StringBuilder text = new StringBuilder(declarators.getFirst()).append(';');
      for (int i = 1; i < declarators.size(); i++) {
        text.append('\n').append(indent).append(prefix).append(declarators.get(i)).append(';');
      }
      return Fix.of("Split the declaration into one statement per variable.",
          TextEdit.replace(firstName, last, text.toString()));
    }
  }

  private record Entry(VariableTree variable, Tree parent) {}
}
