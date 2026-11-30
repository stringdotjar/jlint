/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;

class JsonSchemaGeneratorTest {

  @SuppressWarnings("unchecked")
  private static Map<String, Object> map(Object value) {
    return (Map<String, Object>) value;
  }

  private static Map<String, Object> generated() {
    String json = JsonSchemaGenerator.generate(TestRules.REGISTRY.metas());
    return map(new Load(LoadSettings.builder().build()).loadFromString(json));
  }

  @Test
  void declaresDraft202012AndTopLevelKeys() {
    Map<String, Object> schema = generated();
    assertEquals(JsonSchemaGenerator.DIALECT, schema.get("$schema"));
    assertEquals(false, schema.get("additionalProperties"));
    assertEquals(YamlReader.TOP_LEVEL_KEYS, List.copyOf(map(schema.get("properties")).keySet()));
    Map<String, Object> java = map(map(schema.get("properties")).get("java"));
    assertEquals(8, java.get("minimum"));
  }

  @Test
  @SuppressWarnings("unchecked")
  void describesEveryRuleAndOption() {
    Map<String, Object> defs = map(generated().get("$defs"));
    assertEquals(List.of("off", "info", "warn", "error"), map(defs.get("level")).get("enum"));
    Map<String, Object> rules = map(map(defs.get("rules")).get("properties"));
    assertEquals(List.of("line-length", "naming", "no-tabs"), List.copyOf(rules.keySet()));
    Map<String, Object> naming = map(rules.get("naming"));
    assertEquals("Names follow conventions.", naming.get("description"));
    List<Object> oneOf = (List<Object>) naming.get("oneOf");
    assertEquals(Map.of("$ref", "#/$defs/level"), oneOf.get(0));
    Map<String, Object> options = map(map(oneOf.get(1)).get("properties"));
    assertEquals(List.of("level", "style", "aliases", "strict", "prefix"), List.copyOf(options.keySet()));
    Map<String, Object> style = map(options.get("style"));
    assertEquals(List.of("camel", "snake"), style.get("enum"));
    assertEquals("camel", style.get("default"));
    assertEquals("object", map(options.get("aliases")).get("type"));
    assertEquals("boolean", map(options.get("strict")).get("type"));
    assertEquals("string", map(options.get("prefix")).get("type"));
    Map<String, Object> lineLength = map(((List<Object>) map(rules.get("line-length")).get("oneOf")).get(1));
    Map<String, Object> max = map(map(lineLength.get("properties")).get("max"));
    assertEquals("integer", max.get("type"));
    assertEquals(120, max.get("default"));
    assertEquals("array", map(map(lineLength.get("properties")).get("ignore-patterns")).get("type"));
  }

  @Test
  void overridesRequirePaths() {
    Map<String, Object> overrides = map(map(generated().get("properties")).get("overrides"));
    Map<String, Object> item = map(overrides.get("items"));
    assertEquals(List.of("paths"), item.get("required"));
    assertTrue(map(item.get("properties")).containsKey("rules"));
  }
}
