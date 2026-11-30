/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.docs;

import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.config.JsonSchemaGenerator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Renders the reference documentation of every registered rule, the presets and the configuration file.
 *
 * <p>The pages are built only from code: the rule metadata, the presets as the configuration loader resolves them,
 * and the JSON Schema. That way the documentation can never drift from the tool, and a build can check that the
 * committed pages are current. Think of it as a printing press: the metadata is the type that was set once, and every
 * run prints the same pages until the type changes.
 *
 * <p>The output, with paths relative to the documentation directory, is:
 *
 * <ul>
 *   <li>{@code rules/README.md}, the index of all rules grouped by category;
 *   <li>{@code rules/<file>.md}, one page per rule, named by {@link #fileName(String)};
 *   <li>{@code presets.md}, what each built-in preset turns on;
 *   <li>{@code configuration.md}, the reference of {@code jlint.yml};
 *   <li>{@code jlint.schema.json}, the JSON Schema of {@code jlint.yml}.
 * </ul>
 *
 * <p>Example:
 *
 * <pre>{@code
 * DocsGenerator generator = DocsGenerator.load(Thread.currentThread().getContextClassLoader());
 * generator.write(Path.of("docs"));
 * List<String> stale = generator.stale(Path.of("docs")); // empty right after write()
 * }</pre>
 */
public final class DocsGenerator {

  /** The directory below the output directory that holds the rule pages, written with a trailing slash. */
  public static final String RULES_DIRECTORY = "rules/";

  private final RuleRegistry registry;
  private final PresetLevels presets;
  private final String configurationTemplate;

  DocsGenerator(RuleRegistry registry, PresetLevels presets, String configurationTemplate) {
    this.registry = registry;
    this.presets = presets;
    this.configurationTemplate = configurationTemplate;
  }

  /**
   * Creates a generator for every rule provider and preset fragment that a class loader can see.
   *
   * @param loader the class loader to search for rule providers and preset fragments
   * @return the generator
   * @throws IllegalStateException if a preset is invalid or a bundled page template is missing
   */
  public static DocsGenerator load(ClassLoader loader) {
    RuleRegistry registry = RuleRegistry.load(loader);
    return new DocsGenerator(registry, PresetLevels.resolve(registry, loader), ConfigurationPage.template());
  }

  /**
   * Returns the file name of a rule's page.
   *
   * <p>The name is the rule identifier with {@code .md} appended. A namespaced identifier such as
   * {@code jlint/parse-error} cannot be a file name as is, so its slash becomes two hyphens:
   * {@code jlint--parse-error.md}. Rule identifiers never contain two hyphens in a row, so no two rules share a
   * name.
   *
   * @param ruleId the rule identifier
   * @return the file name, without a directory
   */
  public static String fileName(String ruleId) {
    return ruleId.replace("/", "--") + ".md";
  }

  /**
   * Renders every page.
   *
   * @return the content of every page, keyed by its path relative to the documentation directory, such as
   *     {@code rules/naming.md}; always in the same order for the same input
   */
  public SortedMap<String, String> render() {
    SortedMap<String, String> pages = new TreeMap<>();
    RulePages rules = new RulePages(registry, presets);
    pages.put(RULES_DIRECTORY + "README.md", rules.index());
    for (RuleMeta meta : registry.metas()) {
      pages.put(RULES_DIRECTORY + fileName(meta.id()), rules.page(meta));
    }
    pages.put("presets.md", PresetsPage.render(registry, presets));
    pages.put("configuration.md", ConfigurationPage.render(configurationTemplate, registry, presets));
    pages.put("jlint.schema.json", JsonSchemaGenerator.generate(registry.metas()) + "\n");
    return pages;
  }

  /**
   * Writes every page into a directory and removes rule pages that no longer belong to a rule.
   *
   * <p>Files outside the {@code rules} directory that the generator does not produce, such as hand-written guides,
   * are left alone.
   *
   * @param directory the documentation directory, created when missing
   * @throws IOException if a file cannot be written or removed
   */
  public void write(Path directory) throws IOException {
    SortedMap<String, String> pages = render();
    for (Map.Entry<String, String> page : pages.entrySet()) {
      Path file = directory.resolve(page.getKey());
      Files.createDirectories(file.getParent());
      Files.writeString(file, page.getValue(), StandardCharsets.UTF_8);
    }
    for (String orphan : orphans(directory, pages)) {
      Files.delete(directory.resolve(orphan));
    }
  }

  /**
   * Compares a documentation directory with what the generator would write.
   *
   * @param directory the documentation directory
   * @return the relative paths of pages that are missing, differ, or should no longer exist, sorted; empty when the
   *     directory is current
   * @throws IOException if a file cannot be read
   */
  public List<String> stale(Path directory) throws IOException {
    SortedMap<String, String> pages = render();
    List<String> stale = new ArrayList<>();
    for (Map.Entry<String, String> page : pages.entrySet()) {
      Path file = directory.resolve(page.getKey());
      if (!Files.isRegularFile(file) || !Files.readString(file, StandardCharsets.UTF_8).equals(page.getValue())) {
        stale.add(page.getKey());
      }
    }
    stale.addAll(orphans(directory, pages));
    stale.sort(null);
    return stale;
  }

  private static List<String> orphans(Path directory, Map<String, String> pages) throws IOException {
    Path rules = directory.resolve(RULES_DIRECTORY);
    List<String> orphans = new ArrayList<>();
    if (!Files.isDirectory(rules)) {
      return orphans;
    }
    try (Stream<Path> files = Files.list(rules)) {
      for (Path file : files.sorted().toList()) {
        String relative = RULES_DIRECTORY + file.getFileName();
        if (file.getFileName().toString().endsWith(".md") && !pages.containsKey(relative)) {
          orphans.add(relative);
        }
      }
    }
    return orphans;
  }
}
