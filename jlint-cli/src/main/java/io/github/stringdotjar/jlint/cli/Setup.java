/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleProvider;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import io.github.stringdotjar.jlint.config.JlintConfig;
import io.github.stringdotjar.jlint.config.Suggestions;
import io.github.stringdotjar.jlint.doc.ProseExtractor;
import io.github.stringdotjar.jlint.engine.LintRequest;
import io.github.stringdotjar.jlint.engine.Linter;
import io.github.stringdotjar.jlint.report.ReportContext;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * Builds the linter and the request from the command-line options, for the commands that lint files.
 *
 * <p>This is the CLI's counterpart of the Gradle worker: it loads the configuration, narrows the rules when
 * {@code --rule} is given, and maps the typed-tier, baseline and cache options onto a {@link LintRequest}.
 */
final class Setup {

  /** The options without a value that every linting command accepts. */
  static final Set<String> FLAGS = Set.of("typed", "clear-cache");

  /** The options with a value that every linting command accepts. */
  static final Set<String> VALUED = Set.of("classpath", "release", "rule");

  /**
   * The baseline options without a value, for the commands that read a baseline.
   *
   * <p>{@code jlint baseline} leaves them out, because it always records every finding and never reads a baseline.
   */
  static final Set<String> BASELINE_FLAGS = Set.of("no-baseline");

  /** The baseline options with a value, for the commands that read a baseline. */
  static final Set<String> BASELINE_VALUED = Set.of("baseline");

  private Setup() {}

  /**
   * Merges two option name sets.
   *
   * @param first the first set
   * @param second the second set
   * @return an immutable set with the names of both
   */
  static Set<String> union(Set<String> first, Set<String> second) {
    Set<String> all = new TreeSet<>(first);
    all.addAll(second);
    return Set.copyOf(all);
  }

  /**
   * Prepares a linting run.
   *
   * @param env the environment
   * @param rules the available rules
   * @param changedAllowed whether {@code --changed} is meaningful for the command
   * @return the prepared run
   * @throws UsageException if an option or a path is invalid
   * @throws ConfigException if the configuration is invalid
   * @throws IOException if the cache cannot be cleared
   */
  static Prepared prepare(Env env, Rules rules, boolean changedAllowed)
      throws UsageException, ConfigException, IOException {
    Path base = env.baseDir();
    RuleRegistry registry = rules.registry();
    JlintConfig config = config(env, rules, base);
    Set<String> selected = selected(env, registry);
    RuleRegistry effective = selected.isEmpty() ? registry : subset(registry, selected);
    Linter linter = new Linter(effective, config, ProseExtractor::extract);
    LintRequest.Builder builder = LintRequest.builder().baseDirectory(base);
    paths(env, base, builder, changedAllowed && env.args().has("changed"));
    boolean typed = env.args().has("typed");
    List<Path> classpath = new ArrayList<>();
    for (String value : env.args().values("classpath")) {
      for (String entry : value.split(File.pathSeparator)) {
        if (!entry.isBlank()) {
          classpath.add(env.resolve(entry.strip()));
        }
      }
    }
    if (!classpath.isEmpty()) {
      typed = true;
    }
    builder.typed(typed).classpath(classpath);
    @Nullable String release = env.args().value("release");
    if (release != null) {
      builder.release(release(release));
    }
    @Nullable String baseline = env.args().value("baseline");
    if (baseline != null && env.args().has("no-baseline")) {
      throw new UsageException("Use either --baseline or --no-baseline, not both.");
    }
    if (baseline != null) {
      builder.baseline(env.resolve(baseline));
    }
    builder.useBaseline(!env.args().has("no-baseline"));
    @Nullable Path cache = cacheDir(env, base);
    if (cache != null) {
      if (env.args().has("clear-cache")) {
        Linter.clearCache(cache);
      }
      builder.cacheDir(cache);
    }
    ReportContext context = new ReportContext(base, registry.metas(), Version.get());
    return new Prepared(linter, builder.build(), context, config, selected, base);
  }

  private static JlintConfig config(Env env, Rules rules, Path base) throws UsageException, ConfigException {
    ConfigLoader loader = new ConfigLoader(rules.registry(), rules.loader());
    @Nullable String given = env.args().value("config");
    if (given != null) {
      Path file = env.resolve(given);
      if (!Files.isRegularFile(file)) {
        throw new UsageException("The configuration file " + file + " does not exist.");
      }
      return loader.load(file);
    }
    Optional<Path> found = ConfigLoader.find(base);
    return found.isPresent() ? loader.load(found.get()) : loader.defaults(base);
  }

