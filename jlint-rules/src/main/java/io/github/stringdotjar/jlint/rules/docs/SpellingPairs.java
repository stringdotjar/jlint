/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The curated British and American spelling pairs, loaded from the {@code spelling-pairs.txt} resource.
 *
 * <p>Both maps are keyed by the lower-case word that is wrong for the language and hold the lower-case word to
 * use instead. The resource format is described at the top of that file.
 */
final class SpellingPairs {

  private static final String RESOURCE = "spelling-pairs.txt";

  private static final List<String> OUR = List.of("", "s", "ed", "ing", "ful", "less", "able", "ite", "ites", "er",
      "ers", "hood", "hoods");
  private static final List<String> ISE = List.of("e", "es", "ed", "ing", "er", "ers", "ation", "ations", "able");
  private static final List<String> YSE = List.of("e", "ed", "ing", "er", "ers");
  private static final List<String> LL = List.of("ed", "ing", "er", "ers");

  private static final SpellingPairs INSTANCE = load();

  private final Map<String, String> toAmerican = new HashMap<>();
  private final Map<String, String> toBritish = new HashMap<>();

  private SpellingPairs() {}

  /**
   * Gives a replacement the same capitalization as the word it replaces.
   *
   * @param original the word as written
   * @param replacement the lower-case replacement
   * @return the replacement in all capitals, with a leading capital, or in lower case, like the original
   */
  static String matchCase(String original, String replacement) {
    if (original.length() > 1 && original.equals(original.toUpperCase(Locale.ROOT))) {
      return replacement.toUpperCase(Locale.ROOT);
    }
    if (Character.isUpperCase(original.charAt(0))) {
      return Character.toUpperCase(replacement.charAt(0)) + replacement.substring(1);
    }
    return replacement;
  }

  private static SpellingPairs load() {
    SpellingPairs pairs = new SpellingPairs();
    try (InputStream in = SpellingPairs.class.getResourceAsStream(RESOURCE)) {
      if (in == null) {
        throw new IllegalStateException("Missing resource " + RESOURCE);
      }
      BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
      String line;
      while ((line = reader.readLine()) != null) {
        String text = line.strip();
        if (!text.isEmpty() && text.charAt(0) != '#') {
          pairs.add(text.split("\\s+"));
        }
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return pairs;
  }

  private void add(String[] parts) {
    String group = parts[0];
    String uk = parts[1];
    String us = parts[2];
    switch (group) {
      case "both" -> {
        toAmerican.put(uk, us);
        toBritish.put(us, uk);
      }
      case "uk" -> toAmerican.put(uk, us);
      case "us" -> toBritish.put(us, uk);
      case "our" -> expand(uk, us, OUR);
      case "ise" -> expand(uk, us, ISE);
      case "yse" -> expand(uk, us, YSE);
      case "ll" -> expand(uk, us, LL);
      default -> throw new IllegalStateException("Unknown group '" + group + "' in " + RESOURCE);
    }
  }

  private void expand(String uk, String us, List<String> suffixes) {
    for (String suffix : suffixes) {
      toAmerican.put(uk + suffix, us + suffix);
      toBritish.put(us + suffix, uk + suffix);
    }
  }

  static SpellingPairs get() {
    return INSTANCE;
  }

  /**
   * Returns the words that are British spellings, with their American replacements.
   *
   * @return a map from British word to American word, in lower case
   */
  Map<String, String> toAmerican() {
    return toAmerican;
  }

  /**
   * Returns the words that are American spellings, with their British replacements.
   *
   * @return a map from American word to British word, in lower case
   */
  Map<String, String> toBritish() {
    return toBritish;
  }

}
