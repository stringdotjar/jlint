/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

/**
 * Writes a count together with the right form of its noun, so messages never say "1 files".
 *
 * <p>Think of it as the small sign at a shop till that reads "1 item" or "3 items". Every message that shows a number
 * of things should go through {@link #count(long, String)}:
 *
 * <pre>{@code
 * Plurals.count(1, "fix");     // "1 fix"
 * Plurals.count(2, "fix");     // "2 fixes"
 * Plurals.count(0, "entry");   // "0 entries"
 * Plurals.count(3, "info", "infos");
 * }</pre>
 */
public final class Plurals {

  private Plurals() {}

  /**
   * Writes a count with a noun, forming the plural by the regular English rules.
   *
   * <p>A noun that ends in {@code s}, {@code x}, {@code z}, {@code ch} or {@code sh} gets {@code es}; a noun that
   * ends in a consonant followed by {@code y} changes the {@code y} to {@code ies}; every other noun gets {@code s}.
   * Use {@link #count(long, String, String)} for irregular nouns.
   *
   * @param count the number of things
   * @param singular the noun in the singular, such as {@code fix}
   * @return the count, a space and the noun, such as {@code 1 fix} or {@code 2 fixes}
   */
  public static String count(long count, String singular) {
    return count(count, singular, count == 1 ? singular : pluralOf(singular));
  }

  /**
   * Writes a count with a noun whose plural is given.
   *
   * @param count the number of things
   * @param singular the noun used when the count is exactly one
   * @param plural the noun used for every other count, including zero
   * @return the count, a space and the matching noun
   */
  public static String count(long count, String singular, String plural) {
    return count + " " + (count == 1 ? singular : plural);
  }

  private static String pluralOf(String noun) {
    int n = noun.length();
    if (n >= 2 && noun.charAt(n - 1) == 'y' && "aeiou".indexOf(noun.charAt(n - 2)) < 0) {
      return noun.substring(0, n - 1) + "ies";
    }
    if (noun.endsWith("s") || noun.endsWith("x") || noun.endsWith("z") || noun.endsWith("ch")
        || noun.endsWith("sh")) {
      return noun + "es";
    }
    return noun + "s";
  }
}
