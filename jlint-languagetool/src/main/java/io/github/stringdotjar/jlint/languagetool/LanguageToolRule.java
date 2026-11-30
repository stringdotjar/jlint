/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.languagetool;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import io.github.stringdotjar.jlint.languagetool.Checker.Settings;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Checks the grammar of comments and documentation with LanguageTool, a full open source grammar checker.
 *
 * <p>LanguageTool understands sentences, so it finds mistakes that the light rules of {@code jlint-grammar} cannot,
 * such as "This methods return" or a missing word. That power has a price: the jar is large (about 100 MB with its
 * dependencies, see the module README), the first check in a JVM takes several seconds while LanguageTool loads its
 * rules, and checking is slower than the built-in rules. This is why the rule does nothing unless the configuration
 * opts in with {@code grammar.languagetool.enabled: true}. Without that switch the rule returns immediately, so
 * having the jar on the class path is harmless. Only English is supported, and the rule uses American English
 * ({@code en-US}) for every English language tag.
 *
 * <p>Think of LanguageTool as a proofreader you hire for important documents: thorough, but you do not call them
 * for every note. Example configuration:
 *
 * <pre>{@code
 * grammar:
 *   languagetool:
 *     enabled: true
 * rules:
 *   languagetool:
 *     level: warn
 *     disabled-rules: [WHITESPACE_RULE, EN_QUOTES]
 *     ignore-words: [tilemap, shader]
 * }</pre>
 *
 * <p>Inline code and links are removed from the prose, which leaves holes in the sentences. Each hole is filled
 * with a neutral placeholder word while checking, and matches that touch a placeholder are dropped, because a hole
 * can only produce false alarms. Matches are mapped back to exact source offsets. The fix replaces the matched text
 * when LanguageTool offers exactly one suggestion and the matched characters are copied one to one from the source.
 *
 * <p>LanguageTool ignores ids it does not know, so a typo in {@code disabled-rules}, {@code enabled-rules} or
 * {@code disabled-categories} would silently do nothing. Listing the known ids needs the engine, which takes seconds
 * to load, so the check cannot run when the configuration loads. Instead the rule adds one run note for each unknown
 * id as soon as it checks its first text.
 *
 * <p>Results are cached by a hash of the text and the options, and each thread owns its own LanguageTool engine,
 * because the engine is not thread safe.
 */
public final class LanguageToolRule implements Rule {

  static final String PLACEHOLDER = "Code";

  private static final String[] HOLES = {"{@code", "{@value", "{@snippet", "`", "<code", "<tt", "<kbd", "<samp"};

