/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.TextEdit;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Reports spellings of the wrong English variety in comments and documentation. */
final class SpellingLocale implements Rule {

  static final RuleMeta META = RuleMeta.builder("spelling-locale")
      .category(Category.DOCS)
      .fixable()
      .level(Level.WARN)
      .summary("Comments must use the spelling of the configured English variety.")
      .description("""
          Mixing "color" and "colour" in one code base looks careless. When the language is en-US this rule \
          reports British spellings such as colour, behaviour, organise, centre and travelled; when it is en-GB \
          it reports the American ones. Other languages are not checked. The word list is curated and \
          deliberately short, and words that are valid in both varieties (such as program) are never reported. \
          For en-GB the rule expects the -ise endings.

          Only prose is checked: code in code spans, link targets and inline code tags is ignored. Words listed \
          in grammar.words of the configuration are accepted. The fix replaces the word and keeps its \
          capitalization.""")
      .option(OptionSpec.string("language", "",
          "The language tag to check, such as en-US or en-GB. Empty uses docs.language from the configuration."))
      .example(CodeExample.good("""
          /** Returns the color of the sky. */
          class Sky {}
          """))
      .example(CodeExample.bad("""
          /** Returns the colour of the sky. */
          class Sky {}
          """, "Reported when the language is en-US."))
      .build();

  private static final Pattern WORD = Pattern.compile("\\p{L}+");

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext context) {
    String configured = context.options().string("language").strip();
    String tag = (configured.isEmpty() ? context.settings().language() : configured).replace('_', '-')
        .toLowerCase(Locale.ROOT);
    SpellingPairs pairs = SpellingPairs.get();
    Map<String, String> wrong;
    String variety;
    if (tag.equals("en-us")) {
      wrong = pairs.toAmerican();
      variety = "American";
    } else if (tag.equals("en-gb")) {
      wrong = pairs.toBritish();
      variety = "British";
    } else {
      return null;
    }
    Set<String> accepted = new HashSet<>();
    for (String word : context.settings().words()) {
      accepted.add(word.toLowerCase(Locale.ROOT));
    }
    String wanted = variety;
    return new FileCheck() {
      @Override
      public void finish() {
        Docs docs = new Docs(context);
        for (Prose prose : context.prose()) {
          Matcher matcher = WORD.matcher(prose.text());
          while (matcher.find()) {
            String word = matcher.group();
            String key = word.toLowerCase(Locale.ROOT);
            String replacement = wrong.get(key);
            if (replacement == null || accepted.contains(key)) {
              continue;
            }
            int start = prose.sourceStart(matcher.start());
            int end = prose.sourceEnd(matcher.end());
            if (end - start != word.length() || docs.guarded(start, end)) {
              continue;
            }
            String fixed = SpellingPairs.matchCase(word, replacement);
            context.report("'" + word + "' is not " + wanted + " spelling; write '" + fixed + "'.", start, end,
                Fix.of("Use the " + wanted + " spelling.", TextEdit.replace(start, end, fixed)));
          }
        }
      }
    };
  }
}
