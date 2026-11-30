/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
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
import io.github.stringdotjar.jlint.api.SourceComment;
import io.github.stringdotjar.jlint.api.TextEdit;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** Reports non-ASCII characters in comments, and hyphens used as sentence separators. */
final class AsciiProse implements Rule {

  static final RuleMeta META = RuleMeta.builder("ascii-prose")
      .category(Category.DOCS)
      .fixable()
      .level(Level.WARN)
      .summary("Comments must use plain ASCII characters and no hyphen as a sentence separator.")
      .description("""
          Fancy punctuation such as em dashes, curly quotes, ellipsis characters, arrows and emojis renders \
          differently on every terminal, diff viewer and font, and is hard to type and search for. This rule \
          reports every non-ASCII character in comments and documentation comments, with a specific message for \
          the common ones. Curly quotes and the ellipsis character have a fix. Dashes have none, because the \
          sentence needs rewording.

          It also reports a hyphen with spaces around it that separates two words in prose, such as "fast - and \
          simple". Write a comma, a colon or two sentences instead. A hyphen is fine inside compound words, in \
          ranges and in lists, and a minus sign is not a separator: a spaced hyphen is skipped when its line looks \
          like an expression (it contains an equals sign or another arithmetic operator) or when a neighbor looks \
          like code, such as camelCase names, names with underscores or digits, or calls.

          Characters listed in allow are accepted. With include-strings the rule also checks string literals.""")
      .option(OptionSpec.stringList("allow", List.of(),
          "Characters that are allowed. Each entry is either text whose characters are all allowed, or a code "
              + "point written as U+00E9."))
      .option(OptionSpec.bool("include-strings", false, "Also check the characters inside string literals."))
      .option(OptionSpec.bool("hyphen-separator", true,
          "Report a spaced hyphen that separates two words in prose."))
      .example(CodeExample.good("""
          /** Returns the value, or zero if it is missing. */
          class A {}
          """))
      .example(CodeExample.bad("""
          /** Returns the value \u2014 or zero if it is missing. */
          class A {}
          """, "The em dash is not ASCII."))
      .example(CodeExample.bad("""
          /** Returns the \u201cdefault\u201d value. */
          class A {}
          """, "Curly quotes are not ASCII; the fix turns them into straight quotes."))
      .example(CodeExample.bad("""
          // The cache is fast - and simple.
          class A {}
          """, "A spaced hyphen separates two parts of the sentence."))
      .build();

  private static final Pattern SEPARATOR = Pattern.compile("(?<=\\p{L}\\p{L}) -{1,2} (?=\\p{L}\\p{L})");

  private static final Pattern OPERATOR = Pattern.compile(" [+*/%] |\\b[+*/%]\\d|\\d[+*/%]\\b");

  private static final Pattern CODE_TOKEN =
      Pattern.compile("[_()\\[\\]{}<>=+*/%&|^~#@\\\\0-9]|\\p{Ll}\\p{Lu}|\\p{L}\\.\\p{L}|::");

  private static final Pattern OPERAND_BEFORE = Pattern.compile("[=(*/+%]\\s*$");

