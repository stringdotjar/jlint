/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Describes one configurable option of a rule.
 *
 * <p>Option specs serve three purposes: the configuration loader validates user values against them, the JSON
 * Schema generator turns them into editor completion, and the documentation generator lists them on the rule's page.
 * A rule reads the resulting values through {@link RuleOptions}.
 *
 * <p>Names are kebab-case, such as {@code max-length}. The name {@code level} is reserved because the configuration
 * file uses it for the rule level. The default value is stored in the canonical form of the option's type (see
 * {@link OptionType}).
 *
 * <p>Example:
 *
 * <pre>{@code
 * OptionSpec max = OptionSpec.integer("max", 120, "The longest allowed line, in characters.");
 * OptionSpec style = OptionSpec.choice("style", "upper", "How constants are cased.", "upper", "lower");
 * }</pre>
 *
 * @param name the option name in kebab-case
 * @param type the value type
 * @param defaultValue the value used when the configuration does not set the option, in canonical form
 * @param description one or more sentences explaining what the option does
 * @param allowedValues the permitted values of an {@link OptionType#ENUM} option; empty for every other type
 */
public record OptionSpec(String name, OptionType type, Object defaultValue, String description,
    List<String> allowedValues) {

  /**
   * Creates and validates an option spec.
   *
   * @param name the option name in kebab-case
   * @param type the value type
   * @param defaultValue the default value, in any form {@link #normalize(Object)} accepts
   * @param description what the option does
   * @param allowedValues the permitted values of an enum option, or an empty list
   * @throws IllegalArgumentException if the name is not kebab-case or is {@code level}, the description is blank,
   *     allowed values are given for a non-enum type or missing for an enum type, or the default value does not fit
   *     the type
   */
  public OptionSpec {
    Objects.requireNonNull(type, "type");
    if (!Identifiers.isKebab(name)) {
      throw new IllegalArgumentException("Option name '" + name + "' must be kebab-case, such as 'max-length'.");
    }
    if (name.equals("level")) {
      throw new IllegalArgumentException("Option name 'level' is reserved for the rule level.");
    }
    if (description.isBlank()) {
      throw new IllegalArgumentException("Option '" + name + "' needs a description.");
    }
    allowedValues = List.copyOf(allowedValues);
    if (type == OptionType.ENUM && allowedValues.isEmpty()) {
      throw new IllegalArgumentException("Enum option '" + name + "' needs at least one allowed value.");
    }
    if (type != OptionType.ENUM && !allowedValues.isEmpty()) {
      throw new IllegalArgumentException("Only enum options may list allowed values, but '" + name + "' is "
          + type.displayName() + ".");
    }
    defaultValue = normalize(name, type, allowedValues, defaultValue);
  }

  /**
   * Creates a string option.
   *
   * @param name the option name in kebab-case
   * @param defaultValue the default value
   * @param description what the option does
   * @return the new spec
   */
  public static OptionSpec string(String name, String defaultValue, String description) {
    return new OptionSpec(name, OptionType.STRING, defaultValue, description, List.of());
  }

  /**
   * Creates an integer option.
   *
   * @param name the option name in kebab-case
   * @param defaultValue the default value
   * @param description what the option does
   * @return the new spec
   */
  public static OptionSpec integer(String name, int defaultValue, String description) {
    return new OptionSpec(name, OptionType.INT, defaultValue, description, List.of());
  }

  /**
   * Creates a boolean option.
   *
   * @param name the option name in kebab-case
   * @param defaultValue the default value
   * @param description what the option does
   * @return the new spec
   */
  public static OptionSpec bool(String name, boolean defaultValue, String description) {
    return new OptionSpec(name, OptionType.BOOL, defaultValue, description, List.of());
  }

  /**
   * Creates a string list option.
   *
   * @param name the option name in kebab-case
   * @param defaultValue the default list
   * @param description what the option does
   * @return the new spec
   */
  public static OptionSpec stringList(String name, List<String> defaultValue, String description) {
    return new OptionSpec(name, OptionType.STRING_LIST, defaultValue, description, List.of());
  }

  /**
   * Creates a string map option.
   *
   * @param name the option name in kebab-case
   * @param defaultValue the default map
   * @param description what the option does
   * @return the new spec
   */
  public static OptionSpec stringMap(String name, Map<String, String> defaultValue, String description) {
    return new OptionSpec(name, OptionType.STRING_MAP, defaultValue, description, List.of());
  }

  /**
   * Creates an enum option that accepts one of a fixed set of strings.
   *
   * @param name the option name in kebab-case
   * @param defaultValue the default value, which must be one of {@code allowedValues}
   * @param description what the option does
   * @param allowedValues the permitted values
   * @return the new spec
   */
  public static OptionSpec choice(String name, String defaultValue, String description, String... allowedValues) {
    return new OptionSpec(name, OptionType.ENUM, defaultValue, description, List.of(allowedValues));
  }

  /**
   * Checks a raw value against this option and converts it to the canonical form of its type.
   *
   * <p>The raw value usually comes straight from a YAML parser, so integers may arrive as {@link Long} or
   * {@link BigInteger}, lists as any {@link List} and maps as any {@link Map}. Conversion is strict: a number is not
   * accepted where a string is expected and a single string is not accepted where a list is expected, so that typos
   * in configuration files are caught instead of silently reinterpreted.
   *
   * @param raw the value to check
   * @return the value in canonical form; lists and maps are unmodifiable copies
   * @throws IllegalArgumentException if the value does not fit the option; the message is meant for end users
   */
  public Object normalize(@Nullable Object raw) {
    return normalize(name, type, allowedValues, raw);
  }

  private static Object normalize(String name, OptionType type, List<String> allowed, @Nullable Object raw) {
    if (raw == null) {
      throw new IllegalArgumentException("Option '" + name + "' expects " + article(type) + " but has no value.");
    }
    return switch (type) {
      case STRING -> {
        if (raw instanceof String text) {
          yield text;
        }
        throw mismatch(name, type, raw);
      }
      case INT -> normalizeInt(name, raw);
      case BOOL -> {
        if (raw instanceof Boolean flag) {
          yield flag;
        }
        throw mismatch(name, type, raw);
      }
      case STRING_LIST -> {
        if (!(raw instanceof List<?> list)) {
          throw mismatch(name, type, raw);
        }
        List<String> copy = new ArrayList<>(list.size());
        for (Object element : list) {
          if (!(element instanceof String text)) {
            throw new IllegalArgumentException(
                "Option '" + name + "' expects a list of strings, but it contains " + describe(element) + ".");
          }
          copy.add(text);
        }
        yield Collections.unmodifiableList(copy);
      }
      case STRING_MAP -> {
        if (!(raw instanceof Map<?, ?> map)) {
          throw mismatch(name, type, raw);
        }
        Map<String, String> copy = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
          if (!(entry.getKey() instanceof String key) || !(entry.getValue() instanceof String value)) {
            throw new IllegalArgumentException("Option '" + name
                + "' expects a map of strings to strings, but it contains an entry with "
                + describe(entry.getKey()) + " and " + describe(entry.getValue()) + ".");
          }
          copy.put(key, value);
        }
        yield Collections.unmodifiableMap(copy);
      }
      case ENUM -> {
        if (raw instanceof String text && allowed.contains(text)) {
          yield text;
        }
        throw new IllegalArgumentException("Option '" + name + "' must be one of " + String.join(", ", allowed)
            + ", but got " + describe(raw) + ".");
      }
    };
  }

  private static Integer normalizeInt(String name, Object raw) {
    BigInteger value;
    if (raw instanceof Integer number) {
      return number;
    } else if (raw instanceof Long || raw instanceof Short || raw instanceof Byte) {
      value = BigInteger.valueOf(((Number) raw).longValue());
    } else if (raw instanceof BigInteger big) {
      value = big;
    } else {
      throw mismatch(name, OptionType.INT, raw);
    }
    if (value.bitLength() >= Integer.SIZE) {
      throw new IllegalArgumentException("Option '" + name + "' must fit in a 32-bit integer, but got " + value + ".");
    }
    return value.intValue();
  }

  private static IllegalArgumentException mismatch(String name, OptionType type, Object raw) {
    return new IllegalArgumentException(
        "Option '" + name + "' expects " + article(type) + ", but got " + describe(raw) + ".");
  }

  private static String article(OptionType type) {
    return switch (type) {
      case INT -> "an int";
      case ENUM -> "an enum value";
      default -> "a " + type.displayName();
    };
  }

  private static String describe(@Nullable Object value) {
    return switch (value) {
      case null -> "nothing";
      case String text -> "the string \"" + text + "\"";
      case Boolean flag -> "the boolean " + flag;
      case Number number -> "the number " + number;
      case List<?> _ -> "a list";
      case Map<?, ?> _ -> "a map";
      default -> "a value of type " + value.getClass().getSimpleName();
    };
  }
}
