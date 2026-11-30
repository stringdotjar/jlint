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
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.doc.BlockTag;
import io.github.stringdotjar.jlint.doc.DocComment;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** Reports block tags that have no description. */
final class NonEmptyTags implements Rule {

  static final RuleMeta META = RuleMeta.builder("non-empty-tags")
      .category(Category.DOCS)
      .level(Level.WARN)
      .summary("Block tags must have a description.")
      .description("""
          A tag such as @param or @return that says nothing only adds noise, and tools may warn about it. This \
          rule reports every block tag whose description is empty. Tags that are complete without a description, \
          such as @see, are listed in the ignore option.""")
      .option(OptionSpec.stringList("ignore", List.of("see", "hidden", "serial", "serialData", "serialField"),
          "Tag names without the at sign that may have an empty description."))
      .example(CodeExample.good("""
          class A {
            /**
             * Doubles.
             *
             * @param a the value
             * @return twice the value
             */
            int twice(int a) {
              return a * 2;
            }
          }
          """))
      .example(CodeExample.bad("""
          class A {
            /**
             * Doubles.
             *
             * @param a
             * @return
             */
            int twice(int a) {
              return a * 2;
            }
          }
          """))
      .build();

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext context) {
    Set<String> ignored = new HashSet<>();
    for (String name : context.options().stringList("ignore")) {
      ignored.add(name.strip().replaceFirst("^@", ""));
    }
    return new FileCheck() {
      @Override
      public void finish() {
        for (DocComment doc : new Docs(context).all()) {
          for (BlockTag tag : doc.tags()) {
            if (!ignored.contains(tag.name()) && tag.description().isEmpty()) {
              String arg = tag.argument() == null ? "" : " for '" + tag.argument() + "'";
              context.report("The @" + tag.name() + " tag" + arg + " has no description.", tag.span().start(),
                  Math.max(tag.span().end(), tag.nameSpan().end()));
            }
          }
        }
      }
    };
  }
}