  private static final Pattern OPERAND_AFTER = Pattern.compile("^\\s*[)*/+%=]");

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext context) {
    Set<Integer> allowed = new HashSet<>();
    for (String entry : context.options().stringList("allow")) {
      String text = entry.strip();
      if (text.regionMatches(true, 0, "U+", 0, 2) && text.length() > 2) {
        allowed.add(Integer.parseInt(text.substring(2), 16));
      } else {
        text.codePoints().forEach(allowed::add);
      }
    }
    boolean strings = context.options().bool("include-strings");
    boolean separator = context.options().bool("hyphen-separator");
    return new FileCheck() {
      @Override
      public Set<Tree.Kind> kinds() {
        return strings ? Set.of(Tree.Kind.STRING_LITERAL) : Set.of();
      }

      @Override
      public void enter(TreePath path) {
        int start = context.startOf(path.getLeaf());
        int end = context.endOf(path.getLeaf());
        scan(context, context.source().substring(start, end), start, allowed);
      }

      @Override
      public void finish() {
        for (SourceComment comment : context.comments()) {
          scan(context, comment.text(), comment.start(), allowed);
        }
        if (separator) {
          for (Prose prose : context.prose()) {
            Matcher m = SEPARATOR.matcher(prose.text());
            while (m.find()) {
              int from = prose.sourceStart(m.start() + 1);
              if (!startsLine(context.source(), from) && !isArithmetic(prose.text(), m.start(), m.end())) {
                context.report("A hyphen is used as a sentence separator; reword the sentence or use a comma or a "
                    + "colon.", from, prose.sourceEnd(m.end() - 1));
              }
            }
          }
        }
      }
    };
  }

  private static boolean isArithmetic(String text, int start, int end) {
    int lineStart = text.lastIndexOf('\n', start) + 1;
    int lineEnd = text.indexOf('\n', end);
    String line = text.substring(lineStart, lineEnd < 0 ? text.length() : lineEnd);
    if (line.indexOf('=') >= 0 || OPERATOR.matcher(line).find()) {
      return true;
    }
    int from = start;
    while (from > lineStart && text.charAt(from - 1) != ' ') {
      from--;
    }
    int to = end;
    while (to < text.length() && text.charAt(to) != ' ' && text.charAt(to) != '\n') {
      to++;
    }
    if (isCode(text.substring(from, start)) || isCode(text.substring(end, to))) {
      return true;
    }
    return OPERAND_BEFORE.matcher(text.substring(lineStart, from)).find()
        || OPERAND_AFTER.matcher(text.substring(to, lineEnd < 0 ? text.length() : lineEnd)).find();
  }

  private static boolean isCode(String token) {
    return CODE_TOKEN.matcher(token).find();
  }

  private static boolean startsLine(String source, int offset) {
    for (int i = offset - 1; i >= 0; i--) {
      char c = source.charAt(i);
      if (c == '\n' || c == '\r' || c == '*' || c == '/') {
        return true;
      }
      if (c != ' ' && c != '\t') {
        return false;
      }
    }
    return true;
  }

  private static void scan(RuleContext context, String text, int base, Set<Integer> allowed) {
    int i = 0;
    while (i < text.length()) {
      int cp = text.codePointAt(i);
      int width = Character.charCount(cp);
      if (cp < 128 || allowed.contains(cp)) {
        i += width;
        continue;
      }
      int end = i + width;
      if (isEmoji(cp)) {
        while (end < text.length() && isEmoji(text.codePointAt(end))
            && !allowed.contains(text.codePointAt(end))) {
          end += Character.charCount(text.codePointAt(end));
        }
      }
      String replacement = replacement(cp);
      Fix fix = replacement == null ? null
          : Fix.of("Use the ASCII form.", TextEdit.replace(base + i, base + end, replacement));
      context.report(message(cp), base + i, base + end, fix);
      i = end;
    }
  }

  private static @Nullable String replacement(int cp) {
    return switch (cp) {
      case 0x2018, 0x2019 -> "'";
      case 0x201C, 0x201D -> "\"";
      case 0x2026 -> "...";
      default -> null;
    };
  }

  private static String message(int cp) {
    return switch (cp) {
      case 0x2014 -> "Em dash found; use a comma, a colon or parentheses, or reword the sentence.";
      case 0x2013 -> "En dash found; use a plain hyphen in ranges and compound words, or reword the sentence.";
      case 0x2018, 0x2019 -> "Curly single quote found; use the ASCII apostrophe.";
      case 0x201C, 0x201D -> "Curly double quote found; use the ASCII double quote.";
      case 0x2026 -> "Ellipsis character found; write three periods instead.";
      default -> {
        if (isArrow(cp)) {
          yield "Arrow symbol found; write it in words, such as 'to' or 'becomes'.";
        }
        if (isEmoji(cp)) {
          yield "Emoji found; use words instead.";
        }
        String name = Character.getName(cp);
        yield "Non-ASCII character U+" + String.format("%04X", cp) + (name == null ? "" : " (" + name.toLowerCase(Locale.ROOT)
            + ")") + " found; use ASCII text.";
      }
    };
  }

  private static boolean isArrow(int cp) {
    Character.UnicodeBlock block = Character.UnicodeBlock.of(cp);
    return block == Character.UnicodeBlock.ARROWS || block == Character.UnicodeBlock.SUPPLEMENTAL_ARROWS_A
        || block == Character.UnicodeBlock.SUPPLEMENTAL_ARROWS_B
        || block == Character.UnicodeBlock.MISCELLANEOUS_SYMBOLS_AND_ARROWS;
  }

  private static boolean isEmoji(int cp) {
    if (isArrow(cp)) {
      return false;
    }
    return Character.isEmojiPresentation(cp) || Character.isEmojiModifier(cp)
        || Character.isExtendedPictographic(cp) && cp >= 0x2000 || cp == 0xFE0F || cp == 0x200D;
  }
}
