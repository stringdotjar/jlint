/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import io.github.stringdotjar.jlint.api.DocStyle;
import io.github.stringdotjar.jlint.api.Glob;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionProblem;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.api.lowlevel.Compose;
import org.snakeyaml.engine.v2.constructor.StandardConstructor;
import org.snakeyaml.engine.v2.exceptions.Mark;
import org.snakeyaml.engine.v2.exceptions.MarkedYamlEngineException;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;
import org.snakeyaml.engine.v2.nodes.MappingNode;
import org.snakeyaml.engine.v2.nodes.Node;
import org.snakeyaml.engine.v2.nodes.NodeTuple;
import org.snakeyaml.engine.v2.nodes.ScalarNode;
import org.snakeyaml.engine.v2.nodes.SequenceNode;
import org.snakeyaml.engine.v2.nodes.Tag;
import org.snakeyaml.engine.v2.schema.CoreSchema;

/**
 * Reads one YAML document into a {@link Layer}, validating every key and value against the schema and the rule
 * metadata.
 *
 * <p>The reader works on the composed node tree rather than on constructed Java objects, because only nodes carry
 * the line and column needed for useful error messages.
 */
final class YamlReader {

  static final List<String> TOP_LEVEL_KEYS =
      List.of("extends", "java", "docs", "rules", "overrides", "exclude", "baseline", "grammar");
  static final List<String> DOCS_KEYS = List.of("style", "language");
  static final List<String> GRAMMAR_KEYS = List.of("words", "languagetool");
  static final List<String> LANGUAGETOOL_KEYS = List.of("enabled");
  static final List<String> OVERRIDE_KEYS = List.of("paths", "rules");
  static final List<String> LEVEL_NAMES = List.of("off", "info", "warn", "error");
  static final List<String> STYLE_NAMES = List.of("markdown", "classic", "either");

  private final String source;
  private final Path directory;
  private final Map<String, RuleMeta> metas;
  private final Map<String, Rule> rules;
  private final List<ConfigProblem> problems;
  private final Map<String, Node> optionNodes = new HashMap<>();
  private final LoadSettings settings;

  YamlReader(String source, Path directory, Map<String, RuleMeta> metas, Map<String, Rule> rules,
      List<ConfigProblem> problems) {
    this.source = source;
    this.directory = directory;
    this.metas = metas;
    this.rules = rules;
    this.problems = problems;
    this.settings = LoadSettings.builder().setLabel(source).setSchema(new CoreSchema()).build();
  }

  Layer read(String text) {
    Layer layer = new Layer(source, directory);
    Optional<Node> root;
    try {
      root = new Compose(settings).composeString(text);
    } catch (MarkedYamlEngineException e) {
      Optional<Mark> mark = e.getProblemMark().isPresent() ? e.getProblemMark() : e.getContextMark();
      int line = mark.map(m -> m.getLine() + 1).orElse(0);
      int column = mark.map(m -> m.getColumn() + 1).orElse(0);
      problems.add(new ConfigProblem(source, line, column, "Invalid YAML: " + e.getProblem().strip() + "."));
      return layer;
    } catch (YamlEngineException e) {
      problems.add(new ConfigProblem(source, 0, 0, "Invalid YAML: " + e.getMessage()));
      return layer;
    }
    if (root.isEmpty() || isNull(root.get())) {
      return layer;
    }
    MappingNode mapping = mapping(root.get(), "The configuration");
    if (mapping == null) {
      return layer;
    }
    for (NodeTuple entry : entries(mapping, TOP_LEVEL_KEYS, "top-level key")) {
      String key = ((ScalarNode) entry.getKeyNode()).getValue();
      Node value = entry.getValueNode();
      switch (key) {
        case "extends" -> layer.extendsList = readExtends(value);
        case "java" -> layer.javaRelease = readJava(value);
        case "docs" -> readDocs(value, layer);
        case "rules" -> layer.rules.putAll(readRules(value));
        case "overrides" -> readOverrides(value, layer);
        case "exclude" -> readGlobs(value, "exclude", layer.exclude);
        case "baseline" -> {
          String path = string(value, "baseline");
          if (path != null) {
            layer.baseline = directory.resolve(path).normalize();
          }
        }
        case "grammar" -> readGrammar(value, layer);
        default -> throw new IllegalStateException("Unhandled key " + key);
      }
    }
    return layer;
  }

