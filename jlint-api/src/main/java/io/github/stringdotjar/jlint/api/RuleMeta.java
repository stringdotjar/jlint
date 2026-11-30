/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Everything tools need to know about a rule without running it.
 *
 * <p>The metadata drives configuration validation, the JSON Schema, generated documentation and report output, so it
 * should be written with as much care as the rule itself. Think of it as the label on a medicine bottle: the rule is
 * what does the work, but the label is what tells people when and how to use it.
 *
 * <p>Rule identifiers are kebab-case, such as {@code line-length}. Rule sets published by third parties should add a
 * namespace prefix followed by a slash, such as {@code acme/no-sleep}, so that they never collide with built-in
 * rules. The summary must be a single sentence on one line ending with a period; the description may be any number
 * of paragraphs separated by blank lines.
 *
 * <p>Example:
 *
 * <pre>{@code
 * RuleMeta meta = RuleMeta.builder("line-length")
 *     .category(Category.STYLE)
 *     .summary("Lines must not be longer than the configured limit.")
 *     .description("Long lines are hard to read in side-by-side diffs.")
 *     .option(OptionSpec.integer("max", 120, "The longest allowed line, in characters."))
 *     .example(CodeExample.bad("int x = 1; // imagine this line is very long"))
 *     .build();
 * }</pre>
 *
 * @param id the rule identifier, kebab-case with an optional namespace prefix
 * @param category the topic the rule belongs to
 * @param tier how much compiler work the rule needs
 * @param defaultLevel the level the rule has in the {@code jlint:recommended} preset; {@link Level#OFF} for opt-in
 *     rules
 * @param summary a one-sentence summary, shown in lists and reports
 * @param description a longer explanation of what the rule checks and why; may be empty
 * @param options the configurable options, with unique names
 * @param examples code that the rule accepts or reports
 * @param fixable whether the rule offers automatic fixes for at least some of its findings, which the generated
 *     documentation shows to users
 */
public record RuleMeta(String id, Category category, Tier tier, Level defaultLevel, String summary,
    String description, List<OptionSpec> options, List<CodeExample> examples, boolean fixable) {

  /**
   * Creates and validates the metadata of a rule that offers no automatic fixes.
   *
   * <p>This is the constructor of earlier versions, kept so that existing rule sets still compile. It behaves like
   * the canonical constructor with {@code fixable} set to {@code false}.
   *
   * @param id the rule identifier
   * @param category the rule category
   * @param tier the rule tier
   * @param defaultLevel the default level
   * @param summary the one-sentence summary
   * @param description the long description
   * @param options the options
   * @param examples the examples
   * @throws IllegalArgumentException if the identifier is malformed, the summary is not a single line ending with a
   *     period, or two options share a name
   */
  public RuleMeta(String id, Category category, Tier tier, Level defaultLevel, String summary, String description,
      List<OptionSpec> options, List<CodeExample> examples) {
    this(id, category, tier, defaultLevel, summary, description, options, examples, false);
  }

  /**
   * Creates and validates rule metadata.
   *
   * @param id the rule identifier
   * @param category the rule category
   * @param tier the rule tier
   * @param defaultLevel the default level
   * @param summary the one-sentence summary
   * @param description the long description
   * @param options the options
   * @param examples the examples
   * @param fixable whether the rule offers automatic fixes
   * @throws IllegalArgumentException if the identifier is malformed, the summary is not a single line ending with a
   *     period, or two options share a name
   */
  public RuleMeta {
    if (!Identifiers.isRuleId(id)) {
      throw new IllegalArgumentException(
          "Rule id '" + id + "' must be kebab-case with an optional 'namespace/' prefix, such as 'line-length'.");
    }
    Objects.requireNonNull(category, "category");
    Objects.requireNonNull(tier, "tier");
    Objects.requireNonNull(defaultLevel, "defaultLevel");
    String trimmed = summary.strip();
    if (trimmed.isEmpty() || trimmed.indexOf('\n') >= 0 || trimmed.indexOf('\r') >= 0 || !trimmed.endsWith(".")) {
      throw new IllegalArgumentException(
          "The summary of rule '" + id + "' must be one sentence on a single line ending with a period.");
    }
    summary = trimmed;
    description = description.strip();
    options = List.copyOf(options);
    examples = List.copyOf(examples);
    Set<String> names = new HashSet<>();
    for (OptionSpec option : options) {
      if (!names.add(option.name())) {
        throw new IllegalArgumentException("Rule '" + id + "' declares option '" + option.name() + "' twice.");
      }
    }
  }

  /**
   * Starts building metadata for a rule.
   *
   * <p>The builder defaults to {@link Tier#SYNTAX}, {@link Level#WARN}, an empty description, no options and no
   * examples. The category and summary must always be set.
   *
   * @param id the rule identifier
   * @return a new builder
   */
  public static Builder builder(String id) {
    return new Builder(id);
  }

  /**
   * Looks up an option by name.
   *
   * @param name the option name
   * @return the option, or an empty optional if the rule has no option with that name
   */
  public Optional<OptionSpec> option(String name) {
    for (OptionSpec option : options) {
      if (option.name().equals(name)) {
        return Optional.of(option);
      }
    }
    return Optional.empty();
  }

  /**
   * Collects the settings of {@link RuleMeta} step by step.
   *
   * <p>A builder is not thread-safe and is meant to be used once.
   */
  public static final class Builder {

    private final String id;
    private final List<OptionSpec> options = new ArrayList<>();
    private final List<CodeExample> examples = new ArrayList<>();
    private @Nullable Category category;
    private Tier tier = Tier.SYNTAX;
    private Level defaultLevel = Level.WARN;
    private String summary = "";
    private String description = "";
    private boolean fixable;

    private Builder(String id) {
      this.id = id;
    }

    /**
     * Adds an option.
     *
     * @param option the option to add
     * @return this builder
     */
    public Builder option(OptionSpec option) {
      options.add(Objects.requireNonNull(option, "option"));
      return this;
    }

    /**
     * Adds an example.
     *
     * @param example the example to add
     * @return this builder
     */
    public Builder example(CodeExample example) {
      examples.add(Objects.requireNonNull(example, "example"));
      return this;
    }

    /**
     * Marks the rule as one that offers automatic fixes.
     *
     * <p>Call this when at least some findings of the rule carry a {@link Fix}. A rule that says so should fix at
     * least one of its bad examples, so readers of the generated documentation can see what the fix does.
     *
     * @return this builder
     */
    public Builder fixable() {
      this.fixable = true;
      return this;
    }

    /**
     * Creates the metadata.
     *
     * @return the validated metadata
     * @throws IllegalStateException if no category was set
     * @throws IllegalArgumentException if any value is invalid; see the {@link RuleMeta} constructor
     */
    public RuleMeta build() {
      if (category == null) {
        throw new IllegalStateException("Rule '" + id + "' needs a category.");
      }
      return new RuleMeta(id, category, tier, defaultLevel, summary, description, options, examples, fixable);
    }

    /**
     * Sets the category.
     *
     * @param category the topic the rule belongs to
     * @return this builder
     */
    public Builder category(Category category) {
      this.category = category;
      return this;
    }

    /**
     * Sets the tier.
     *
     * @param tier how much compiler work the rule needs
     * @return this builder
     */
    public Builder tier(Tier tier) {
      this.tier = tier;
      return this;
    }

    /**
     * Sets the default level.
     *
     * @param level the level the rule has in the recommended preset
     * @return this builder
     */
    public Builder level(Level level) {
      this.defaultLevel = level;
      return this;
    }

    /**
     * Sets the one-sentence summary.
     *
     * @param summary a single sentence ending with a period
     * @return this builder
     */
    public Builder summary(String summary) {
      this.summary = summary;
      return this;
    }

    /**
     * Sets the long description.
     *
     * @param description one or more paragraphs separated by blank lines
     * @return this builder
     */
    public Builder description(String description) {
      this.description = description;
      return this;
    }
  }
}
