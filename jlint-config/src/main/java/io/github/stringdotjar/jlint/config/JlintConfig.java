/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import io.github.stringdotjar.jlint.api.Glob;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.LintSettings;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/**
 * A fully resolved configuration: presets, extended files and the main file merged into one immutable view.
 *
 * <p>Project-wide values are available directly. Rule levels and options can differ per file because of
 * {@code overrides:}, so they are looked up with {@link #forFile(Path)}. Results are cached by the set of overrides
 * that match, so calling it for every file is cheap. Instances are immutable and safe to share between threads.
 *
 * <p>Example:
 *
 * <pre>{@code
 * JlintConfig config = new ConfigLoader(registry).load(Path.of("jlint.yml"));
 * if (!config.excluded(file)) {
 *   RuleSettings rules = config.forFile(file);
 *   if (rules.enabled("line-length")) {
 *     int max = rules.options("line-length").integer("max");
 *   }
 * }
 * }</pre>
 */
public final class JlintConfig {

  private final Path baseDirectory;
  private final LintSettings settings;
  private final List<String> exclude;
  private final List<Glob> excludeGlobs;
  private final @Nullable Path baseline;
  private final List<String> sources;
  private final Map<String, RuleMeta> metas;
  private final Map<String, Level> levels;
  private final Map<String, Map<String, Object>> options;
  private final List<OverrideBlock> overrides;
  private final Map<BitSet, RuleSettings> cache = new ConcurrentHashMap<>();

  JlintConfig(Path baseDirectory, LintSettings settings, List<String> exclude, @Nullable Path baseline,
      List<String> sources, Map<String, RuleMeta> metas, Map<String, Level> levels,
      Map<String, Map<String, Object>> options, List<OverrideBlock> overrides) {
    this.baseDirectory = baseDirectory;
    this.settings = settings;
    this.exclude = List.copyOf(exclude);
    this.excludeGlobs = this.exclude.stream().map(Glob::compile).toList();
    this.baseline = baseline;
    this.sources = List.copyOf(sources);
    this.metas = metas;
    this.levels = levels;
    this.options = options;
    this.overrides = List.copyOf(overrides);
  }

  /**
   * Returns the rule settings that apply to a file.
   *
   * <p>The settings start from the merged presets and files, then every override whose patterns match the file is
   * applied in order, so later overrides win for the keys they set. Files outside the base directory match no
   * override.
   *
   * @param file the file, either absolute or relative to {@link #baseDirectory()}
   * @return the settings for the file
   */
  public RuleSettings forFile(Path file) {
    String relative = relativize(file);
    BitSet matching = new BitSet(overrides.size());
    if (relative != null) {
      for (int i = 0; i < overrides.size(); i++) {
        if (overrides.get(i).matches(relative)) {
          matching.set(i);
        }
      }
    }
    return cache.computeIfAbsent(matching, this::build);
  }

  /**
   * Tells whether a file is excluded by an {@code exclude:} pattern.
   *
   * @param file the file, either absolute or relative to {@link #baseDirectory()}
   * @return {@code true} if the file must not be linted; files outside the base directory are never excluded
   */
  public boolean excluded(Path file) {
    String relative = relativize(file);
    if (relative == null) {
      return false;
    }
    for (Glob glob : excludeGlobs) {
      if (glob.matches(relative)) {
        return true;
      }
    }
    return false;
  }

  private @Nullable String relativize(Path file) {
    Path absolute = file.isAbsolute() ? file.normalize() : baseDirectory.resolve(file).normalize();
    if (!absolute.startsWith(baseDirectory)) {
      return null;
    }
    return baseDirectory.relativize(absolute).toString().replace('\\', '/');
  }

  private RuleSettings build(BitSet matching) {
    Map<String, Level> fileLevels = new TreeMap<>(levels);
    Map<String, Map<String, Object>> fileOptions = new HashMap<>();
    for (Map.Entry<String, Map<String, Object>> entry : options.entrySet()) {
      fileOptions.put(entry.getKey(), new HashMap<>(entry.getValue()));
    }
    for (int i = matching.nextSetBit(0); i >= 0; i = matching.nextSetBit(i + 1)) {
      ConfigLoader.apply(overrides.get(i).rules(), fileLevels, fileOptions);
    }
    Map<String, RuleOptions> resolved = new TreeMap<>();
    for (Map.Entry<String, RuleMeta> entry : metas.entrySet()) {
      Map<String, Object> configured = fileOptions.getOrDefault(entry.getKey(), Map.of());
      resolved.put(entry.getKey(), RuleOptions.of(entry.getValue(), configured));
    }
    return new RuleSettings(fileLevels, resolved);
  }

  /**
   * Returns the baseline file, if one is configured.
   *
   * @return the absolute path of the baseline file, or an empty optional
   */
  public Optional<Path> baseline() {
    return Optional.ofNullable(baseline);
  }

  /**
   * Returns the directory that relative paths and patterns are resolved against.
   *
   * @return the directory of the main configuration file, as an absolute normalized path
   */
  public Path baseDirectory() {
    return baseDirectory;
  }

  /**
   * Returns the project-wide settings.
   *
   * @return the settings
   */
  public LintSettings settings() {
    return settings;
  }

  /**
   * Returns every {@code exclude:} pattern from all merged sources, without duplicates.
   *
   * @return the patterns in merge order
   */
  public List<String> exclude() {
    return exclude;
  }

  /**
   * Returns the names of every source that was merged, in merge order.
   *
   * <p>Preset sources are named like {@code jlint:recommended}; files are named by their path. This is meant for
   * diagnostics such as a "print configuration" command.
   *
   * @return the source names
   */
  public List<String> sources() {
    return sources;
  }
}