  private static final RuleMeta META = RuleMeta.builder("languagetool")
      .category(Category.GRAMMAR)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.WARN)
      .summary("Checks the grammar of comments and documentation with LanguageTool.")
      .description("""
          Runs LanguageTool, a full grammar checker, on the prose of documentation comments and reports its \
          matches at exact source positions. The rule is optional and heavy: it does nothing unless \
          grammar.languagetool.enabled is true, and the first check in a run takes a few seconds while LanguageTool \
          loads. The default options switch off the LanguageTool rules for whitespace, quotes, capitalization and \
          spelling, because jlint-grammar covers those. A fix is offered when LanguageTool has exactly one \
          suggestion. Only English is supported.""")
      .option(OptionSpec.stringList("disabled-rules", List.of("WHITESPACE_RULE", "EN_QUOTES",
          "UPPERCASE_SENTENCE_START", "COMMA_PARENTHESIS_WHITESPACE", "MORFOLOGIK_RULE_EN_US", "EN_A_VS_AN",
          "ENGLISH_WORD_REPEAT_RULE", "ENGLISH_WORD_REPEAT_BEGINNING_RULE", "SENTENCE_WHITESPACE",
          "CONSECUTIVE_SPACES", "DOUBLE_PUNCTUATION", "PUNCTUATION_PARAGRAPH_END", "EN_UNPAIRED_BRACKETS"),
          "LanguageTool rule ids to turn off. The defaults skip checks that jlint-grammar already does or that "
              + "do not suit code documentation."))
      .option(OptionSpec.stringList("enabled-rules", List.of(),
          "LanguageTool rule ids to turn on, including rules that are off by default. This wins over "
              + "disabled-rules."))
      .option(OptionSpec.stringList("disabled-categories", List.of("TYPOS", "CASING", "TYPOGRAPHY"),
          "LanguageTool category ids to turn off, such as STYLE or PUNCTUATION."))
      .option(OptionSpec.stringList("kinds", List.of("JAVADOC_SUMMARY", "JAVADOC_BODY", "TAG_DESCRIPTION"),
          "The kinds of prose to check: JAVADOC_SUMMARY, JAVADOC_BODY, TAG_DESCRIPTION, LINE_COMMENT, "
              + "BLOCK_COMMENT."))
      .option(OptionSpec.stringList("ignore-words", List.of(),
          "Words that LanguageTool must not complain about, in any letter case. They are merged with the shared "
              + "grammar.words setting."))
      .option(OptionSpec.integer("min-words", 4,
          "Prose with fewer words than this is skipped, because a short label is not a sentence."))
      .option(OptionSpec.integer("max-prose-length", 4000,
          "Prose longer than this many characters is skipped, to keep the run time bounded."))
      .example(CodeExample.bad("""
          /** This methods returns the number of items. */
          int count() {
            return 0;
          }
          """, "The subject methods does not agree with the verb returns. Needs grammar.languagetool.enabled."))
      .example(CodeExample.good("""
          /** This method returns the number of items. */
          int count() {
            return 0;
          }
          """))
      .build();

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext context) {
    if (!context.settings().languageTool() || !english(context.settings().language())) {
      return null;
    }
    Set<ProseKind> kinds = kinds(context.options().stringList("kinds"));
    int minWords = context.options().integer("min-words");
    int maxLength = context.options().integer("max-prose-length");
    Set<String> ignore = new HashSet<>();
    for (String word : context.options().stringList("ignore-words")) {
      ignore.add(word.strip().toLowerCase(Locale.ROOT));
    }
    for (String word : context.settings().words()) {
      ignore.add(word.strip().toLowerCase(Locale.ROOT));
    }
    Settings settings = new Settings(context.options().stringList("disabled-rules"),
        context.options().stringList("enabled-rules"), context.options().stringList("disabled-categories"), ignore);
    boolean noted = false;
    for (Prose piece : context.prose()) {
      if (kinds.contains(piece.kind()) && piece.text().length() <= maxLength && words(piece.text()) >= minWords) {
        if (!noted) {
          noted = true;
          for (String problem : Checker.unknownIds(settings)) {
            context.note(problem);
          }
        }
        check(context, piece, settings);
      }
    }
    return null;
  }

  private static void check(RuleContext context, Prose piece, Settings settings) {
    String source = context.source();
    Text text = Text.of(source, piece);
    for (Hit hit : Checker.check(text.text, settings)) {
      if (text.touchesPlaceholder(hit.from(), hit.to())) {
        continue;
      }
      int first = text.map[hit.from()];
      int last = text.map[hit.to() - 1] + 1;
      int start = piece.sourceStart(first);
      int end = piece.sourceEnd(last);
      Fix fix = null;
      if (hit.single() && end - start == last - first && end <= source.length()
          && source.regionMatches(start, piece.text(), first, last - first)
          && hit.replacement().indexOf('\n') < 0) {
        fix = Fix.of("Replace with '" + hit.replacement() + "'.", TextEdit.replace(start, end, hit.replacement()));
      }
      context.report(hit.message(), start, end, fix);
    }
  }

  private static boolean english(String tag) {
    return tag.regionMatches(true, 0, "en", 0, 2) && (tag.length() == 2 || tag.charAt(2) == '-' || tag.charAt(2) == '_');
  }

  private static Set<ProseKind> kinds(List<String> names) {
    Set<ProseKind> kinds = EnumSet.noneOf(ProseKind.class);
    for (String name : names) {
      for (ProseKind kind : ProseKind.values()) {
        if (kind.name().equalsIgnoreCase(name.strip().replace('-', '_'))) {
          kinds.add(kind);
        }
      }
    }
    return kinds;
  }

  private static int words(String text) {
    int count = 0;
    boolean in = false;
    for (int i = 0; i < text.length(); i++) {
      boolean letter = Character.isLetter(text.charAt(i));
      if (letter && !in) {
        count++;
      }
      in = letter || in && (Character.isLetterOrDigit(text.charAt(i)) || text.charAt(i) == '\'');
    }
    return count;
  }

  private static final class Text {

    private final String text;
    private final int[] map;

    private Text(String text, int[] map) {
      this.text = text;
      this.map = map;
    }

    static Text of(String source, Prose piece) {
      String prose = piece.text();
      StringBuilder out = new StringBuilder(prose.length() + 16);
      List<Integer> map = new ArrayList<>(prose.length() + 16);
      for (int i = 0; i < prose.length(); i++) {
        if (i > 0 && prose.charAt(i) != '\n' && prose.charAt(i - 1) != '\n'
            && hole(source, piece.sourceEnd(i), piece.sourceStart(i))) {
          fill(out, map, out.length() > 0 && out.charAt(out.length() - 1) != ' ' ? " " + PLACEHOLDER : PLACEHOLDER);
          char next = prose.charAt(i);
          if (next != ' ' && ".,;:!?)".indexOf(next) < 0) {
            fill(out, map, " ");
          }
        }
        out.append(prose.charAt(i));
        map.add(i);
      }
      int[] array = new int[map.size()];
      for (int i = 0; i < array.length; i++) {
        array[i] = map.get(i);
      }
      return new Text(out.toString(), array);
    }

    boolean touchesPlaceholder(int from, int to) {
      int a = from;
      while (a > 0 && text.charAt(a - 1) == ' ') {
        a--;
      }
      while (a > 0 && text.charAt(a - 1) != ' ' && text.charAt(a - 1) != '\n') {
        a--;
      }
      int b = to;
      while (b < text.length() && text.charAt(b) == ' ') {
        b++;
      }
      while (b < text.length() && text.charAt(b) != ' ' && text.charAt(b) != '\n') {
        b++;
      }
      for (int i = a; i < b; i++) {
        if (map[i] < 0) {
          return true;
        }
      }
      return false;
    }

    private static void fill(StringBuilder out, List<Integer> map, String filler) {
      out.append(filler);
      for (int k = 0; k < filler.length(); k++) {
        map.add(-1);
      }
    }

    private static boolean hole(String source, int from, int to) {
      if (from >= to || to > source.length()) {
        return false;
      }
      String gap = source.substring(from, to).toLowerCase(Locale.ROOT);
      for (String marker : HOLES) {
        if (gap.contains(marker)) {
          return true;
        }
      }
      return false;
    }
  }
}
