/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import io.github.stringdotjar.jlint.api.DocStyle;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.LintSettings;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * Loads {@code jlint.yml} files into a resolved {@link JlintConfig}.
 *
 * <p>Loading happens in three steps. First, the file is parsed as YAML 1.2 and every key and value is checked
 * against the schema and against the metadata of the registered rules; unknown keys, rules and options are errors
 * that come with a "did you mean" hint. Every rule that has options set in the file then checks their values through
 * {@link Rule#validate}, and what it reports becomes a normal problem at the position of the option. Second, the
 * {@code extends:} list is resolved: entries starting with {@code jlint:} name presets, and every other entry is a
 * path relative to the file that contains it. Third, all layers are merged in order, so later layers win for the keys
 * they set.
 *
 * <p>The full merge order is:
 *
 * <ol>
 *   <li>Every registered rule starts at {@link Level#OFF} with its default options.
 *   <li>The {@code extends:} entries, in order, each fully resolved (including its own {@code extends:}) before the
 *       next. When the main file has no {@code extends:} key at all, it behaves as if it said
 *       {@code extends: [jlint:recommended]}. Write {@code extends: []} to start from nothing. Extended files never
 *       get this implicit preset.
 *   <li>The main file itself.
 *   <li>For each file being linted, every matching {@code overrides:} block in order; see
 *       {@link JlintConfig#forFile(Path)}.
 * </ol>
 *
 * <p>Within a layer, a rule entry such as {@code line-length: error} only changes the level, and a mapping entry
 * changes the level (if {@code level} is present) and the options it names, leaving other options as they were.
 * {@code exclude:}, {@code grammar.words} and {@code overrides:} accumulate across layers; every other setting is
 * replaced by the last layer that sets it. All path patterns are relative to the main file's directory.
 *
 * <p>Presets are YAML resources named {@code jlint/presets/<name>.yml} on the preset class loader. Several jars may
 * ship a fragment of the same preset; all fragments are merged, ordered by resource URL, with the {@code extends:}
 * entries of every fragment applied before any fragment body. The {@code recommended} preset additionally starts by
 * setting every registered rule to its {@link RuleMeta#defaultLevel()}.
 *
 * <p>Example:
 *
 * <pre>{@code
 * ConfigLoader loader = new ConfigLoader(RuleRegistry.load(classLoader));
 * Optional<Path> file = ConfigLoader.find(projectDirectory);
 * JlintConfig config = file.isPresent() ? loader.load(file.get()) : loader.defaults(projectDirectory);
 * }</pre>
 */
public final class ConfigLoader {

  /** The file names searched for by {@link #find(Path)}, in order of preference. */
  public static final List<String> FILE_NAMES = List.of("jlint.yml", "jlint.yaml");

  /** The prefix that marks an {@code extends:} entry as a preset name. */
  public static final String PRESET_PREFIX = "jlint:";

  /** The presets that ship with jlint. */
  public static final List<String> BUILT_IN_PRESETS = List.of("recommended", "strict");

  private static final String PRESET_RESOURCE_DIRECTORY = "jlint/presets/";

  private final Map<String, RuleMeta> metas;
  private final Map<String, Rule> rules;
  private final ClassLoader presetLoader;

  /**
   * Creates a loader that validates against a registry and finds presets with this module's class loader.
   *
   * @param registry the registered rules
   */
  public ConfigLoader(RuleRegistry registry) {
    this(registry, ConfigLoader.class.getClassLoader());
  }

  /**
   * Creates a loader that validates against a registry and finds presets with a given class loader.
   *
   * @param registry the registered rules
   * @param presetLoader the class loader used to find {@code jlint/presets/<name>.yml} resources
   */
  public ConfigLoader(RuleRegistry registry, ClassLoader presetLoader) {
    Map<String, RuleMeta> byId = new TreeMap<>();
    Map<String, Rule> byRule = new TreeMap<>();
    for (Rule rule : registry.rules()) {
      byId.put(rule.meta().id(), rule.meta());
      byRule.put(rule.meta().id(), rule);
    }
    this.metas = Collections.unmodifiableMap(byId);
    this.rules = Collections.unmodifiableMap(byRule);
    this.presetLoader = presetLoader;
  }

  /**
   * Searches a directory and its parents for a configuration file.
   *
   * @param startDirectory the directory to start in
   * @return the first {@code jlint.yml} or {@code jlint.yaml} found, closest first, or an empty optional
   */
  public static Optional<Path> find(Path startDirectory) {
    for (Path directory = startDirectory.toAbsolutePath().normalize(); directory != null;
        directory = directory.getParent()) {
      for (String name : FILE_NAMES) {
        Path candidate = directory.resolve(name);
        if (Files.isRegularFile(candidate)) {
          return Optional.of(candidate);
        }
      }
    }
    return Optional.empty();
  }

  /**
   * Builds the configuration used when a project has no configuration file.
   *
   * <p>This is equivalent to an empty {@code jlint.yml} in {@code baseDirectory}, which means the
   * {@code jlint:recommended} preset.
   *
   * @param baseDirectory the directory that relative paths are resolved against
   * @return the default configuration
   * @throws ConfigException if a preset resource is invalid
   */
  public JlintConfig defaults(Path baseDirectory) throws ConfigException {
    return parse("", baseDirectory, "<defaults>");
  }

  /**
   * Loads and resolves a configuration file.
   *
   * @param file the path of the YAML file
   * @return the resolved configuration
   * @throws ConfigException if the file or anything it extends cannot be read or is invalid
   */
  public JlintConfig load(Path file) throws ConfigException {
    Path absolute = file.toAbsolutePath().normalize();
    String text = readFile(absolute, file.toString(), 0, 0);
    Path directory = absolute.getParent() == null ? absolute : absolute.getParent();
    return resolve(text, directory, file.toString(), absolute.toString());
  }

  /**
   * Parses and resolves configuration text that did not come from a file.
   *
   * @param yaml the YAML text
   * @param baseDirectory the directory that relative paths and patterns are resolved against
   * @param sourceName the name used for the text in error messages
   * @return the resolved configuration
   * @throws ConfigException if the text or anything it extends is invalid
   */
  public JlintConfig parse(String yaml, Path baseDirectory, String sourceName) throws ConfigException {
    return resolve(yaml, baseDirectory.toAbsolutePath().normalize(), sourceName, "text:" + sourceName);
  }

  static void apply(Map<String, RuleEntry> entries, Map<String, Level> levels,
      Map<String, Map<String, Object>> options) {
    for (Map.Entry<String, RuleEntry> entry : entries.entrySet()) {
      RuleEntry rule = entry.getValue();
      if (rule.level() != null) {
        levels.put(entry.getKey(), rule.level());
      }
      options.computeIfAbsent(entry.getKey(), _ -> new HashMap<>()).putAll(rule.options());
    }
  }

  private JlintConfig resolve(String text, Path baseDirectory, String sourceName, String identity)
      throws ConfigException {
    List<ConfigProblem> problems = new ArrayList<>();
    Resolver resolver = new Resolver(baseDirectory, problems);
    Layer main = new YamlReader(sourceName, baseDirectory, metas, rules, problems).read(text);
    List<Layer> layers = new ArrayList<>();
    resolver.stack.push(identity);
    if (main.extendsList == null) {
      resolver.preset(new Layer.Reference(PRESET_PREFIX + "recommended", 0, 0), main, layers);
    } else {
      resolver.extend(main, layers);
    }
    layers.add(main);
    if (!problems.isEmpty()) {
      throw new ConfigException(problems);
    }
    return merge(baseDirectory, layers);
  }

  private JlintConfig merge(Path baseDirectory, List<Layer> layers) {
    Map<String, Level> levels = new TreeMap<>();
    Map<String, Map<String, Object>> options = new HashMap<>();
    for (String id : metas.keySet()) {
      levels.put(id, Level.OFF);
    }
    int javaRelease = LintSettings.DEFAULT_JAVA_RELEASE;
    DocStyle docStyle = LintSettings.DEFAULTS.docStyle();
    String language = LintSettings.DEFAULT_LANGUAGE;
    boolean languageTool = LintSettings.DEFAULTS.languageTool();
    Path baseline = null;
    Set<String> words = new LinkedHashSet<>();
    Set<String> exclude = new LinkedHashSet<>();
    List<OverrideBlock> overrides = new ArrayList<>();
    List<String> sources = new ArrayList<>();
    for (Layer layer : layers) {
      sources.add(layer.source);
      apply(layer.rules, levels, options);
      if (layer.javaRelease != null) {
        javaRelease = layer.javaRelease;
      }
      if (layer.docStyle != null) {
        docStyle = layer.docStyle;
      }
      if (layer.language != null) {
        language = layer.language;
      }
      if (layer.languageTool != null) {
        languageTool = layer.languageTool;
      }
      if (layer.baseline != null) {
        baseline = layer.baseline;
      }
      words.addAll(layer.words);
      exclude.addAll(layer.exclude);
      overrides.addAll(layer.overrides);
    }
    LintSettings settings = new LintSettings(javaRelease, docStyle, language, List.copyOf(words), languageTool);
    return new JlintConfig(baseDirectory, settings, List.copyOf(exclude), baseline, sources, metas, levels, options,
        overrides);
  }

  private String readFile(Path file, String source, int line, int column) throws ConfigException {
    try {
      return Files.readString(file, StandardCharsets.UTF_8);
    } catch (NoSuchFileException e) {
      throw new ConfigException(List.of(new ConfigProblem(source, line, column,
          "Configuration file " + file + " does not exist.")));
    } catch (IOException e) {
      throw new ConfigException(List.of(new ConfigProblem(source, line, column,
          "Cannot read configuration file " + file + ": " + e.getMessage())));
    }
  }

  /**
   * Returns the metadata of the rules this loader validates against, keyed by identifier.
   *
   * @return an unmodifiable sorted map
   */
  public Map<String, RuleMeta> metas() {
    return metas;
  }

  private final class Resolver {

    private final Path baseDirectory;
    private final List<ConfigProblem> problems;
    private final Deque<String> stack = new ArrayDeque<>();

    private Resolver(Path baseDirectory, List<ConfigProblem> problems) {
      this.baseDirectory = baseDirectory;
      this.problems = problems;
    }

    private void extend(Layer layer, List<Layer> out) {
      if (layer.extendsList == null) {
        return;
      }
      for (Layer.Reference reference : layer.extendsList) {
        if (reference.value().startsWith(PRESET_PREFIX)) {
          preset(reference, layer, out);
        } else {
          file(reference, layer, out);
        }
      }
    }

    private void preset(Layer.Reference reference, Layer from, List<Layer> out) {
      String name = reference.value().substring(PRESET_PREFIX.length());
      String identity = "preset:" + name;
      if (!enter(identity, reference, from)) {
        return;
      }
      List<URL> resources = presetResources(name);
      boolean recommended = name.equals("recommended");
      if (resources.isEmpty() && !recommended) {
        problems.add(new ConfigProblem(from.source, reference.line(), reference.column(),
            "Unknown preset '" + reference.value() + "'." + Suggestions.hint(name, BUILT_IN_PRESETS)));
        stack.pop();
        return;
      }
      if (recommended) {
        Layer defaults = new Layer(reference.value(), baseDirectory);
        for (RuleMeta meta : metas.values()) {
          defaults.rules.put(meta.id(), new RuleEntry(meta.defaultLevel(), Map.of()));
        }
        out.add(defaults);
      }
      List<Layer> fragments = new ArrayList<>();
      for (URL url : resources) {
        String text = readResource(url, from, reference);
        if (text != null) {
          fragments.add(new YamlReader(reference.value(), baseDirectory, metas, rules, problems).read(text));
        }
      }
      for (Layer fragment : fragments) {
        extend(fragment, out);
      }
      out.addAll(fragments);
      stack.pop();
    }

    private void file(Layer.Reference reference, Layer from, List<Layer> out) {
      Path path = from.directory.resolve(reference.value()).toAbsolutePath().normalize();
      String identity = path.toString();
      if (!enter(identity, reference, from)) {
        return;
      }
      String text;
      try {
        text = readFile(path, from.source, reference.line(), reference.column());
      } catch (ConfigException e) {
        problems.addAll(e.problems());
        stack.pop();
        return;
      }
      Path directory = path.getParent() == null ? path : path.getParent();
      Layer layer = new YamlReader(reference.value(), directory, metas, rules, problems).read(text);
      extend(layer, out);
      out.add(layer);
      stack.pop();
    }

    private boolean enter(String identity, Layer.Reference reference, Layer from) {
      if (stack.contains(identity)) {
        problems.add(new ConfigProblem(from.source, reference.line(), reference.column(),
            "Extending '" + reference.value() + "' creates a cycle."));
        return false;
      }
      stack.push(identity);
      return true;
    }

    private List<URL> presetResources(String name) {
      List<URL> urls = new ArrayList<>();
      if (name.isEmpty() || name.contains("/") || name.contains("\\") || name.contains("..")) {
        return urls;
      }
      try {
        Enumeration<URL> found = presetLoader.getResources(PRESET_RESOURCE_DIRECTORY + name + ".yml");
        while (found.hasMoreElements()) {
          urls.add(found.nextElement());
        }
      } catch (IOException e) {
        problems.add(new ConfigProblem(PRESET_PREFIX + name, 0, 0, "Cannot list preset resources: "
            + e.getMessage()));
      }
      urls.sort(Comparator.comparing(URL::toString));
      return urls;
    }

    private @Nullable String readResource(URL url, Layer from, Layer.Reference reference) {
      try (InputStream in = url.openStream()) {
        return new String(in.readAllBytes(), StandardCharsets.UTF_8);
      } catch (IOException e) {
        problems.add(new ConfigProblem(from.source, reference.line(), reference.column(),
            "Cannot read preset resource " + url + ": " + e.getMessage()));
        return null;
      }
    }
  }
}
