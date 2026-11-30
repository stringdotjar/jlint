/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import com.sun.source.tree.ImportTree;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Forbids star imports such as {@code import java.util.*;}.
 *
 * <p>An explicit import is a table of contents for the file: a reader sees where every simple name comes from, and a
 * new class added to a package cannot silently change what a name means. Star imports are allowed for the packages
 * (or, for static star imports, the classes) listed in {@code allow}. Static star imports as a whole can be allowed
 * with {@code allow-static}. There is no fix, because the right list of imports depends on which names the file uses.
 */
public final class NoStarImportsRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "no-star-imports";

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STRUCTURE)
      .tier(Tier.SYNTAX)
      .level(Level.WARN)
      .summary("Forbids imports that end in a star.")
      .description("""
          A star import hides where a name comes from and can change meaning when a package gains a class. The \
          presets warn about them (recommended) or fail the build (strict). Use allow to exempt packages, and \
          allow-static to exempt static star imports, which are sometimes used for constants and test assertions. \
          There is no fix.""")
      .option(OptionSpec.bool("allow-static", false, """
          Whether static star imports such as "import static org.junit.Assert.*;" are allowed."""))
      .option(OptionSpec.stringList("allow", List.of(), """
          Packages whose star import is allowed, such as "java.util". For a static star import, list the class \
          instead, such as "org.junit.Assert"."""))
      .example(CodeExample.good("""
          import java.util.List;
          import java.util.Map;

          class Names {

            List<String> list;
            Map<String, String> map;
          }
          """))
      .example(CodeExample.bad("""
          import java.util.*;

          class Names {

            List<String> list;
          }
          """, "Import java.util.List explicitly."))
      .build();

  /** Creates the rule. */
  public NoStarImportsRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public FileCheck start(RuleContext ctx) {
    boolean allowStatic = ctx.options().bool("allow-static");
    Set<String> allowed = new HashSet<>();
    for (String entry : ctx.options().stringList("allow")) {
      allowed.add(entry.endsWith(".*") ? entry.substring(0, entry.length() - 2) : entry);
    }
    return new FileCheck() {
      @Override
      public void finish() {
        for (ImportTree imported : ctx.compilationUnit().getImports()) {
          String name = imported.getQualifiedIdentifier().toString();
          if (!name.endsWith(".*")) {
            continue;
          }
          String owner = name.substring(0, name.length() - 2);
          if (imported.isStatic() ? allowStatic || allowed.contains(owner) : allowed.contains(owner)) {
            continue;
          }
          ctx.report("Import '" + owner + ".*' with a star; import the types you use instead.", imported);
        }
      }
    };
  }
}
