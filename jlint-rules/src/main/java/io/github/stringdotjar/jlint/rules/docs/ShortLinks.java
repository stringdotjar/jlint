/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionProblem;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.doc.DocComment;
import io.github.stringdotjar.jlint.doc.LinkRef;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Reports links in documentation comments that use fully qualified class names. */
final class ShortLinks implements Rule {

  static final RuleMeta META = RuleMeta.builder("short-links")
      .category(Category.DOCS)
      .level(Level.WARN)
      .summary("Links in documentation comments must use simple names instead of qualified names.")
      .description("""
          A link such as {@link java.util.List} is long and noisy in source code. Import the type and write \
          {@link List} instead. This rule checks {@link} and {@linkplain} tags, @see references and Markdown \
          reference links such as [java.util.List]. It has no automatic fix, because the right fix usually needs a \
          new import.

          Some files cannot import the type, such as package-info.java files that only link to other packages; \
          list them in allow-in. Whole packages can be allowed with allow-packages.""")
      .option(OptionSpec.stringList("allow-in", List.of("package-info.java"),
          "Glob patterns for files where qualified links are fine. They are matched against the file name and "
              + "against the whole path."))
      .option(OptionSpec.stringList("allow-packages", List.of(),
          "Package names whose types may be linked with their qualified name, such as java.sql."))
      .example(CodeExample.good("""
          import java.util.List;

          /** Wraps a {@link List}. */
          class Wrapper {}
          """))
      .example(CodeExample.bad("""
          /** Wraps a {@link java.util.List}. */
          class Wrapper {}
          """))
      .build();

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public List<OptionProblem> validate(RuleOptions options) {
    List<OptionProblem> problems = new ArrayList<>();
    for (String glob : options.stringList("allow-in")) {
      try {
        FileSystems.getDefault().getPathMatcher("glob:" + glob);
      } catch (IllegalArgumentException e) {
        problems.add(new OptionProblem("allow-in", "Option 'allow-in' of rule '" + META.id() + "' lists '" + glob
            + "', which is not a valid glob: " + e.getMessage()));
      }
    }
    return problems;
  }

  @Override
  public @Nullable FileCheck start(RuleContext context) {
    Path file = context.file();
    Path name = file.getFileName();
    for (String glob : context.options().stringList("allow-in")) {
      PathMatcher matcher = FileSystems.getDefault().getPathMatcher("glob:" + glob);
      if (matcher.matches(file) || name != null && matcher.matches(name)) {
        return null;
      }
    }
    List<String> packages = new ArrayList<>();
    for (String pkg : context.options().stringList("allow-packages")) {
      packages.add(pkg.strip() + ".");
    }
    return new FileCheck() {
      @Override
      public void finish() {
        for (DocComment doc : new Docs(context).all()) {
          for (LinkRef link : doc.links()) {
            if (link.qualified() && !allowed(link.type(), packages)) {
              context.report("Use the simple name '" + simple(link.type()) + "' and import the type instead of the "
                  + "qualified name '" + link.type() + "'.", link.span().start(), link.span().end());
            }
          }
        }
      }
    };
  }

  private static String simple(String type) {
    int dot = type.lastIndexOf('.');
    return dot < 0 ? type : type.substring(dot + 1);
  }

  private static boolean allowed(String type, List<String> packages) {
    for (String prefix : packages) {
      if (type.startsWith(prefix)) {
        return true;
      }
    }
    return false;
  }
}
