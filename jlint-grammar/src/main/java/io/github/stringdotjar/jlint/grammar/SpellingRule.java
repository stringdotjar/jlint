/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Checks the spelling of the words in comments and documentation against an American English dictionary.
 *
 * <p>The dictionary is derived from SCOWL and bundled with the module; see {@code SCOWL-LICENSE.txt} in the
 * resources. It holds the inflected forms of each word, and the rule also accepts the usual endings (plural, past
 * tense, {@code -ing}, {@code -ly} and a possessive {@code 's}) and common prefixes such as {@code un-} and
 * {@code re-} on words it knows. A small list of programming terms such as {@code javadoc}, {@code enum} and
 * {@code stdout} is built in.
 *
 * <p>Avoiding false alarms matters more than catching every typo, so the rule skips everything that is not clearly
 * an English word:
 *
 * <ul>
 *   <li>words that hidden markup splits or glues together, such as {@code width}x{@code height} written with two
 *       inline tags;
 *   <li>URLs, e-mail addresses, file names, paths, qualified names, options such as {@code --flag}, numbers,
 *       version strings, hex values and anything that touches a slash, an at sign or a parenthesis;
 *   <li>all-capital acronyms of up to {@code max-acronym} letters, and their plurals such as {@code APIs};
 *   <li>names the file declares or uses (classes, methods, fields, variables, parameters, imports and package
 *       segments) and the camelCase or snake_case pieces of those names;
 *   <li>identifier-like words (camelCase, PascalCase, snake_case) that are not in the file, unless the
 *       {@code check-identifiers} option is on, in which case each piece is checked;
 *   <li>a capitalized word that the dictionary does not know, which is most likely a name;
 *   <li>words made of two dictionary words ("backoff", "lifecycle") or of a dictionary word and a common ending;
 *   <li>words without a vowel, which are abbreviations such as {@code tmp}, words shorter than {@code min-length},
 *       words with non-ASCII letters and the words listed in the {@code words} option or in the shared
 *       {@code grammar.words} setting.
 * </ul>
 *
 * <p>A finding names the word and offers up to three close dictionary words. There is no automatic fix, because a
 * spelling correction needs a human to choose. Only {@code en-US} is supported: when the configured language is
 * anything else, the rule does nothing.
 */
public final class SpellingRule extends ProseRule {

  private static final String[] PREFIXES = {"non", "pre", "post", "re", "un", "de", "sub", "super", "multi", "inter",
      "intra", "over", "under", "semi", "anti", "auto", "co", "micro", "mini", "meta", "mid", "mis", "out", "bi",
      "uni", "hyper", "dis", "in", "im", "ex", "counter", "cross", "ultra", "macro", "pseudo", "proto"};

  private static final String[] SUFFIXES = {"ful", "less", "ness", "ment", "ments", "ship", "hood", "able", "ably",
      "ability", "ization", "izations", "ized", "izes", "izing", "izable", "ize", "er", "ers", "est", "ish", "ism",
      "ist", "ists", "ity", "ities", "ive", "ion", "ions", "al", "ally", "ous"};

  private static final RuleMeta META = RuleMeta.builder("spelling")
      .category(Category.GRAMMAR)
      .tier(Tier.SYNTAX)
      .level(Level.WARN)
      .summary("Checks the spelling of words in comments against an American English dictionary.")
      .description("""
          Reports words in comments and documentation that are not in the bundled en-US dictionary and suggests \
          close matches. Code, identifiers, names used in the file, URLs, paths, numbers, acronyms and words from \
          the words option or the shared grammar.words setting are never reported. Only en-US is supported; for \
          any other configured language the rule is disabled.""")
      .option(OptionSpec.stringList("words", List.of(),
          "Extra words to accept, in any letter case. Use the shared grammar.words setting for words that every "
              + "grammar rule should accept."))
      .option(OptionSpec.integer("max-acronym", 6,
          "All-capital words up to this length are treated as acronyms and are never reported."))
      .option(OptionSpec.integer("min-length", 3, "Words shorter than this are not checked."))
      .option(OptionSpec.bool("check-identifiers", false,
          "Also check the pieces of camelCase and snake_case words that do not appear in the file."))
      .example(CodeExample.bad("""
          /** Returns the recieved message. */
          String message() {
            return "";
          }
          """, "Received is misspelled."))
      .example(CodeExample.good("""
          /**
           * Returns the received message, or an empty string.
           *
           * <p>See https://example.com/docs and the fps counter. The URL, the HTTP status, and Foo.java are skipped.
           */
          String message() {
            return "";
          }
          """, "Names, URLs, acronyms and file names are not checked."))
      .build();

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  boolean applies(RuleContext context) {
    return Spans.americanEnglish(context);
  }

  @Override
  void check(RuleContext context, List<Prose> prose) {
    Speller speller = new Speller(context);
    for (Prose piece : prose) {
      speller.check(piece);
    }
  }

  private static final class Speller {

    private final RuleContext context;
    private final Dictionary dictionary = Dictionary.get();
    private final Set<String> extra = new HashSet<>();
    private final int maxAcronym;
    private final int minLength;
    private @Nullable FileNames names;
    private final boolean identifiers;

    Speller(RuleContext context) {
      this.context = context;
      this.maxAcronym = context.options().integer("max-acronym");
      this.minLength = context.options().integer("min-length");
      this.identifiers = context.options().bool("check-identifiers");
      for (String word : context.settings().words()) {
        extra.add(word.strip().toLowerCase(Locale.ROOT));
      }
      for (String word : context.options().stringList("words")) {
        extra.add(word.strip().toLowerCase(Locale.ROOT));
      }
    }

    void check(Prose piece) {
      String text = piece.text();
      int n = text.length();
      int i = 0;
      while (i < n) {
        char c = text.charAt(i);
        if (!Character.isLetterOrDigit(c) && c != '_') {
          i++;
          continue;
        }
        int j = tokenEnd(text, i, n);
        if (!touchesCode(text, i, j, n) && piece.sourceEnd(j) - piece.sourceStart(i) == j - i) {
          examine(piece, i, j);
        }
        i = j;
      }
    }

    private static int tokenEnd(String text, int start, int n) {
      int j = start;
      while (j < n) {
        char d = text.charAt(j);
        boolean next = j + 1 < n;
        if (Character.isLetterOrDigit(d) || d == '_') {
          j++;
        } else if ((d == '\'' || d == '\u2019') && j > start && next && Character.isLetter(text.charAt(j + 1))) {
          j++;
        } else if ((d == '.' || d == '-') && j > start && next && Character.isLetterOrDigit(text.charAt(j + 1))) {
          j++;
        } else {
          break;
        }
      }
      return j;
    }

    private static boolean touchesCode(String text, int start, int end, int n) {
      if (start > 0) {
        char before = text.charAt(start - 1);
        if ("/\\@#$%=<>~&|*+^[{.".indexOf(before) >= 0) {
          return true;
        }
        if (before == ':' && start >= 2 && !Character.isWhitespace(text.charAt(start - 2))) {
          return true;
        }
        char twoBack = start < 2 ? ' ' : text.charAt(start - 2);
        boolean dashBefore = twoBack == '-' || Character.isWhitespace(twoBack);
        if (before == '-' && dashBefore) {
          return true;
        }
      }
      if (end < n) {
        char after = text.charAt(end);
        if ("/\\@#$%=<>~&|*+^]}(".indexOf(after) >= 0) {
          return true;
        }
        return after == ':' && end + 1 < n && text.charAt(end + 1) == '/';
      }
      return false;
    }

    private void examine(Prose piece, int start, int end) {
      String text = piece.text();
      if (end - start < minLength) {
        return;
      }
      boolean underscore = false;
      boolean hyphen = false;
      boolean lower = false;
      int upper = 0;
      boolean inner = false;
      boolean vowel = false;
      for (int k = start; k < end; k++) {
        char c = text.charAt(k);
        if (Character.isDigit(c) || c == '.' || c > 127) {
          return;
        }
        vowel |= "aeiouyAEIOUY".indexOf(c) >= 0;
        underscore |= c == '_';
        hyphen |= c == '-';
        lower |= Character.isLowerCase(c);
        if (Character.isUpperCase(c)) {
          upper++;
          inner |= k > start;
        }
      }
      if (!vowel) {
        return;
      }
      inner &= lower;
      if (underscore || inner) {
        if (identifiers && !names().has(text.substring(start, end)) && !pluralAcronym(text, start, end)) {
          checkPieces(piece, start, end);
        }
        return;
      }
      if (hyphen) {
        int from = start;
        for (int k = start; k <= end; k++) {
          if (k == end || text.charAt(k) == '-') {
            if (k - from >= minLength && !acronym(text, from, k)) {
              checkWord(piece, from, k);
            }
            from = k + 1;
          }
        }
        return;
      }
      if (!lower && upper >= 2 && end - start <= maxAcronym || pluralAcronym(text, start, end)) {
        return;
      }
      checkWord(piece, start, end);
    }

    private boolean acronym(String text, int start, int end) {
      for (int k = start; k < end; k++) {
        if (Character.isLowerCase(text.charAt(k))) {
          return pluralAcronym(text, start, end);
        }
      }
      return end - start <= maxAcronym;
    }

    private boolean pluralAcronym(String text, int start, int end) {
      int length = end - start;
      if (length < 3 || text.charAt(end - 1) != 's') {
        return false;
      }
      for (int k = start; k < end - 1; k++) {
        if (!Character.isUpperCase(text.charAt(k))) {
          return false;
        }
      }
      return length - 1 <= maxAcronym;
    }

    private void checkPieces(Prose piece, int start, int end) {
      String token = piece.text().substring(start, end);
      List<String> parts = new ArrayList<>();
      FileNames.split(token, parts);
      int cursor = 0;
      for (String part : parts) {
        int at = token.indexOf(part, cursor);
        cursor = at + part.length();
        boolean acronym = part.length() > 1 && part.length() <= maxAcronym
            && part.equals(part.toUpperCase(Locale.ROOT));
        if (!acronym && part.length() >= minLength) {
          checkWord(piece, start + at, start + cursor);
        }
      }
    }

    private void checkWord(Prose piece, int start, int end) {
      String text = piece.text();
      if (end - start < 1 || dictionary.contains(text, start, end)) {
        return;
      }
      int base = end;
      char quote = end - start > 2 ? text.charAt(end - 2) : ' ';
      if (text.charAt(end - 1) == 's' && (quote == '\'' || quote == '\u2019')) {
        base = end - 2;
        if (dictionary.contains(text, start, base)) {
          return;
        }
      }
      String original = text.substring(start, base);
      if (known(original)) {
        return;
      }
      report(piece, start, end, original);
    }

    private boolean known(String original) {
      String lower = original.toLowerCase(Locale.ROOT);
      boolean capitalized =
          Character.isUpperCase(original.charAt(0)) && original.substring(1).equals(lower.substring(1));
      return capitalized || has(lower) || stem(lower) || compound(lower) || names().has(original)
          || names().hasPiece(lower);
    }

    private boolean compound(String w) {
      int n = w.length();
      for (int k = 3; k <= n - 2 && n >= 6; k++) {
        if (has(w.substring(0, k)) && has(w.substring(k))) {
          return true;
        }
      }
      return false;
    }

    private boolean has(String lower) {
      return dictionary.contains(lower) || extra.contains(lower) || dictionary.isTech(lower);
    }

    private boolean stem(String w) {
      int n = w.length();
      if (n >= 4 && w.endsWith("s") && has(w.substring(0, n - 1))) {
        return true;
      }
      if (n >= 5 && w.endsWith("es") && has(w.substring(0, n - 2))) {
        return true;
      }
      if (n >= 5 && (w.endsWith("ies") || w.endsWith("ied")) && has(w.substring(0, n - 3) + "y")) {
        return true;
      }
      if (n >= 5 && w.endsWith("ed") && stemWithEnding(w.substring(0, n - 2))) {
        return true;
      }
      if (n >= 6 && w.endsWith("ing") && stemWithEnding(w.substring(0, n - 3))) {
        return true;
      }
      if (n >= 5 && w.endsWith("ly") && has(w.substring(0, n - 2))) {
        return true;
      }
      if (n >= 6 && w.endsWith("ily") && has(w.substring(0, n - 3) + "y")) {
        return true;
      }
      for (String suffix : SUFFIXES) {
        if (n >= suffix.length() + 4 && w.endsWith(suffix) && stemWithEnding(w.substring(0, n - suffix.length()))) {
          return true;
        }
      }
      for (String prefix : PREFIXES) {
        if (n >= prefix.length() + 3 && w.startsWith(prefix) && has(w.substring(prefix.length()))) {
          return true;
        }
      }
      return false;
    }

    private boolean stemWithEnding(String stem) {
      int n = stem.length();
      if (n < 3) {
        return false;
      }
      boolean doubled = n > 3 && stem.charAt(n - 1) == stem.charAt(n - 2);
      return has(stem) || has(stem + "e") || doubled && has(stem.substring(0, n - 1));
    }

    private void report(Prose piece, int start, int end, String word) {
      String shown = piece.text().substring(start, end);
      String[] options = dictionary.suggest(word, 3);
      StringBuilder message = new StringBuilder("Possible misspelling: '").append(shown).append("'.");
      if (options.length > 0) {
        message.append(" Did you mean ");
        for (int k = 0; k < options.length; k++) {
          if (k > 0) {
            message.append(k == options.length - 1 ? " or " : ", ");
          }
          message.append('\'').append(matchCase(options[k], shown)).append('\'');
        }
        message.append('?');
      }
      context.report(message.toString(), piece.sourceStart(start), piece.sourceEnd(end));
    }

    private static String matchCase(String suggestion, String original) {
      boolean allUpper = original.length() > 1 && original.equals(original.toUpperCase(Locale.ROOT));
      if (allUpper) {
        return suggestion.toUpperCase(Locale.ROOT);
      }
      if (Character.isUpperCase(original.charAt(0))) {
        return Character.toUpperCase(suggestion.charAt(0)) + suggestion.substring(1);
      }
      return suggestion;
    }

    private FileNames names() {
      FileNames loaded = names;
      if (loaded == null) {
        loaded = FileNames.of(context.compilationUnit());
        names = loaded;
      }
      return loaded;
    }
  }
}
