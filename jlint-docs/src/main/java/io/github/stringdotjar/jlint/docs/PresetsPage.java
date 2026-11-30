/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.docs;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.config.ConfigLoader;

/**
 * Renders {@code presets.md}, which shows what each built-in preset turns on.
 */
final class PresetsPage {

  private PresetsPage() {}

  /**
   * Renders the page.
   *
   * @param registry the rules
   * @param presets the resolved level of every rule in every preset
   * @return the Markdown page
   */
  static String render(RuleRegistry registry, PresetLevels presets) {
    StringBuilder out = new StringBuilder(RulePages.GENERATED);
    out.append("# Presets\n\n");
    out.append("""
        A preset is a ready-made set of rule levels that a `jlint.yml` names in its `extends:` list, so a project \
        only writes down where it differs. A file without an `extends:` key behaves as if it said \
        `extends: [jlint:recommended]`; write `extends: []` to start with every rule off.

        Presets are assembled from fragments: every rule module may ship a `jlint/presets/<name>.yml` resource, and \
        the configuration loader merges all fragments it finds on the class path. The levels below are the result of \
        that merge for the rule modules that come with jlint, so a third-party rule set can add to them.

        """);
    out.append("| Preset | What it is for | Rules on | `error` | `warn` | `info` |\n");
    out.append("|--------|----------------|----------|---------|--------|--------|\n");
    for (String preset : presets.presets()) {
      int[] counts = new int[Level.values().length];
      for (RuleMeta meta : registry.metas()) {
        counts[presets.level(preset, meta.id()).ordinal()]++;
      }
      int on = counts[Level.INFO.ordinal()] + counts[Level.WARN.ordinal()] + counts[Level.ERROR.ordinal()];
      out.append("| ").append(Markdown.code(ConfigLoader.PRESET_PREFIX + preset)).append(" | ")
          .append(purpose(preset)).append(" | ").append(on).append(" of ").append(registry.metas().size())
          .append(" | ").append(counts[Level.ERROR.ordinal()]).append(" | ").append(counts[Level.WARN.ordinal()])
          .append(" | ").append(counts[Level.INFO.ordinal()]).append(" |\n");
    }
    out.append("""

        Rules that every preset leaves off are opinionated or need a project decision first, such as a copyright \
        template, a list of banned APIs or which methods are hot. Turn them on in your own `rules:` section. Typed \
        rules only run with [typed analysis](rules/README.md#typed-rules), whatever the preset says.

        ## Every rule in every preset
        """);
    for (Category category : Category.values()) {
      boolean header = false;
      for (RuleMeta meta : registry.metas()) {
        if (meta.category() != category) {
          continue;
        }
        if (!header) {
          out.append("\n### ").append(RulePages.title(category)).append("\n\n| Rule | Default level |");
          StringBuilder rule = new StringBuilder("|------|---------------|");
          for (String preset : presets.presets()) {
            out.append(' ').append(Markdown.code(ConfigLoader.PRESET_PREFIX + preset)).append(" |");
            rule.append("-".repeat(preset.length() + 10)).append('|');
          }
          out.append('\n').append(rule).append('\n');
          header = true;
        }
        out.append("| [").append(Markdown.code(meta.id())).append("](rules/").append(DocsGenerator.fileName(meta.id()))
            .append(") | ").append(Markdown.code(meta.defaultLevel().id())).append(" |");
        for (String preset : presets.presets()) {
          out.append(' ').append(Markdown.code(presets.level(preset, meta.id()).id())).append(" |");
        }
        out.append('\n');
      }
    }
    return out.toString();
  }

  private static String purpose(String preset) {
    return switch (preset) {
      case "recommended" -> "The default. Every rule starts at its default level, and the rule modules adjust a few. "
          + "Findings that are almost always real problems are on; opinionated rules are off.";
      case "strict" -> "Everything in `jlint:recommended`, with most warnings raised to errors, for projects that "
          + "want a clean build to mean clean code.";
      default -> "A preset shipped by a rule module.";
    };
  }
}
