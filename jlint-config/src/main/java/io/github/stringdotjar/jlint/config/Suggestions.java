/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import java.util.Collection;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Finds the closest known name to a misspelled one, for "did you mean" hints.
 *
 * <p>Distances are measured with the optimal string alignment variant of the Damerau-Levenshtein distance, so
 * swapping two neighboring letters counts as one mistake. A candidate is only suggested when it is close enough to be
 * a plausible typo: at most two edits away, or a third of the input's length for longer names, or when one name is a
 * prefix of the other.
 */
public final class Suggestions {

  private Suggestions() {}

  /**
   * Returns the candidate closest to an input, if any is close enough.
   *
   * @param input the unknown name the user wrote
   * @param candidates the known names
   * @return the best candidate, or an empty optional if none is a plausible match; ties go to the candidate that
   *     comes first in iteration order
   */
  public static Optional<String> closest(String input, Collection<String> candidates) {
    @Nullable String best = null;
    int bestDistance = Integer.MAX_VALUE;
    int limit = Math.max(2, input.length() / 3);
    for (String candidate : candidates) {
      int distance = distance(input, candidate);
      boolean prefix = input.length() >= 3 && candidate.length() >= 3
          && (candidate.startsWith(input) || input.startsWith(candidate));
      if ((distance <= limit || prefix) && distance < bestDistance) {
        best = candidate;
        bestDistance = distance;
      }
    }
    return Optional.ofNullable(best);
  }

  /**
   * Formats a hint sentence for an input, or returns an empty string when there is nothing to suggest.
   *
   * @param input the unknown name the user wrote
   * @param candidates the known names
   * @return a string such as {@code " Did you mean 'warn'?"} with a leading space, or {@code ""}
   */
  public static String hint(String input, Collection<String> candidates) {
    return closest(input, candidates).map(match -> " Did you mean '" + match + "'?").orElse("");
  }

  /**
   * Computes the edit distance between two strings.
   *
   * @param a the first string
   * @param b the second string
   * @return the number of insertions, deletions, substitutions and adjacent swaps needed to turn {@code a} into
   *     {@code b}
   */
  public static int distance(String a, String b) {
    int[][] d = new int[a.length() + 1][b.length() + 1];
    for (int i = 0; i <= a.length(); i++) {
      d[i][0] = i;
    }
    for (int j = 0; j <= b.length(); j++) {
      d[0][j] = j;
    }
    for (int i = 1; i <= a.length(); i++) {
      for (int j = 1; j <= b.length(); j++) {
        int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
        int value = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
        if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
          value = Math.min(value, d[i - 2][j - 2] + 1);
        }
        d[i][j] = value;
      }
    }
    return d[a.length()][b.length()];
  }
}