  private List<Layer.Reference> readExtends(Node node) {
    List<Layer.Reference> references = new ArrayList<>();
    for (Node item : sequence(node, "extends")) {
      String value = string(item, "Each extends entry");
      if (value == null) {
        continue;
      }
      if (value.isBlank()) {
        problem(item, "An extends entry must not be blank.");
        continue;
      }
      references.add(new Layer.Reference(value, line(item), column(item)));
    }
    return references;
  }

  private @Nullable Integer readJava(Node node) {
    Object value = construct(node);
    if (!(value instanceof Integer release)) {
      problem(node, "java must be a whole number such as 25, but got " + describe(node) + ".");
      return null;
    }
    if (release < 8) {
      problem(node, "java must be at least 8, but got " + release + ".");
      return null;
    }
    return release;
  }

  private void readDocs(Node node, Layer layer) {
    MappingNode mapping = mapping(node, "docs");
    if (mapping == null) {
      return;
    }
    for (NodeTuple entry : entries(mapping, DOCS_KEYS, "docs key")) {
      String key = ((ScalarNode) entry.getKeyNode()).getValue();
      String value = string(entry.getValueNode(), "docs." + key);
      if (value == null) {
        continue;
      }
      if (key.equals("style")) {
        if (STYLE_NAMES.contains(value)) {
          layer.docStyle = DocStyle.parse(value);
        } else {
          problem(entry.getValueNode(), "Unknown documentation style '" + value
              + "'; expected one of markdown, classic, either." + Suggestions.hint(value, STYLE_NAMES));
        }
      } else if (value.isBlank()) {
        problem(entry.getValueNode(), "docs.language must not be blank.");
      } else {
        layer.language = value;
      }
    }
  }

  private Map<String, RuleEntry> readRules(Node node) {
    Map<String, RuleEntry> rules = new LinkedHashMap<>();
    MappingNode mapping = mapping(node, "rules");
    if (mapping == null) {
      return rules;
    }
    for (NodeTuple entry : entries(mapping, null, "rule")) {
      ScalarNode keyNode = (ScalarNode) entry.getKeyNode();
      String id = keyNode.getValue();
      RuleMeta meta = metas.get(id);
      if (meta == null) {
        problem(keyNode, "Unknown rule '" + id + "'." + Suggestions.hint(id, metas.keySet()));
        continue;
      }
      RuleEntry parsed = readRule(meta, entry.getValueNode());
      if (parsed != null && !parsed.options().isEmpty()) {
        validate(meta, parsed, entry.getValueNode());
      }
      if (parsed != null) {
        rules.put(id, parsed);
      }
    }
    return rules;
  }

