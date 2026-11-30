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
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Reports method names in comments that are written without parentheses. */
final class MethodParens implements Rule {

  private static final Set<String> CUES = Set.of("call", "calls", "calling", "called", "invoke", "invokes",
      "invoking", "see", "via", "using");

  private static final Set<String> TRAILING_CUES = Set.of("method", "methods", "call", "calls");

  private static final Pattern BEFORE = Pattern.compile("(\\p{L}+)[\\s,:;]*$");

  private static final Pattern AFTER = Pattern.compile("\\s+(\\p{L}+)");

  static final RuleMeta META = RuleMeta.builder("method-parens")
      .category(Category.DOCS)
      .level(Level.INFO)
      .summary("Method names in comments should be written with parentheses.")
      .description("""
          When a comment names a method, writing scan() instead of scan tells the reader at a glance that it is a \
          method and not a variable. This rule collects the methods declared in the same file and reports a word \
          in a comment that is exactly one of those names but has no parentheses after it.

          The rule is conservative. A name is ignored when it is also the name of a field, parameter, local \
          variable or type in the file, when it is shorter than two characters, or when it is listed in ignore. \
          Text in code spans, links and inline code tags is never reported. Names that are part of a longer dotted \
          or hyphenated word are skipped as well.

          A plain word is only reported when the text clearly refers to the method. That is the case when the \
          name is made of several words (camelCase, or with a digit or underscore), when a cue word comes right \
          before it (call, calls, calling, invoke, see, via, using) or when it is followed by method or call. \
          Ordinary prose that happens to use the same word is left alone. The kinds option picks the comments \
          that are checked: line for // comments, block for other block comments and doc for documentation \
          comments. Documentation comments are off by default because they are full of ordinary prose.""")
      .option(OptionSpec.stringList("kinds", List.of("line", "block"),
          "The comments to check: line, block and doc."))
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
    Set<String> kinds = new HashSet<>();
    for (String kind : context.options().stringList("kinds")) {
      kinds.add(kind.strip().toLowerCase(Locale.ROOT));
    }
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
          if (name.length() >= 2 && !name.equals("<init>") && !others.contains(name) && !ignored.contains(name)) {
            names.add(name);
          }
        }
        if (names.isEmpty()) {
          return;
        }
        Docs docs = new Docs(context);
        Pattern word = Pattern.compile("[\\p{L}_$][\\p{L}\\p{N}_$]*");
        for (Prose prose : context.prose()) {
          if (!kinds.contains(kindOf(prose.kind()))) {
            continue;
          }
          Matcher m = word.matcher(prose.text());
          while (m.find()) {
            if (names.contains(m.group()) && bare(prose.text(), m.start(), m.end())
                && referring(prose.text(), m.group(), m.start(), m.end())) {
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

  private static String kindOf(ProseKind kind) {
    return switch (kind) {
      case LINE_COMMENT -> "line";
      case BLOCK_COMMENT -> "block";
      default -> "doc";
    };
  }

  private static boolean referring(String text, String name, int start, int end) {
    if (compound(name)) {
      return true;
    }
    Matcher before = BEFORE.matcher(text.substring(0, start));
    if (before.find() && CUES.contains(before.group(1).toLowerCase(Locale.ROOT))) {
      return true;
    }
    Matcher after = AFTER.matcher(text.substring(end));
    return after.lookingAt() && TRAILING_CUES.contains(after.group(1).toLowerCase(Locale.ROOT));
  }

  private static boolean compound(String name) {
    for (int i = 0; i < name.length(); i++) {
      char c = name.charAt(i);
      if (i > 0 && Character.isUpperCase(c) || Character.isDigit(c) || c == '_') {
        return true;
      }
    }
    return false;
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
