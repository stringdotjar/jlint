/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import io.github.stringdotjar.jlint.api.Json;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.RuleMeta;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Generates a JSON Schema (draft 2020-12) for {@code jlint.yml} from the metadata of the registered rules.
 *
 * <p>Editors with YAML language support can use the schema for completion and inline validation, for example by
 * adding {@code # yaml-language-server: $schema=jlint.schema.json} to the top of the file. The schema describes the
 * same structure that {@link ConfigLoader} accepts, with one entry per rule listing its level and options. The loader
 * remains the authority: a few checks, such as glob syntax and preset names, are only done there.
 */
public final class JsonSchemaGenerator {

  /** The JSON Schema dialect the generated schema declares. */
  public static final String DIALECT = "https://json-schema.org/draft/2020-12/schema";

  private JsonSchemaGenerator() {}

  /**
   * Generates the schema as JSON text.
   *
   * @param metas the metadata of every rule the schema should know about
   * @return the pretty-printed JSON schema
   */
  public static String generate(Collection<RuleMeta> metas) {
    return Json.write(schema(metas));
  }

  /**
   * Generates the schema as a tree of maps and lists, ready for {@link Json#write(Object)}.
   *
   * @param metas the metadata of every rule the schema should know about
   * @return the schema object
   */
  public static Map<String, Object> schema(Collection<RuleMeta> metas) {
    List<RuleMeta> sorted = new ArrayList<>(metas);
    sorted.sort(Comparator.comparing(RuleMeta::id));

    Map<String, Object> root = new LinkedHashMap<>();
    root.put("$schema", DIALECT);
    root.put("$id", "https://github.com/stringdotjar/jlint/jlint.schema.json");
    root.put("title", "jlint configuration");
    root.put("description", "The configuration file of the jlint Java linter.");
    root.put("type", "object");
    root.put("additionalProperties", false);

    Map<String, Object> properties = new LinkedHashMap<>();
    properties.put("extends", describe(array(Map.of("type", "string")),
        "Presets such as jlint:recommended and relative paths of other configuration files, applied in order."));
    Map<String, Object> java = new LinkedHashMap<>();
    java.put("type", "integer");
    java.put("minimum", 8);
    java.put("description", "The Java release the sources target.");
    properties.put("java", java);
    Map<String, Object> docsProperties = new LinkedHashMap<>();
    docsProperties.put("style", describe(enumOf(YamlReader.STYLE_NAMES), "Which documentation comment form to use."));
    Map<String, Object> language = new LinkedHashMap<>();
    language.put("type", "string");
    language.put("minLength", 1);
    docsProperties.put("language",
        describe(language, "The BCP 47 language tag of comments and documentation, such as en-US."));
    properties.put("docs", describe(object(docsProperties), "Documentation settings."));
    properties.put("rules", ref("rules"));
    Map<String, Object> overrideProperties = new LinkedHashMap<>();
    Map<String, Object> paths = array(Map.of("type", "string"));
    paths.put("minItems", 1);
    overrideProperties.put("paths", describe(paths, "Path patterns the override applies to."));
    overrideProperties.put("rules", ref("rules"));
    Map<String, Object> override = object(overrideProperties);
    override.put("required", List.of("paths"));
    properties.put("overrides", describe(array(override), "Rule settings that only apply to matching paths."));
    properties.put("exclude", describe(array(Map.of("type", "string")), "Path patterns that are never linted."));
    properties.put("baseline", describe(Map.of("type", "string"), "The path of the baseline file."));
    Map<String, Object> toolProperties = new LinkedHashMap<>();
    toolProperties.put("enabled", describe(Map.of("type", "boolean"), "Whether LanguageTool rules run."));
    Map<String, Object> grammarProperties = new LinkedHashMap<>();
    grammarProperties.put("words", describe(array(Map.of("type", "string")), "Extra words to accept."));
    grammarProperties.put("languagetool", describe(object(toolProperties), "LanguageTool settings."));
    properties.put("grammar", describe(object(grammarProperties), "Grammar and spelling settings."));
    root.put("properties", properties);

    Map<String, Object> defs = new LinkedHashMap<>();
    List<String> levels = new ArrayList<>();
    for (Level level : Level.values()) {
      levels.add(level.id());
    }
    defs.put("level", describe(enumOf(levels), "The level of a rule."));
    Map<String, Object> ruleProperties = new LinkedHashMap<>();
    for (RuleMeta meta : sorted) {
      ruleProperties.put(meta.id(), rule(meta));
    }
    defs.put("rules", describe(object(ruleProperties), "Rule levels and options, keyed by rule identifier."));
    root.put("$defs", defs);
    return root;
  }

  private static Map<String, Object> rule(RuleMeta meta) {
    Map<String, Object> optionProperties = new LinkedHashMap<>();
    optionProperties.put("level", ref("level"));
    for (OptionSpec option : meta.options()) {
      optionProperties.put(option.name(), option(option));
    }
    Map<String, Object> rule = new LinkedHashMap<>();
    rule.put("description", meta.summary());
    rule.put("oneOf", List.of(ref("level"), object(optionProperties)));
    return rule;
  }

  private static Map<String, Object> option(OptionSpec option) {
    Map<String, Object> schema = switch (option.type()) {
      case STRING -> new LinkedHashMap<>(Map.of("type", "string"));
      case INT -> new LinkedHashMap<>(Map.of("type", "integer"));
      case BOOL -> new LinkedHashMap<>(Map.of("type", "boolean"));
      case STRING_LIST -> array(Map.of("type", "string"));
      case STRING_MAP -> {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", "object");
        map.put("additionalProperties", Map.of("type", "string"));
        yield map;
      }
      case ENUM -> enumOf(option.allowedValues());
    };
    schema.put("default", option.defaultValue());
    return describe(schema, option.description());
  }

  private static Map<String, Object> object(Map<String, Object> properties) {
    Map<String, Object> object = new LinkedHashMap<>();
    object.put("type", "object");
    object.put("properties", properties);
    object.put("additionalProperties", false);
    return object;
  }

  private static Map<String, Object> array(Map<String, Object> items) {
    Map<String, Object> array = new LinkedHashMap<>();
    array.put("type", "array");
    array.put("items", items);
    return array;
  }

  private static Map<String, Object> enumOf(List<String> values) {
    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", "string");
    schema.put("enum", List.copyOf(values));
    return schema;
  }

  private static Map<String, Object> ref(String name) {
    return Map.of("$ref", "#/$defs/" + name);
  }

  private static Map<String, Object> describe(Map<String, Object> schema, String description) {
    Map<String, Object> copy = new LinkedHashMap<>(schema);
    copy.put("description", description);
    return copy;
  }
}
