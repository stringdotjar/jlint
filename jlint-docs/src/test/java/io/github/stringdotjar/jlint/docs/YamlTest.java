/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class YamlTest {

  @Test
  void scalarsKeepTheirType() {
    assertEquals("\"off\"", Yaml.scalar("off"));
    assertEquals("12", Yaml.scalar(12));
    assertEquals("12", Yaml.scalar(12L));
    assertEquals("true", Yaml.scalar(true));
    assertThrows(IllegalArgumentException.class, () -> Yaml.scalar(1.5));
  }

  @Test
  void quotingEscapesSpecialCharacters() {
    assertEquals("\"a \\\"b\\\" \\\\ c\\nd\\te\\r\\x01\"", Yaml.quote("a \"b\" \\ c\nd\te\r\u0001"));
  }

  @Test
  void entriesUseBlockStyle() {
    StringBuilder out = new StringBuilder();
    Yaml.entry(out, 2, "max", 120);
    Yaml.entry(out, 2, "list", List.of("a", "b"));
    Yaml.entry(out, 2, "empty", List.of());
    Yaml.entry(out, 2, "none", Map.of());
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("z key", "1");
    map.put("a", "2");
    Yaml.entry(out, 2, "map", map);
    Yaml.entry(out, 0, "acme/rule", "x");
    assertEquals("""
          max: 120
          list:
            - "a"
            - "b"
          empty: []
          none: {}
          map:
            a: "2"
            "z key": "1"
        acme/rule: "x"
        """, out.toString());
  }

  @Test
  void inlineValuesAreSorted() {
    assertEquals("[\"a\", \"b\"]", Yaml.inline(List.of("a", "b")));
    assertEquals("[]", Yaml.inline(List.of()));
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("b", "2");
    map.put("a", List.of("x"));
    assertEquals("{\"a\": [\"x\"], \"b\": \"2\"}", Yaml.inline(map));
    assertEquals("false", Yaml.inline(false));
  }
}
