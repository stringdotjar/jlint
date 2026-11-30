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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Reports block tags that are written in a different order than configured. */
final class TagOrder implements Rule {

  static final RuleMeta META = RuleMeta.builder("tag-order")
      .category(Category.DOCS)
      .level(Level.WARN)
      .summary("Block tags must appear in the configured order.")
      .description("""
          Readers expect the same layout in every documentation comment: parameters first, then the return value, \
          then exceptions. This rule compares the order of the block tags with the list in the order option. Tags \
          that are not in the list can appear anywhere, and a tag is only reported when it comes after a tag that \
          the list says must follow it.""")
      .option(OptionSpec.stringList("order", List.of("param", "return", "throws", "exception", "deprecated"),
          "Tag names without the at sign, in the order they must appear."))
      .example(CodeExample.good("""
          class A {
            /**
             * Adds.
             *
             * @param a the value
             * @return the result
             */
            int add(int a) {
              return a;
            }
          }
          """))
      .example(CodeExample.bad("""
          class A {
            /**
             * Adds.
             *
             * @return the result
             * @param a the value
             */
            int add(int a) {
              return a;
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
    Map<String, Integer> rank = new HashMap<>();
    List<String> order = context.options().stringList("order");
    for (int i = 0; i < order.size(); i++) {
      rank.putIfAbsent(order.get(i).strip().replaceFirst("^@", ""), i);
    }
    return new FileCheck() {
      @Override
      public void finish() {
        for (DocComment doc : new Docs(context).all()) {
          int highest = -1;
          String highestName = "";
          for (BlockTag tag : doc.tags()) {
            Integer r = rank.get(tag.name());
            if (r == null) {
              continue;
            }
            if (r < highest) {
              context.report("The @" + tag.name() + " tag must come before @" + highestName + ".", tag.span().start(),
                  tag.nameSpan().end());
            } else {
              highest = r;
              highestName = tag.name();
            }
          }
        }
      }
    };
  }
}
