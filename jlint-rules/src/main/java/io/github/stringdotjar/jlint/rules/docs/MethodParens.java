/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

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
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Reports method names in comments that are written without parentheses. */
final class MethodParens implements Rule {

  static final RuleMeta META = RuleMeta.builder("method-parens")
      .category(Category.DOCS)
      .level(Level.INFO)
      .summary("Method names in comments should be written with parentheses.")
      .description("""
          When a comment names a method, writing scan() instead of scan tells the reader at a glance that it is a \
          method and not a variable. This rule collects the methods declared in the same file and reports a word \
          in a comment that is exactly one of those names but has no parentheses after it.

          The rule is conservative. A name is ignored when it is also the name of a field, parameter, local \
          variable or type in the file, when it is shorter than two characters, when it is an ordinary English word \
          such as "name" or "size", or when it is listed in ignore. Text in code spans, links and inline code tags \
          is never reported. Names that are part of a longer dotted or hyphenated word are skipped as well.""")
      .option(OptionSpec.stringList("ignore", List.of(), "Method names that are never reported."))
      .example(CodeExample.good("""
          class Engine {
            // Calls ignite() once per frame.
            void ignite() {}
          }
          """))
      .example(CodeExample.bad("""
          class Engine {
            // Calls ignite once per frame.
            void ignite() {}
          }
          """))
      .build();

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext context) {
    Set<String> ignored = new HashSet<>(context.options().stringList("ignore"));
    return new FileCheck() {
      private final Set<String> methods = new HashSet<>();
      private final Set<String> others = new HashSet<>();

      @Override
      public Set<Tree.Kind> kinds() {
        return Decls.DECLARATIONS;
      }

      @Override
      public void enter(TreePath path) {
        switch (path.getLeaf()) {
          case MethodTree method -> {
            methods.add(method.getName().toString());
            for (VariableTree parameter : method.getParameters()) {
              others.add(parameter.getName().toString());
            }
          }
          case VariableTree variable -> others.add(variable.getName().toString());
          case ClassTree type -> others.add(type.getSimpleName().toString());
          default -> {}
        }
      }

      @Override
      public void finish() {
        Set<String> names = new HashSet<>();
        for (String name : methods) {
          if (name.length() >= 2 && !name.equals("<init>") && !others.contains(name) && !ignored.contains(name)
              && !StopWords.contains(name)) {
            names.add(name);
          }
        }
        if (names.isEmpty()) {
          return;
        }
        Docs docs = new Docs(context);
        Pattern word = Pattern.compile("[\\p{L}_$][\\p{L}\\p{N}_$]*");
        for (Prose prose : context.prose()) {
          Matcher m = word.matcher(prose.text());
          while (m.find()) {
            if (names.contains(m.group()) && bare(prose.text(), m.start(), m.end())) {
              int start = prose.sourceStart(m.start());
              int end = prose.sourceEnd(m.end());
              if (end - start == m.end() - m.start() && !docs.guarded(start, end)) {
                context.report("Write the method name as '" + m.group() + "()' with parentheses.", start, end);
              }
            }
          }
        }
      }
    };
  }

  private static boolean bare(String text, int start, int end) {
    if (end < text.length()) {
      char after = text.charAt(end);
      if (after == '(' || after == '.' && end + 1 < text.length() && Character.isLetter(text.charAt(end + 1))
          || after == '-' && end + 1 < text.length() && Character.isLetter(text.charAt(end + 1))) {
        return false;
      }
    }
    if (start > 0) {
      char before = text.charAt(start - 1);
      return before != '.' && before != '-' && before != '#' && before != '@' && before != '/';
    }
    return true;
  }
}
