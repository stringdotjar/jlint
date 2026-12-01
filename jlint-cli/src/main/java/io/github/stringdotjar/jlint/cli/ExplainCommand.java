/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.config.Suggestions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The {@code jlint explain} command. */
final class ExplainCommand extends RuleCommand {

  ExplainCommand() {
    super("explain", "explain <rule-id>", "Describe one rule: options, defaults and examples.", """
        Usage: jlint explain <rule-id>

        Prints the summary, description, category, tier, default level, options and examples of a rule.
        """);
  }

  @Override
  int run(Env env, Rules rules) throws UsageException {
    List<String> words = env.args().positionals();
    if (words.size() != 1) {
      throw new UsageException("explain needs exactly one rule id, for example 'jlint explain line-length'.");
    }
    String id = words.get(0);
    Optional<RuleMeta> found = rules.registry().meta(id);
    if (found.isEmpty()) {
      List<String> known = new ArrayList<>();
      for (RuleMeta meta : rules.registry().metas()) {
        known.add(meta.id());
      }
      throw new UsageException("Unknown rule '" + id + "'." + Suggestions.hint(id, known)
          + " Run 'jlint rules' to list every rule.");
    }
    env.out().print(describe(found.get(), rules.registry().providerOf(id).orElse("?")));
    return Main.EXIT_OK;
  }

  static String describe(RuleMeta meta, String provider) {
    StringBuilder out = new StringBuilder();
    out.append(meta.id()).append('\n').append("=".repeat(meta.id().length())).append("\n\n");
    out.append(meta.summary()).append("\n\n");
    out.append("Category:      ").append(meta.category().id()).append('\n');
    out.append("Tier:          ").append(meta.tier().id()).append('\n');
    out.append("Default level: ").append(meta.defaultLevel().id()).append('\n');
    out.append("Provided by:   ").append(provider).append("\n");
    if (!meta.description().isEmpty()) {
      out.append('\n').append(meta.description()).append('\n');
    }
    out.append("\nOptions\n");
    out.append("  level (enum) default: ").append(meta.defaultLevel().id())
        .append("\n      The level of the rule: off, info, warn or error.\n");
    for (OptionSpec option : meta.options()) {
      out.append("  ").append(option.name()).append(" (").append(option.type().displayName()).append(") default: ")
          .append(show(option.defaultValue())).append('\n');
      for (String line : option.description().strip().split("\n")) {
        out.append("      ").append(line.strip()).append('\n');
      }
      if (!option.allowedValues().isEmpty()) {
        out.append("      Allowed values: ").append(String.join(", ", option.allowedValues())).append('\n');
      }
    }
    if (!meta.examples().isEmpty()) {
      out.append("\nExamples\n");
      for (CodeExample example : meta.examples()) {
        out.append("  ").append(example.compliant() ? "Good" : "Bad");
        if (!example.options().isEmpty()) {
          out.append(" (with ");
          boolean first = true;
          for (Map.Entry<String, Object> option : example.options().entrySet()) {
            out.append(first ? "" : ", ").append(option.getKey()).append(": ").append(option.getValue());
            first = false;
          }
          out.append(')');
        }
        if (example.explanation() != null) {
          out.append(": ").append(example.explanation().strip().replace('\n', ' '));
        }
        out.append('\n');
        for (String line : example.code().strip().split("\n")) {
          out.append(line.isBlank() ? "" : "      " + line).append('\n');
        }
      }
    }
    return out.toString();
  }

  private static String show(Object value) {
    if (value instanceof String text) {
      return "\"" + text + "\"";
    }
    if (value instanceof Map<?, ?> map && map.isEmpty()) {
      return "{}";
    }
    return value.toString();
  }
}
