/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Writes plain Java values as pretty-printed JSON.
 *
 * <p>jlint produces several JSON documents (reports, SARIF logs and the configuration schema) and none of them needs
 * a full JSON library, so this small writer is shared instead. Values are built from ordinary objects:
 *
 * <ul>
 *   <li>{@link Map} becomes an object; keys are converted with {@link String#valueOf(Object)} and keep the map's
 *       iteration order, so use a {@link LinkedHashMap} for a stable layout.
 *   <li>{@link Iterable} becomes an array.
 *   <li>{@link CharSequence} and {@link Enum} become strings.
 *   <li>{@link Number} and {@link Boolean} are written as they are, and {@code null} becomes {@code null}.
 * </ul>
 *
 * <p>Output uses two-space indentation and {@code \n} line breaks and ends without a trailing newline.
 */
public final class Json {

  private Json() {}

  /**
   * Converts a value to JSON text.
   *
   * @param value the value to write
   * @return the JSON text
   * @throws IllegalArgumentException if the value contains an unsupported type or a non-finite number
   */
  public static String write(@Nullable Object value) {
    StringBuilder out = new StringBuilder(256);
    write(value, out);
    return out.toString();
  }

  /**
   * Writes a value as JSON text to an output.
   *
   * @param value the value to write
   * @param out where to write the text
   * @throws IllegalArgumentException if the value contains an unsupported type or a non-finite number
   * @throws UncheckedIOException if writing to {@code out} fails
   */
  public static void write(@Nullable Object value, Appendable out) {
    try {
      writeValue(value, out, 0);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Quotes and escapes a string as a JSON string literal.
   *
   * @param text the text to quote
   * @return the JSON string literal, including the surrounding quotes
   */
  public static String quote(CharSequence text) {
    StringBuilder out = new StringBuilder(text.length() + 2);
    try {
      writeString(text, out);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return out.toString();
  }

  private static void writeValue(@Nullable Object value, Appendable out, int depth) throws IOException {
    switch (value) {
      case null -> out.append("null");
      case CharSequence text -> writeString(text, out);
      case Enum<?> constant -> writeString(constant.name(), out);
      case Boolean flag -> out.append(flag.toString());
      case Double number when number.isNaN() || number.isInfinite() -> throw nonFinite(number);
      case Float number when number.isNaN() || number.isInfinite() -> throw nonFinite(number);
      case Number number -> out.append(number.toString());
      case Map<?, ?> map -> writeMap(map, out, depth);
      case Iterable<?> list -> writeList(list, out, depth);
      default -> throw new IllegalArgumentException(
          "Cannot write a value of type " + value.getClass().getName() + " as JSON.");
    }
  }

  private static void writeMap(Map<?, ?> map, Appendable out, int depth) throws IOException {
    if (map.isEmpty()) {
      out.append("{}");
      return;
    }
    out.append('{');
    Iterator<? extends Map.Entry<?, ?>> entries = map.entrySet().iterator();
    while (entries.hasNext()) {
      Map.Entry<?, ?> entry = entries.next();
      newline(out, depth + 1);
      writeString(String.valueOf(entry.getKey()), out);
      out.append(": ");
      writeValue(entry.getValue(), out, depth + 1);
      if (entries.hasNext()) {
        out.append(',');
      }
    }
    newline(out, depth);
    out.append('}');
  }

  private static void writeList(Iterable<?> list, Appendable out, int depth) throws IOException {
    Iterator<?> items = list.iterator();
    if (!items.hasNext()) {
      out.append("[]");
      return;
    }
    out.append('[');
    while (items.hasNext()) {
      newline(out, depth + 1);
      writeValue(items.next(), out, depth + 1);
      if (items.hasNext()) {
        out.append(',');
      }
    }
    newline(out, depth);
    out.append(']');
  }

  private static void newline(Appendable out, int depth) throws IOException {
    out.append('\n');
    for (int i = 0; i < depth; i++) {
      out.append("  ");
    }
  }

  private static void writeString(CharSequence text, Appendable out) throws IOException {
    out.append('"');
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        case '\b' -> out.append("\\b");
        case '\f' -> out.append("\\f");
        default -> {
          if (c < 0x20 || c == '\u2028' || c == '\u2029') {
            out.append(String.format("\\u%04x", (int) c));
          } else {
            out.append(c);
          }
        }
      }
    }
    out.append('"');
  }

  private static IllegalArgumentException nonFinite(Number number) {
    return new IllegalArgumentException("JSON cannot represent the number " + number + ".");
  }
}
