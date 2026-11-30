/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {

  @Test
  void writesScalars() {
    assertEquals("null", Json.write(null));
    assertEquals("true", Json.write(true));
    assertEquals("42", Json.write(42));
    assertEquals("1.5", Json.write(1.5));
    assertEquals("\"WARN\"", Json.write(Level.WARN));
  }

  @Test
  void escapesStrings() {
    assertEquals("\"a\\\"b\\\\c\\n\\r\\t\\b\\f\\u0001\\u2028\"", Json.quote("a\"b\\c\n\r\t\b\f\u0001\u2028"));
    assertEquals("\"caf\u00e9\"", Json.write("caf\u00e9"));
  }

  @Test
  void writesNestedStructures() {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("name", "jlint");
    map.put("list", List.of(1, 2));
    map.put("empty", List.of());
    map.put("none", Map.of());
    map.put("nested", Map.of("x", Arrays.asList((Object) null)));
    String expected = """
        {
          "name": "jlint",
          "list": [
            1,
            2
          ],
          "empty": [],
          "none": {},
          "nested": {
            "x": [
              null
            ]
          }
        }""";
    assertEquals(expected, Json.write(map));
  }

  @Test
  void rejectsUnsupportedValues() {
    assertThrows(IllegalArgumentException.class, () -> Json.write(new Object()));
    assertThrows(IllegalArgumentException.class, () -> Json.write(Double.NaN));
    assertThrows(IllegalArgumentException.class, () -> Json.write(Float.POSITIVE_INFINITY));
  }

  @Test
  void wrapsWriterFailures() {
    Writer broken = new Writer() {
      @Override
      public void write(char[] buffer, int offset, int length) throws IOException {
        throw new IOException("broken");
      }

      @Override
      public void flush() {}

      @Override
      public void close() {}
    };
    assertThrows(UncheckedIOException.class, () -> Json.write("x", broken));
  }
}
