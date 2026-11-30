/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.languagetool;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import org.languagetool.JLanguageTool;
import org.languagetool.Languages;
import org.languagetool.rules.CategoryId;
import org.languagetool.rules.Rule;
import org.languagetool.rules.RuleMatch;

/**
 * Runs LanguageTool on plain text, with one engine per thread and a cache of finished checks.
 *
 * <p>Building a {@link JLanguageTool} loads thousands of rules and takes seconds, and it is not thread safe. This
 * class therefore creates the engine lazily, once per thread, and rebuilds it only when the settings change. A
 * cache keyed by a hash of the text and the settings means that text which appears again during a run, such as a
 * repeated sentence in many files, is checked only once.
 */
final class Checker {

  private static final int MAX_CACHE = 20_000;
  private static final int MAX_SUGGESTIONS = 3;
  private static final Pattern TAGS = Pattern.compile("</?[a-zA-Z][^>]*>");

  private static final ConcurrentHashMap<String, List<Hit>> CACHE = new ConcurrentHashMap<>();
  private static final AtomicLong CHECKS = new AtomicLong();
  private static final ThreadLocal<Engine> ENGINE = new ThreadLocal<>();

  private Checker() {}

  /**
   * Checks a text.
   *
   * @param text the plain text
   * @param settings the rule ids, categories and ignored words to apply
   * @return the matches, never {@code null}; the list must not be modified
   */
  static List<Hit> check(String text, Settings settings) {
    String key = settings.signature() + ":" + hash(text);
    List<Hit> cached = CACHE.get(key);
    if (cached != null) {
      return cached;
    }
    List<Hit> hits = run(text, settings);
    if (CACHE.size() >= MAX_CACHE) {
      CACHE.clear();
    }
    CACHE.put(key, hits);
    return hits;
  }

  /**
   * Finds the rule and category ids of the settings that this LanguageTool version does not know.
   *
   * <p>LanguageTool silently ignores unknown ids, so a typo in a configuration would otherwise do nothing and
   * nobody would notice. Listing the known ids needs a loaded engine, which is why this is a note at run time and
   * not a check when the configuration loads.
   *
   * @param settings the settings to check
   * @return one sentence for every unknown id, in option order; empty if every id is known
   */
  static List<String> unknownIds(Settings settings) {
    Engine engine = engine(settings);
    List<String> problems = new ArrayList<>();
    for (String id : settings.disabledRules()) {
      if (!engine.rules.contains(id)) {
        problems.add(unknown("disabled-rules", id, "rule"));
      }
    }
    for (String id : settings.enabledRules()) {
      if (!engine.rules.contains(id)) {
        problems.add(unknown("enabled-rules", id, "rule"));
      }
    }
    for (String id : settings.disabledCategories()) {
      if (!engine.categories.contains(id)) {
        problems.add(unknown("disabled-categories", id, "category"));
      }
    }
    return problems;
  }

  /**
   * Returns how many texts were really sent to LanguageTool since the JVM started.
   *
   * @return the number of uncached checks
   */
  static long checks() {
    return CHECKS.get();
  }

  /** Forgets every cached result. */
  static void clearCache() {
    CACHE.clear();
  }

  private static String unknown(String option, String id, String kind) {
    return "Rule 'languagetool' lists '" + id + "' in its " + option + " option, but this version of LanguageTool has "
        + "no " + kind + " with that id, so the entry does nothing. Check the spelling.";
  }

  private static Engine engine(Settings settings) {
    Engine engine = ENGINE.get();
    if (engine == null || !engine.signature.equals(settings.signature())) {
      engine = new Engine(settings);
      ENGINE.set(engine);
    }
    return engine;
  }

  private static List<Hit> run(String text, Settings settings) {
    Engine engine = engine(settings);
    CHECKS.incrementAndGet();
    List<RuleMatch> matches;
    try {
      matches = engine.tool.check(text);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    List<Hit> hits = new ArrayList<>();
    for (RuleMatch match : matches) {
      int from = match.getFromPos();
      int to = match.getToPos();
      if (to <= from || to > text.length() || ignored(text, from, to, settings.ignore())) {
        continue;
      }
      List<String> suggestions = new ArrayList<>();
      for (String s : match.getSuggestedReplacements()) {
        if (suggestions.size() < MAX_SUGGESTIONS) {
          suggestions.add(s);
        }
      }
      boolean single = match.getSuggestedReplacements().size() == 1;
      hits.add(new Hit(from, to, message(match, suggestions), suggestions, single,
          single ? suggestions.getFirst() : ""));
    }
    return List.copyOf(hits);
  }

  private static String message(RuleMatch match, List<String> suggestions) {
    String text = TAGS.matcher(match.getMessage()).replaceAll("").strip();
    if (text.isEmpty()) {
      text = match.getRule().getDescription();
    }
    StringBuilder out = new StringBuilder(text).append(" (").append(match.getRule().getId()).append(')');
    if (!suggestions.isEmpty()) {
      out.append(" Suggestions: ").append(String.join(", ", suggestions)).append('.');
    }
    return out.toString();
  }

  private static boolean ignored(String text, int from, int to, Set<String> words) {
    if (words.isEmpty()) {
      return false;
    }
    int i = from;
    while (i < to) {
      while (i < to && !Character.isLetterOrDigit(text.charAt(i))) {
        i++;
      }
      int start = i;
      while (i < to && (Character.isLetterOrDigit(text.charAt(i)) || text.charAt(i) == '\'')) {
        i++;
      }
      if (i > start && words.contains(text.substring(start, i).toLowerCase(Locale.ROOT))) {
        return true;
      }
    }
    return false;
  }

  private static String hash(String text) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static final class Engine {

    private final String signature;
    private final JLanguageTool tool;
    private final Set<String> rules = new HashSet<>();
    private final Set<String> categories = new HashSet<>();

    Engine(Settings settings) {
      this.signature = settings.signature();
      this.tool = new JLanguageTool(Languages.getLanguageForShortCode("en-US"));
      for (Rule rule : tool.getAllRules()) {
        rules.add(rule.getId());
        categories.add(rule.getCategory().getId().toString());
      }
      for (String category : settings.disabledCategories()) {
        tool.disableCategory(new CategoryId(category));
      }
      for (String id : settings.disabledRules()) {
        tool.disableRule(id);
      }
      for (String id : settings.enabledRules()) {
        tool.enableRule(id);
      }
    }
  }

  /**
   * The settings that change what LanguageTool reports.
   *
   * @param disabledRules LanguageTool rule ids to turn off
   * @param enabledRules LanguageTool rule ids to turn on, which wins over {@code disabledRules}
   * @param disabledCategories LanguageTool category ids to turn off
   * @param ignore lowercase words whose matches are dropped
   */
  record Settings(List<String> disabledRules, List<String> enabledRules, List<String> disabledCategories,
      Set<String> ignore) {

    String signature() {
      return disabledRules + "|" + enabledRules + "|" + disabledCategories + "|" + new TreeSet<>(ignore);
    }
  }
}
