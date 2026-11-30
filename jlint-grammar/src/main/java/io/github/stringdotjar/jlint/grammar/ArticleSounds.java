/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Decides whether an English word starts with a vowel sound, which is what picks "an" over "a".
 *
 * <p>The letter a word starts with is only a rough guide: "hour" starts with a vowel sound and "unit" with a
 * consonant sound. This class holds the small tables that fix the common cases. When a word is genuinely debatable,
 * such as "herb" or "SQL", it answers "unknown" so that the rule stays quiet.
 */
final class ArticleSounds {

  private static final String AN_LETTERS = "AEFHILMNORSX";

  private static final Set<String> WORD_ACRONYMS = Set.of("HUD", "LAN", "RAM", "ROM", "NAT", "SIM", "NASA", "NATO",
      "SCUBA", "LASER", "RADAR", "UNESCO", "UNICEF", "OPEC", "RAID", "SOAP", "SAAS", "FIFO", "LIFO", "NUMA", "LISP",
      "FUSE", "SCSI");

  private static final Set<String> DEBATABLE_ACRONYMS =
      Set.of("SQL", "FAQ", "ASAP", "MAC", "SAP", "SAT", "SAM", "SIMD", "NES", "SNES");

  private static final Set<String> LONG_AN_ACRONYMS =
      Set.of("HTML", "HTTP", "HTTPS", "XHTML", "ASCII", "ARGB", "RGBA", "OAUTH", "XSLT", "SVG");

  private static final Set<String> LONG_A_ACRONYMS =
      Set.of("JSON", "YAML", "UUID", "UNIX", "JPEG", "UTF", "UTC", "URL", "URI", "USB");

  private static final Set<String> LOWERCASE_ACRONYMS = Set.of("url", "uri", "uuid", "usb", "utf", "ui", "ux",
      "html", "http", "https", "xml", "xhtml", "api", "id", "ide", "os", "fps", "json", "yaml", "svg", "gpu", "cpu",
      "gui", "cli", "sdk", "jdk", "jvm", "jre", "npc", "rpc", "rgb", "rgba", "io", "nio", "ascii", "dll", "ssl", "tls",
      "ssh", "ftp", "dns", "tcp", "udp", "ip", "ram", "rom", "lan");

  private static final Set<String> FUNCTION_WORDS = Set.of("and", "or", "are", "is", "as", "at", "in", "of", "on",
      "if", "it", "into", "equals");

  private static final String[] CONSONANT_SOUND_PREFIXES = {"eu", "ew", "ubiq", "ufo", "uku", "ukr", "ura", "uri",
      "uro", "usa", "use", "usu", "uta", "ute", "uti", "uto", "uvu", "unary", "unanimo", "unanimi", "once", "ouij"};

  private static final String[] X_WITH_Z_SOUND = {"xy", "xen", "xer", "xan", "xav", "xia", "xin"};

  private static final String[] VOWEL_SOUND_PREFIXES = {"hour", "honest", "honor", "honour", "heir"};

  private static final String[] DEBATABLE_PREFIXES = {"herb", "homage", "histor", "hotel", "unid", "unir"};

  private ArticleSounds() {}

  /**
   * Tells whether a word makes a function word out of an article, as in "a and b".
   *
   * @param lower the word in lowercase
   * @return {@code true} for words that never follow an article, so the article is probably a variable name
   */
  static boolean isFunctionWord(String lower) {
    return FUNCTION_WORDS.contains(lower);
  }

