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
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Reports phrases that a project does not want in its comments. */
final class BannedPhrases implements Rule {

  private static final Map<String, Object> EXAMPLE_OPTIONS =
      Map.of("phrases", Map.of("simply", "Say what the code does instead."));

  static final RuleMeta META = RuleMeta.builder("banned-phrases")
      .category(Category.DOCS)
      .level(Level.OFF)
      .summary("Configured phrases must not appear in comments.")
      .description("""
          Teams often agree to avoid certain words in comments, such as "simply", "obviously" or "just". List \
          them in phrases together with the message to show. Matching ignores case and respects word boundaries, \
          so "just" does not match "adjust". Spaces in a phrase match any run of whitespace.

          The rule does nothing until phrases is configured. The kinds option picks which comments are checked: \
          doc for documentation comments, line for // comments and block for other block comments.""")
      .option(OptionSpec.stringMap("phrases", Map.of(),
          "A map from phrase to the message that explains why it is banned."))
      .option(OptionSpec.stringList("kinds", List.of("doc", "line", "block"),
          "The comments to check: doc, line and block."))
      .example(CodeExample.good("""
          // Reads the file.
          class A {}
          """).with(EXAMPLE_OPTIONS))
      .example(CodeExample.bad("""
          // Simply reads the file.
          class A {}
          """, "The phrase simply is banned.").with(EXAMPLE_OPTIONS))
      .build();

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext context) {
    Map<String, String> phrases = context.options().stringMap("phrases");
    if (phrases.isEmpty()) {
      return null;
    }
    List<Pattern> patterns = new ArrayList<>();
    List<String> messages = new ArrayList<>();
    for (Map.Entry<String, String> entry : phrases.entrySet()) {
      String phrase = entry.getKey().strip();
      if (phrase.isEmpty()) {
        continue;
      }
      StringBuilder regex = new StringBuilder("(?<![\\p{L}\\p{N}_])");
      String[] words = phrase.split("\\s+");
      for (int i = 0; i < words.length; i++) {
        regex.append(i == 0 ? "" : "\\s+").append(Pattern.quote(words[i]));
      }
      regex.append("(?![\\p{L}\\p{N}_])");
      patterns.add(Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
      messages.add(entry.getValue());
    }
    Set<String> kinds = new HashSet<>();
    for (String kind : context.options().stringList("kinds")) {
      kinds.add(kind.strip().toLowerCase(Locale.ROOT));
    }
    return new FileCheck() {
      @Override
      public void finish() {
        for (Prose prose : context.prose()) {
          if (!kinds.contains(kindOf(prose.kind()))) {
            continue;
          }
          for (int i = 0; i < patterns.size(); i++) {
            Matcher m = patterns.get(i).matcher(prose.text());
            while (m.find()) {
              String text = messages.get(i).isBlank() ? "" : " " + messages.get(i);
              context.report("Avoid '" + m.group() + "'." + text, prose.sourceStart(m.start()),
                  prose.sourceEnd(m.end()));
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
}