  private static Set<String> selected(Env env, RuleRegistry registry) throws UsageException {
    Set<String> ids = new TreeSet<>();
    List<String> known = new ArrayList<>();
    for (RuleMeta meta : registry.metas()) {
      known.add(meta.id());
    }
    for (String id : env.args().values("rule")) {
      if (registry.meta(id).isEmpty()) {
        throw new UsageException("Unknown rule '" + id + "'." + Suggestions.hint(id, known));
      }
      ids.add(id);
    }
    return ids;
  }

  private static RuleRegistry subset(RuleRegistry registry, Set<String> selected) {
    List<RuleProvider> providers = new ArrayList<>();
    for (RuleProvider provider : registry.providers()) {
      List<Rule> kept = new ArrayList<>();
      for (Rule rule : provider.rules()) {
        if (selected.contains(rule.meta().id())) {
          kept.add(rule);
        }
      }
      if (!kept.isEmpty()) {
        providers.add(new Subset(provider.id(), kept));
      }
    }
    return RuleRegistry.of(providers);
  }

  private static void paths(Env env, Path base, LintRequest.Builder builder, boolean changed)
      throws UsageException {
    List<Path> given = new ArrayList<>();
    for (String text : env.args().positionals()) {
      Path path = env.resolve(text);
      if (!Files.exists(path)) {
        throw new UsageException("The path " + path + " does not exist.");
      }
      given.add(path);
    }
    if (given.isEmpty()) {
      given.add(base);
    }
    if (!changed) {
      for (Path path : given) {
        if (Files.isDirectory(path)) {
          builder.root(path);
        } else {
          builder.file(path);
        }
      }
      return;
    }
    List<Path> files = GitFiles.changed(base);
    int kept = 0;
    for (Path file : files) {
      for (Path path : given) {
        if (file.startsWith(path)) {
          builder.file(file);
          kept++;
          break;
        }
      }
    }
    if (kept == 0) {
      env.status("No changed Java files.");
    }
  }

  private static int release(String text) throws UsageException {
    try {
      int value = Integer.parseInt(text.strip());
      if (value < 8) {
        throw new UsageException("--release must be at least 8, but was " + value + ".");
      }
      return value;
    } catch (NumberFormatException e) {
      throw new UsageException("--release expects a number, but got '" + text + "'.");
    }
  }

  private static @Nullable Path cacheDir(Env env, Path base) throws UsageException {
    if (env.args().has("no-cache")) {
      return null;
    }
    @Nullable String given = env.args().value("cache-dir");
    if (given != null) {
      return env.resolve(given);
    }
    if (Files.isDirectory(base.resolve("build"))) {
      return base.resolve("build").resolve("jlint-cache");
    }
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(base.toString().getBytes(StandardCharsets.UTF_8));
      String key = HexFormat.of().formatHex(digest).substring(0, 16);
      return Path.of(System.getProperty("java.io.tmpdir")).resolve("jlint-cache").resolve(key);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("Every Java runtime supports SHA-256.", e);
    }
  }

  private record Subset(String id, List<Rule> rules) implements RuleProvider {}

  /**
   * Everything a linting command needs to run.
   *
   * @param linter the linter, restricted to the {@code --rule} selection
   * @param request what to lint
   * @param context report information for the whole registry
   * @param config the resolved configuration
   * @param selected the rule ids from {@code --rule}, or an empty set for all rules
   * @param baseDir the base directory
   */
  record Prepared(Linter linter, LintRequest request, ReportContext context, JlintConfig config,
      Set<String> selected, Path baseDir) {

    /**
     * Drops findings of rules that {@code --rule} did not select.
     *
     * @param findings the findings
     * @return the findings of the selected rules, or all of them when no rule was selected
     */
    List<Finding> select(List<Finding> findings) {
      if (selected.isEmpty()) {
        return findings;
      }
      List<Finding> kept = new ArrayList<>();
      for (Finding finding : findings) {
        if (selected.contains(finding.ruleId())) {
          kept.add(finding);
        }
      }
      return kept;
    }
  }
}
