/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.docs;

import io.github.stringdotjar.jlint.api.DocStyle;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.LintSettings;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import io.github.stringdotjar.jlint.config.JsonSchemaGenerator;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders {@code configuration.md}, the reference of {@code jlint.yml}.
 *
 * <p>The explanations are written by hand in a template resource next to this class, because they describe behavior
 * rather than data. Everything that the code knows is filled in when the page is rendered: the table of keys comes
 * from the JSON Schema, and the presets, levels, documentation styles and defaults come from the configuration and
 * API modules. A placeholder is written as a name in double braces, such as <code>{{keys}}</code>.
 */
final class ConfigurationPage {

  private static final String TEMPLATE = "configuration.md";
  private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([a-z-]+)}}");

  private ConfigurationPage() {}

  /**
   * Reads the bundled page template.
   *
   * @return the template text
   * @throws IllegalStateException if the template is missing
   * @throws UncheckedIOException if the template cannot be read
   */
  static String template() {
    try (InputStream in = ConfigurationPage.class.getResourceAsStream(TEMPLATE)) {
      if (in == null) {
        throw new IllegalStateException("The page template " + TEMPLATE + " is missing.");
      }
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Fills the template.
   *
   * @param template the template text
   * @param registry the rules, used for the JSON Schema
   * @param presets the presets, whose names are listed
   * @return the Markdown page
   * @throws IllegalArgumentException if the template uses an unknown placeholder
   */
  static String render(String template, RuleRegistry registry, PresetLevels presets) {
    Map<String, String> values = new LinkedHashMap<>();
    values.put("generated", RulePages.GENERATED.strip());
    values.put("keys", keys(JsonSchemaGenerator.schema(registry.metas())));
    List<String> names = new ArrayList<>();
    for (String preset : presets.presets()) {
      names.add("[" + Markdown.code(ConfigLoader.PRESET_PREFIX + preset) + "](presets.md)");
    }
    values.put("presets", String.join(" and ", names));
    List<String> levels = new ArrayList<>();
    for (Level level : Level.values()) {
      levels.add(Markdown.code(level.id()));
    }
    values.put("levels", String.join(", ", levels));
    List<String> styles = new ArrayList<>();
    for (DocStyle style : DocStyle.values()) {
      styles.add(Markdown.code(style.id()));
    }
    values.put("styles", String.join(", ", styles));
    values.put("style-default", Markdown.code(LintSettings.DEFAULTS.docStyle().id()));
    values.put("java-default", Markdown.code(Integer.toString(LintSettings.DEFAULT_JAVA_RELEASE)));
    values.put("language-default", Markdown.code(LintSettings.DEFAULT_LANGUAGE));
    List<String> files = new ArrayList<>();
    for (String file : ConfigLoader.FILE_NAMES) {
      files.add(Markdown.code(file));
    }
    values.put("files", String.join(" or ", files));
    Matcher matcher = PLACEHOLDER.matcher(template);
    StringBuilder out = new StringBuilder(template.length() + 4096);
    while (matcher.find()) {
      String value = values.get(matcher.group(1));
      if (value == null) {
        throw new IllegalArgumentException("Unknown placeholder {{" + matcher.group(1) + "}} in " + TEMPLATE + ".");
      }
      matcher.appendReplacement(out, Matcher.quoteReplacement(value));
    }
    matcher.appendTail(out);
    return out.toString();
  }

  /**
   * Renders the table of every key of the configuration file, read from the JSON Schema.
   *
   * @param schema the JSON Schema as nested maps and lists
   * @return the Markdown table
   */
  static String keys(Map<String, Object> schema) {
    StringBuilder out = new StringBuilder("| Key | Type | Default | Description |\n");
    out.append("|-----|------|---------|-------------|\n");
    rows(out, "", map(schema.get("properties")), map(schema.get("$defs")));
    out.setLength(out.length() - 1);
    return out.toString();
  }

  private static void rows(StringBuilder out, String prefix, Map<String, Object> properties,
      Map<String, Object> defs) {
    for (Map.Entry<String, Object> entry : properties.entrySet()) {
      String key = prefix + entry.getKey();
      Map<String, Object> property = map(entry.getValue());
      Object description = property.get("description");
      if (description == null && property.get("$ref") instanceof String ref) {
        description = map(defs.get(ref.substring(ref.lastIndexOf('/') + 1))).get("description");
      }
      String section = key.contains(".") || key.contains("[") ? key.substring(0, firstSeparator(key)) : key;
      out.append("| [").append(Markdown.code(key)).append("](#").append(Markdown.anchor(section)).append(") | ")
          .append(type(property)).append(" | ").append(defaultOf(key)).append(" | ")
          .append(Markdown.cell(description == null ? "" : description.toString())).append(" |\n");
      if (property.get("properties") instanceof Map<?, ?> nested) {
        rows(out, key + ".", map(nested), defs);
      }
      if (property.get("items") instanceof Map<?, ?> items && items.get("properties") instanceof Map<?, ?> nested) {
        rows(out, key + "[].", map(nested), defs);
      }
    }
  }

  private static int firstSeparator(String key) {
    int dot = key.indexOf('.');
    int bracket = key.indexOf('[');
    return dot < 0 ? bracket : bracket < 0 ? dot : Math.min(dot, bracket);
  }

  private static String type(Map<String, Object> property) {
    if (property.containsKey("$ref")) {
      return "[rules mapping](#rules)";
    }
    if (property.get("enum") instanceof List<?> values) {
      List<String> codes = new ArrayList<>();
      for (Object value : values) {
        codes.add(Markdown.code(String.valueOf(value)));
      }
      return "one of " + String.join(", ", codes);
    }
    Object type = property.get("type");
    if ("array".equals(type)) {
      Map<String, Object> items = map(property.get("items"));
      return items.containsKey("properties") ? "list of mappings" : "list of " + items.get("type") + "s";
    }
    return "object".equals(type) ? "mapping" : String.valueOf(type);
  }

  private static String defaultOf(String key) {
    return switch (key) {
      case "extends" -> "`[jlint:recommended]` when the key is missing";
      case "java" -> Markdown.code(Integer.toString(LintSettings.DEFAULT_JAVA_RELEASE));
      case "docs.style" -> Markdown.code(LintSettings.DEFAULTS.docStyle().id());
      case "docs.language" -> Markdown.code(LintSettings.DEFAULT_LANGUAGE);
      case "grammar.languagetool.enabled" -> Markdown.code(Boolean.toString(LintSettings.DEFAULTS.languageTool()));
      case "exclude", "overrides", "grammar.words" -> "`[]`";
      default -> "";
    };
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> map(Object value) {
    return value instanceof Map<?, ?> ? (Map<String, Object>) value : Map.of();
  }
}
