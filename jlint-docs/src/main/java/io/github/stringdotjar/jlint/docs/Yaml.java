/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.docs;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Writes option values as YAML, the way a user would type them into {@code jlint.yml}.
 *
 * <p>Only the shapes that rule options can have are supported: strings, whole numbers, booleans, lists of strings and
 * maps of strings. Strings are always double-quoted, so a value such as {@code off}, {@code 12} or {@code a: b} keeps
 * its meaning as a string. Map keys are sorted, so the output never depends on the iteration order of a map.
 */
final class Yaml {

  private Yaml() {}

  /**
   * Appends one mapping entry, with nested lists and maps written in block style.
   *
   * @param out the text to append to
   * @param indent the number of spaces before the key
   * @param key the key; written as is when it is a plain identifier, quoted otherwise
   * @param value the value
   * @throws IllegalArgumentException if the value has an unsupported type
   */
  static void entry(StringBuilder out, int indent, String key, Object value) {
    String prefix = " ".repeat(indent) + key(key) + ":";
    switch (value) {
      case List<?> list when list.isEmpty() -> out.append(prefix).append(" []\n");
      case List<?> list -> {
        out.append(prefix).append('\n');
        for (Object item : list) {
          out.append(" ".repeat(indent + 2)).append("- ").append(scalar(item)).append('\n');
        }
      }
      case Map<?, ?> map when map.isEmpty() -> out.append(prefix).append(" {}\n");
      case Map<?, ?> map -> {
        out.append(prefix).append('\n');
        for (Map.Entry<String, Object> nested : sorted(map).entrySet()) {
          entry(out, indent + 2, nested.getKey(), nested.getValue());
        }
      }
      default -> out.append(prefix).append(' ').append(scalar(value)).append('\n');
    }
  }

  /**
   * Formats a single value on one line, using flow style for lists and maps.
   *
   * @param value the value
   * @return the YAML text
   * @throws IllegalArgumentException if the value has an unsupported type
   */
  static String inline(Object value) {
    return switch (value) {
      case List<?> list -> {
        StringBuilder out = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
          out.append(i == 0 ? "" : ", ").append(scalar(list.get(i)));
        }
        yield out.append(']').toString();
      }
      case Map<?, ?> map -> {
        StringBuilder out = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> entry : sorted(map).entrySet()) {
          out.append(first ? "" : ", ").append(quote(entry.getKey())).append(": ").append(inline(entry.getValue()));
          first = false;
        }
        yield out.append('}').toString();
      }
      default -> scalar(value);
    };
  }

  /**
   * Formats a string, a number or a boolean.
   *
   * @param value the value
   * @return the YAML scalar
   * @throws IllegalArgumentException if the value is not a string, a number or a boolean
   */
  static String scalar(Object value) {
    return switch (value) {
      case String text -> quote(text);
      case Integer number -> number.toString();
      case Long number -> number.toString();
      case Boolean flag -> flag.toString();
      default -> throw new IllegalArgumentException("Cannot write a " + value.getClass().getSimpleName()
          + " as a YAML scalar.");
    };
  }

  /**
   * Writes a string as a double-quoted YAML scalar.
   *
   * @param text the string
   * @return the quoted string with backslashes, quotes and control characters escaped
   */
  static String quote(String text) {
    StringBuilder out = new StringBuilder(text.length() + 2).append('"');
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        default -> {
          if (c < 0x20) {
            out.append(String.format("\\x%02x", (int) c));
          } else {
            out.append(c);
          }
        }
      }
    }
    return out.append('"').toString();
  }

  private static String key(String key) {
    return key.matches("[a-z][a-z0-9]*(?:-[a-z0-9]+)*(?:/[a-z][a-z0-9]*(?:-[a-z0-9]+)*)?") ? key : quote(key);
  }

  /**
   * Copies a map with its keys turned into strings and sorted.
   *
   * @param map the map
   * @return a sorted copy
   */
  static Map<String, Object> sorted(Map<?, ?> map) {
    Map<String, Object> sorted = new TreeMap<>();
    for (Map.Entry<?, ?> entry : map.entrySet()) {
      sorted.put(String.valueOf(entry.getKey()), entry.getValue());
    }
    return sorted;
  }
}
