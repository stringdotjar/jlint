/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * The American English word list used by the spelling rule.
 *
 * <p>The list is derived from SCOWL (see {@code SCOWL-LICENSE.txt} in the module resources) and already contains the
 * inflected forms of each word, so a lookup is a plain membership test. It is read from a gzip resource the first
 * time it is needed and then shared by the whole JVM.
 *
 * <p>All words are stored lowercase in one sorted byte array, which keeps the memory use small (a few megabytes)
 * and lets {@link #contains(CharSequence, int, int)} answer without creating any objects: it binary searches the
 * array and folds the case of the question while comparing.
 */
final class Dictionary {

  private static final String WORDS = "en_US.txt.gz";
  private static final String TECH = "tech-words.txt";

  private final byte[] blob;
  private final int[] starts;
  private final int[] byLength;
  private final int[] lengthStart;
  private final Set<String> tech;

  private Dictionary(byte[] blob, int[] starts, int[] byLength, int[] lengthStart, Set<String> tech) {
    this.blob = blob;
    this.starts = starts;
    this.byLength = byLength;
    this.lengthStart = lengthStart;
    this.tech = tech;
  }

  /**
   * Returns the shared dictionary, loading it on first use.
   *
   * @return the dictionary
   * @throws UncheckedIOException if the bundled word list cannot be read
   */
  static Dictionary get() {
    return Holder.INSTANCE;
  }

  /**
   * Loads the dictionary from the bundled resources.
   *
   * @return a new dictionary
   * @throws UncheckedIOException if a resource is missing or unreadable
   */
  static Dictionary load() {
    try {
      byte[] blob;
      try (InputStream in = open(WORDS)) {
        blob = new GZIPInputStream(new BufferedInputStream(in)).readAllBytes();
      }
      int words = 0;
      for (byte b : blob) {
        if (b == '\n') {
          words++;
        }
      }
      int[] starts = new int[words + 1];
      int maxLength = 0;
      int index = 0;
      int lineStart = 0;
      for (int i = 0; i < blob.length; i++) {
        if (blob[i] == '\n') {
          starts[index++] = lineStart;
          maxLength = Math.max(maxLength, i - lineStart);
          lineStart = i + 1;
        }
      }
      starts[words] = blob.length;
      int[] lengthStart = new int[maxLength + 2];
      for (int w = 0; w < words; w++) {
        lengthStart[wordLength(starts, w) + 1]++;
      }
      for (int l = 1; l < lengthStart.length; l++) {
        lengthStart[l] += lengthStart[l - 1];
      }
      int[] cursor = Arrays.copyOf(lengthStart, lengthStart.length);
      int[] byLength = new int[words];
      for (int w = 0; w < words; w++) {
        byLength[cursor[wordLength(starts, w)]++] = w;
      }
      Set<String> tech = new HashSet<>();
      try (InputStream in = open(TECH)) {
        for (String word : new String(in.readAllBytes(), StandardCharsets.US_ASCII).split("\\s+")) {
          if (!word.isEmpty()) {
            tech.add(word);
          }
        }
      }
      return new Dictionary(blob, starts, byLength, lengthStart, Set.copyOf(tech));
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read the bundled word list.", e);
    }
  }

  private static InputStream open(String name) throws IOException {
    InputStream in = Dictionary.class.getResourceAsStream(name);
    if (in == null) {
      throw new IOException("Missing resource " + name);
    }
    return in;
  }

  private static int wordLength(int[] starts, int word) {
    return starts[word + 1] - starts[word] - 1;
  }

  /**
   * Returns the number of words in the list.
   *
   * @return the word count, not counting the programming terms
   */
  int size() {
    return starts.length - 1;
  }

  /**
   * Tells whether a slice of text is a known word, ignoring letter case.
   *
   * <p>Only the letters a to z and apostrophes (plain or curly) can match, so a slice with any other character is
   * never known.
   *
   * @param text the text holding the word
   * @param start the first index of the word
   * @param end the exclusive end index of the word
   * @return {@code true} if the word is in the list
   */
  boolean contains(CharSequence text, int start, int end) {
    int length = end - start;
    if (length < 1 || length >= lengthStart.length - 1) {
      return false;
    }
    for (int i = start; i < end; i++) {
      char c = text.charAt(i);
      if (!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '\'' || c == '\u2019')) {
        return false;
      }
    }
    int low = 0;
    int high = size() - 1;
    while (low <= high) {
      int mid = (low + high) >>> 1;
      int order = compare(mid, text, start, end);
      if (order < 0) {
        low = mid + 1;
      } else if (order > 0) {
        high = mid - 1;
      } else {
        return true;
      }
    }
    return false;
  }

  /**
   * Tells whether a word is known, ignoring letter case.
   *
   * @param word the word
   * @return {@code true} if the word is in the list
   */
  boolean contains(String word) {
    return contains(word, 0, word.length());
  }

  /**
   * Tells whether a lowercase word is one of the bundled programming terms, such as {@code javadoc} or {@code enum}.
   *
   * @param lower the word in lowercase
   * @return {@code true} for a known term
   */
  boolean isTech(String lower) {
    return tech.contains(lower);
  }

  /**
   * Finds words that are close to a misspelled one.
   *
   * <p>A candidate is close when it differs by at most two single-letter edits (insert, delete, replace, or swap
   * two neighbors). Closer words come first. Among equally close words, a rearrangement of the same letters (the
   * classic "teh" for "the") comes first, then words that keep the first letter, then words of the same length, then
   * alphabetical order. Only words whose length is within two letters of the
   * question are compared, using a bucket per length, so a search looks at a fraction of the list.
   *
   * @param word the misspelled word, in any letter case
   * @param max the maximum number of suggestions
   * @return the suggestions in lowercase, best first; empty if nothing is close or the word is very short or long
   */
  String[] suggest(String word, int max) {
    int n = word.length();
    if (n < 3 || n > 24 || max < 1) {
      return new String[0];
    }
    char[] query = word.toLowerCase(Locale.ROOT).toCharArray();
    boolean hasApostrophe = word.indexOf('\'') >= 0;
    int[] best = new int[max];
    int[] score = new int[max];
    int found = 0;
    int[] letters = new int[128];
    int[] before = new int[n + 1];
    int[] row = new int[n + 1];
    int[] after = new int[n + 1];
    for (int length = Math.max(1, n - 2); length <= n + 2 && length < lengthStart.length - 1; length++) {
      for (int k = lengthStart[length]; k < lengthStart[length + 1]; k++) {
        int w = byLength[k];
        int distance = distance(query, starts[w], length, before, row, after);
        if (distance > 2 || apostrophe(starts[w], length) && !hasApostrophe) {
          continue;
        }
        int value = distance * 1000 + (blob[starts[w]] == query[0] ? 0 : 100) + Math.abs(length - n) * 10
            - (length == n && distance > 0 && sameLetters(query, starts[w], letters) ? 50 : 0);
        int at = found;
        while (at > 0 && (score[at - 1] > value || score[at - 1] == value && compare(best[at - 1], w) > 0)) {
          at--;
        }
        if (at >= max) {
          continue;
        }
        int last = Math.min(found, max - 1);
        for (int m = last; m > at; m--) {
          best[m] = best[m - 1];
          score[m] = score[m - 1];
        }
        best[at] = w;
        score[at] = value;
        found = Math.min(found + 1, max);
      }
    }
    String[] out = new String[found];
    for (int i = 0; i < found; i++) {
      out[i] = new String(blob, starts[best[i]], wordLength(starts, best[i]), StandardCharsets.US_ASCII);
    }
    return out;
  }

  private boolean sameLetters(char[] query, int from, int[] counts) {
    Arrays.fill(counts, 0);
    for (int i = 0; i < query.length; i++) {
      counts[query[i] & 127]++;
      counts[blob[from + i] & 127]--;
    }
    for (int count : counts) {
      if (count != 0) {
        return false;
      }
    }
    return true;
  }

  private boolean apostrophe(int from, int length) {
    for (int i = from; i < from + length; i++) {
      if (blob[i] == '\'') {
        return true;
      }
    }
    return false;
  }

  private int compare(int word, CharSequence text, int start, int end) {
    int from = starts[word];
    int length = starts[word + 1] - from - 1;
    int n = Math.min(length, end - start);
    for (int i = 0; i < n; i++) {
      int a = blob[from + i];
      int b = text.charAt(start + i);
      if (b >= 'A' && b <= 'Z') {
        b += 'a' - 'A';
      } else if (b == '\u2019') {
        b = '\'';
      }
      if (a != b) {
        return a - b;
      }
    }
    return length - (end - start);
  }

  private int compare(int first, int second) {
    int a = starts[first];
    int b = starts[second];
    int la = starts[first + 1] - a - 1;
    int lb = starts[second + 1] - b - 1;
    int n = Math.min(la, lb);
    for (int i = 0; i < n; i++) {
      if (blob[a + i] != blob[b + i]) {
        return blob[a + i] - blob[b + i];
      }
    }
    return la - lb;
  }

  private int distance(char[] query, int from, int length, int[] before, int[] row, int[] after) {
    int n = query.length;
    int[] two = before;
    int[] one = row;
    int[] cur = after;
    for (int i = 0; i <= n; i++) {
      one[i] = i;
    }
    int previousMin = 0;
    for (int j = 1; j <= length; j++) {
      cur[0] = j;
      int min = cur[0];
      byte c = blob[from + j - 1];
      for (int i = 1; i <= n; i++) {
        int cost = query[i - 1] == c ? 0 : 1;
        int value = Math.min(Math.min(one[i] + 1, cur[i - 1] + 1), one[i - 1] + cost);
        if (i > 1 && j > 1 && query[i - 1] == blob[from + j - 2] && query[i - 2] == c) {
          value = Math.min(value, two[i - 2] + 1);
        }
        cur[i] = value;
        min = Math.min(min, value);
      }
      if (min > 2 && previousMin > 2) {
        return 3;
      }
      previousMin = min;
      int[] swap = two;
      two = one;
      one = cur;
      cur = swap;
    }
    return one[n];
  }

  private static final class Holder {
    private static final Dictionary INSTANCE = load();
  }
}
