/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The resolved option values of one rule, with typed accessors.
 *
 * <p>Every option declared in the rule's {@link RuleMeta} has a value: either the one from the configuration or the
 * option's default. Accessors check the requested type against the declared one, so asking for an option that does
 * not exist or with the wrong type is a programming error in the rule and throws immediately instead of returning a
 * surprising value.
 *
 * <p>Instances are immutable and safe to share between threads.
 *
 * <p>Example, inside a rule:
 *
 * <pre>{@code
 * int max = context.options().integer("max");
 * List<String> ignored = context.options().stringList("ignore-patterns");
 * }</pre>
 */
public final class RuleOptions {

  private final String ruleId;
  private final Map<String, OptionSpec> specs;
  private final Map<String, Object> values;

  private RuleOptions(String ruleId, Map<String, OptionSpec> specs, Map<String, Object> values) {
    this.ruleId = ruleId;
    this.specs = specs;
    this.values = values;
  }

  /**
   * Creates options that hold the default value of every declared option.
   *
   * @param meta the rule whose options to describe
   * @return the default options
   */
  public static RuleOptions defaults(RuleMeta meta) {
    return of(meta, Map.of());
  }

  /**
   * Creates options from configured values, filling in defaults for options that are not set.
   *
   * @param meta the rule whose options to describe
   * @param configured configured values keyed by option name, in any form {@link OptionSpec#normalize(Object)}
   *     accepts
   * @return the resolved options
   * @throws IllegalArgumentException if a key is not a declared option or a value does not fit its option
   */
  public static RuleOptions of(RuleMeta meta, Map<String, ?> configured) {
    Map<String, OptionSpec> specs = new LinkedHashMap<>();
    Map<String, Object> values = new LinkedHashMap<>();
    for (OptionSpec spec : meta.options()) {
      specs.put(spec.name(), spec);
      values.put(spec.name(), spec.defaultValue());
    }
    for (Map.Entry<String, ?> entry : configured.entrySet()) {
      OptionSpec spec = specs.get(entry.getKey());
      if (spec == null) {
        throw new IllegalArgumentException("Rule '" + meta.id() + "' has no option '" + entry.getKey() + "'.");
      }
      values.put(spec.name(), spec.normalize(entry.getValue()));
    }
    return new RuleOptions(meta.id(), Collections.unmodifiableMap(specs), Collections.unmodifiableMap(values));
  }

  /**
   * Returns the value of a string option.
   *
   * @param name the option name
   * @return the value
   * @throws IllegalArgumentException if the rule has no such option or it is not a string option
   */
  public String string(String name) {
    return (String) value(name, OptionType.STRING);
  }

  /**
   * Returns the value of an integer option.
   *
   * @param name the option name
   * @return the value
   * @throws IllegalArgumentException if the rule has no such option or it is not an integer option
   */
  public int integer(String name) {
    return (Integer) value(name, OptionType.INT);
  }

  /**
   * Returns the value of a boolean option.
   *
   * @param name the option name
   * @return the value
   * @throws IllegalArgumentException if the rule has no such option or it is not a boolean option
   */
  public boolean bool(String name) {
    return (Boolean) value(name, OptionType.BOOL);
  }

  /**
   * Returns the value of a string list option.
   *
   * @param name the option name
   * @return the unmodifiable list
   * @throws IllegalArgumentException if the rule has no such option or it is not a string list option
   */
  @SuppressWarnings("unchecked")
  public List<String> stringList(String name) {
    return (List<String>) value(name, OptionType.STRING_LIST);
  }

  /**
   * Returns the value of a string map option.
   *
   * @param name the option name
   * @return the unmodifiable map, in the order the keys were written
   * @throws IllegalArgumentException if the rule has no such option or it is not a string map option
   */
  @SuppressWarnings("unchecked")
  public Map<String, String> stringMap(String name) {
    return (Map<String, String>) value(name, OptionType.STRING_MAP);
  }

  /**
   * Returns the value of an enum option as a string.
   *
   * @param name the option name
   * @return the value, which is one of the option's allowed values
   * @throws IllegalArgumentException if the rule has no such option or it is not an enum option
   */
  public String choice(String name) {
    return (String) value(name, OptionType.ENUM);
  }

  /**
   * Returns the value of an enum option as a constant of a Java enum.
   *
   * <p>The option value is converted by upper-casing it and replacing hyphens with underscores, so the value
   * {@code lower-camel} maps to the constant {@code LOWER_CAMEL}.
   *
   * @param name the option name
   * @param type the Java enum whose constants mirror the option's allowed values
   * @param <E> the enum type
   * @return the matching constant
   * @throws IllegalArgumentException if the rule has no such option, it is not an enum option, or {@code type} has no
   *     matching constant
   */
  public <E extends Enum<E>> E choice(String name, Class<E> type) {
    String constant = choice(name).toUpperCase(Locale.ROOT).replace('-', '_');
    return Enum.valueOf(type, constant);
  }

  private Object value(String name, OptionType expected) {
    OptionSpec spec = specs.get(name);
    if (spec == null) {
      throw new IllegalArgumentException("Rule '" + ruleId + "' has no option '" + name + "'.");
    }
    if (spec.type() != expected) {
      throw new IllegalArgumentException("Option '" + name + "' of rule '" + ruleId + "' is "
          + spec.type().displayName() + ", not " + expected.displayName() + ".");
    }
    return Objects.requireNonNull(values.get(name));
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof RuleOptions that && ruleId.equals(that.ruleId) && values.equals(that.values);
  }

  @Override
  public int hashCode() {
    return Objects.hash(ruleId, values);
  }

  @Override
  public String toString() {
    return "RuleOptions[" + ruleId + " " + values + "]";
  }

  /**
   * Returns every option value keyed by name, in declaration order.
   *
   * @return an unmodifiable map of canonical values
   */
  public Map<String, Object> asMap() {
    return values;
  }
}