  private @Nullable RuleEntry readRule(RuleMeta meta, Node node) {
    if (node instanceof ScalarNode) {
      Level level = level(node, meta.id());
      return level == null ? null : new RuleEntry(level, Map.of());
    }
    if (!(node instanceof MappingNode mapping)) {
      problem(node, "Rule '" + meta.id() + "' must be set to a level or to a mapping of level and options.");
      return null;
    }
    List<String> keys = new ArrayList<>();
    keys.add("level");
    for (OptionSpec option : meta.options()) {
      keys.add(option.name());
    }
    Level level = null;
    Map<String, Object> options = new LinkedHashMap<>();
    optionNodes.clear();
    boolean valid = true;
    for (NodeTuple entry : entries(mapping, null, "option")) {
      ScalarNode keyNode = (ScalarNode) entry.getKeyNode();
      String key = keyNode.getValue();
      if (key.equals("level")) {
        level = level(entry.getValueNode(), meta.id());
        valid &= level != null;
        continue;
      }
      Optional<OptionSpec> spec = meta.option(key);
      if (spec.isEmpty()) {
        String known = meta.options().isEmpty() ? " It has no options." : "";
        problem(keyNode, "Rule '" + meta.id() + "' has no option '" + key + "'." + known
            + Suggestions.hint(key, keys));
        valid = false;
        continue;
      }
      try {
        options.put(key, spec.get().normalize(construct(entry.getValueNode())));
        optionNodes.put(key, entry.getValueNode());
      } catch (IllegalArgumentException e) {
        problem(entry.getValueNode(), "Rule '" + meta.id() + "': " + e.getMessage());
        valid = false;
      }
    }
    return valid ? new RuleEntry(level, options) : null;
  }

  private void validate(RuleMeta meta, RuleEntry entry, Node ruleNode) {
    Rule rule = rules.get(meta.id());
    if (rule == null) {
      return;
    }
    List<OptionProblem> found;
    try {
      found = rule.validate(RuleOptions.of(meta, entry.options()));
    } catch (RuntimeException e) {
      problem(ruleNode, "Rule '" + meta.id() + "' failed to validate its options: " + e);
      return;
    }
    for (OptionProblem option : found) {
      Node at = option.option() == null ? ruleNode : optionNodes.getOrDefault(option.option(), ruleNode);
      problem(at, option.message());
    }
  }

  private @Nullable Level level(Node node, String ruleId) {
    if (!(node instanceof ScalarNode scalar) || !scalar.getTag().equals(Tag.STR)) {
      problem(node, "The level of rule '" + ruleId + "' must be one of off, info, warn, error, but got "
          + describe(node) + ".");
      return null;
    }
    String value = scalar.getValue();
    if (!LEVEL_NAMES.contains(value)) {
      problem(node, "Unknown level '" + value + "' for rule '" + ruleId + "'; expected one of off, info, warn, error."
          + Suggestions.hint(value, LEVEL_NAMES));
      return null;
    }
    return Level.parse(value);
  }

  private void readOverrides(Node node, Layer layer) {
    for (Node item : sequence(node, "overrides")) {
      MappingNode mapping = mapping(item, "Each override");
      if (mapping == null) {
        continue;
      }
      List<String> patterns = new ArrayList<>();
      Map<String, RuleEntry> rules = new LinkedHashMap<>();
      boolean hasPaths = false;
      for (NodeTuple entry : entries(mapping, OVERRIDE_KEYS, "override key")) {
        String key = ((ScalarNode) entry.getKeyNode()).getValue();
        if (key.equals("paths")) {
          hasPaths = true;
          readGlobs(entry.getValueNode(), "paths", patterns);
          if (patterns.isEmpty() && entry.getValueNode() instanceof SequenceNode) {
            problem(entry.getValueNode(), "An override needs at least one path pattern.");
          }
        } else {
          rules.putAll(readRules(entry.getValueNode()));
        }
      }
      if (!hasPaths) {
        problem(item, "An override needs a 'paths' list.");
        continue;
      }
      List<Glob> globs = new ArrayList<>(patterns.size());
      for (String pattern : patterns) {
        globs.add(Glob.compile(pattern));
      }
      layer.overrides.add(new OverrideBlock(globs, rules));
    }
  }

  private void readGlobs(Node node, String name, List<String> out) {
    for (Node item : sequence(node, name)) {
      String pattern = string(item, "Each " + name + " entry");
      if (pattern == null) {
        continue;
      }
      try {
        Glob.compile(pattern);
        out.add(pattern);
      } catch (IllegalArgumentException e) {
        problem(item, e.getMessage());
      }
    }
  }