  /**
   * Judges a word that is written in capitals, or a well-known acronym written in lowercase.
   *
   * <p>Well-known acronyms come from the built-in tables. Any other word in capitals is read letter by letter
   * ("an HTML", "a URL") when it has two or three letters. A short word that could also be spoken as a word, such
   * as {@code MIT} or {@code NO}, gets no answer, and neither does a longer unknown word, because the rule cannot
   * tell how it is said.
   *
   * @param word the word, such as {@code URL} or {@code HTML}
   * @param lowercaseToo whether a lowercase spelling is accepted when it is a well-known acronym
   * @return {@code TRUE} when "an" is right, {@code FALSE} when "a" is right, or {@code null} when the answer is
   *     unclear or the word is not an acronym
   */
  static @Nullable Boolean acronym(String word, boolean lowercaseToo) {
    String key = word.toUpperCase(Locale.ROOT);
    boolean listed = knownAcronym(word);
    if (!isUpper(word) && !(lowercaseToo && listed)) {
      return null;
    }
    if (DEBATABLE_ACRONYMS.contains(key)) {
      return null;
    }
    if (WORD_ACRONYMS.contains(key) || LONG_A_ACRONYMS.contains(key)) {
      return Boolean.FALSE;
    }
    if (LONG_AN_ACRONYMS.contains(key)) {
      return Boolean.TRUE;
    }
    if (key.length() > 3) {
      return null;
    }
    boolean wordLike = "FHLMNRSX".indexOf(key.charAt(0)) >= 0 && "AEIOU".indexOf(key.charAt(1)) >= 0;
    return wordLike ? null : letter(key.charAt(0));
  }

  /**
   * Tells whether a word is one of the acronyms in the built-in tables, in either letter case.
   *
   * @param word the word
   * @return {@code true} for a listed acronym
   */
  static boolean knownAcronym(String word) {
    String key = word.toUpperCase(Locale.ROOT);
    return LOWERCASE_ACRONYMS.contains(word.toLowerCase(Locale.ROOT)) || WORD_ACRONYMS.contains(key)
        || LONG_A_ACRONYMS.contains(key) || LONG_AN_ACRONYMS.contains(key) || DEBATABLE_ACRONYMS.contains(key);
  }

  /**
   * Judges a single letter by how its name is spoken, as in "an X" or "a B".
   *
   * @param letter the letter in either case
   * @return {@code TRUE} for letters such as {@code F} ("eff") and {@code FALSE} for letters such as {@code B}
   */
  static Boolean letter(char letter) {
    return AN_LETTERS.indexOf(Character.toUpperCase(letter)) >= 0;
  }

  /**
   * Judges an ordinary word by its sound.
   *
   * @param lower the word in lowercase letters
   * @return {@code TRUE} for a vowel sound, {@code FALSE} for a consonant sound, or {@code null} when it is
   *     debatable
   */
  static @Nullable Boolean word(String lower) {
    char first = lower.charAt(0);
    for (String prefix : DEBATABLE_PREFIXES) {
      if (lower.startsWith(prefix)) {
        return null;
      }
    }
    for (String prefix : VOWEL_SOUND_PREFIXES) {
      if (lower.startsWith(prefix)) {
        return Boolean.TRUE;
      }
    }
    if (lower.startsWith("one") && !lower.startsWith("oner")) {
      return Boolean.FALSE;
    }
    if (first == 'x') {
      return !startsWithAny(lower, X_WITH_Z_SOUND);
    }
    if (lower.length() > 3 && lower.startsWith("uni") && "nmdr".indexOf(lower.charAt(3)) < 0) {
      return Boolean.FALSE;
    }
    for (String prefix : CONSONANT_SOUND_PREFIXES) {
      if (lower.startsWith(prefix)) {
        return Boolean.FALSE;
      }
    }
    return "aeiou".indexOf(first) >= 0;
  }

  private static boolean startsWithAny(String word, String[] prefixes) {
    for (String prefix : prefixes) {
      if (word.startsWith(prefix)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isUpper(String word) {
    int letters = 0;
    for (int i = 0; i < word.length(); i++) {
      char c = word.charAt(i);
      if (Character.isLowerCase(c)) {
        return false;
      }
      if (Character.isUpperCase(c)) {
        letters++;
      }
    }
    return letters >= 2;
  }
}