  private void readGrammar(Node node, Layer layer) {
    MappingNode mapping = mapping(node, "grammar");
    if (mapping == null) {
      return;
    }
    for (NodeTuple entry : entries(mapping, GRAMMAR_KEYS, "grammar key")) {
      String key = ((ScalarNode) entry.getKeyNode()).getValue();
      if (key.equals("words")) {
        for (Node item : sequence(entry.getValueNode(), "grammar.words")) {
          String word = string(item, "Each grammar word");
          if (word != null) {
            layer.words.add(word);
          }
        }
        continue;
      }
      MappingNode tool = mapping(entry.getValueNode(), "grammar.languagetool");
      if (tool == null) {
        continue;
      }
      for (NodeTuple toolEntry : entries(tool, LANGUAGETOOL_KEYS, "languagetool key")) {
        if (construct(toolEntry.getValueNode()) instanceof Boolean enabled) {
          layer.languageTool = enabled;
        } else {
          problem(toolEntry.getValueNode(), "grammar.languagetool.enabled must be true or false, but got "
              + describe(toolEntry.getValueNode()) + ".");
        }
      }
    }
  }

  private List<NodeTuple> entries(MappingNode mapping, @Nullable List<String> allowed, String what) {
    List<NodeTuple> result = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (NodeTuple entry : mapping.getValue()) {
      Node keyNode = entry.getKeyNode();
      if (!(keyNode instanceof ScalarNode scalar) || isNull(keyNode)) {
        problem(keyNode, "Keys must be plain strings.");
        continue;
      }
      String key = scalar.getValue();
      if (!seen.add(key)) {
        problem(keyNode, "Duplicate key '" + key + "'.");
        continue;
      }
      if (allowed != null && !allowed.contains(key)) {
        problem(keyNode, "Unknown " + what + " '" + key + "'." + Suggestions.hint(key, allowed));
        continue;
      }
      result.add(entry);
    }
    return result;
  }

  private @Nullable MappingNode mapping(Node node, String name) {
    if (node instanceof MappingNode mapping) {
      return mapping;
    }
    problem(node, name + " must be a mapping, but got " + describe(node) + ".");
    return null;
  }

  private List<Node> sequence(Node node, String name) {
    if (node instanceof SequenceNode sequence) {
      return sequence.getValue();
    }
    problem(node, name + " must be a list, but got " + describe(node) + ".");
    return List.of();
  }

  private @Nullable String string(Node node, String name) {
    if (node instanceof ScalarNode scalar && scalar.getTag().equals(Tag.STR)) {
      return scalar.getValue();
    }
    problem(node, name + " must be a string, but got " + describe(node) + ".");
    return null;
  }

  private @Nullable Object construct(Node node) {
    return new StandardConstructor(settings).constructSingleDocument(Optional.of(node));
  }

  private static boolean isNull(Node node) {
    return node.getTag().equals(Tag.NULL);
  }

  private static String describe(Node node) {
    if (node instanceof MappingNode) {
      return "a mapping";
    }
    if (node instanceof SequenceNode) {
      return "a list";
    }
    ScalarNode scalar = (ScalarNode) node;
    Tag tag = scalar.getTag();
    if (tag.equals(Tag.NULL)) {
      return "nothing";
    }
    if (tag.equals(Tag.STR)) {
      return "the string \"" + scalar.getValue() + "\"";
    }
    if (tag.equals(Tag.BOOL)) {
      return "the boolean " + scalar.getValue();
    }
    if (tag.equals(Tag.INT) || tag.equals(Tag.FLOAT)) {
      return "the number " + scalar.getValue();
    }
    return "'" + scalar.getValue() + "'";
  }

  private void problem(Node node, String message) {
    problems.add(new ConfigProblem(source, line(node), column(node), message));
  }

  private static int line(Node node) {
    return node.getStartMark().map(mark -> mark.getLine() + 1).orElse(0);
  }

  private static int column(Node node) {
    return node.getStartMark().map(mark -> mark.getColumn() + 1).orElse(0);
  }
}
