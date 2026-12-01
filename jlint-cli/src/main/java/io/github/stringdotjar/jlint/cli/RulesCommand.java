/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.api.Json;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** The {@code jlint rules} command. */
final class RulesCommand extends RuleCommand {

  RulesCommand() {
    super("rules", "rules", "List every available rule.", """
        Usage: jlint rules [--format text|json]

        Lists every rule with its category, tier, default level and summary.
        """, Set.of(), Set.of("format"));
  }

  @Override
  int run(Env env, Rules rules) throws UsageException {
    if (!env.args().positionals().isEmpty()) {
      throw new UsageException("rules takes no arguments, but got '" + env.args().positionals().get(0) + "'.");
    }
    @Nullable String format = env.args().value("format");
    RuleRegistry registry = rules.registry();
    if (format == null || format.equals("text") || format.equals("console")) {
      env.out().print(table(registry));
    } else if (format.equals("json")) {
      env.out().println(json(registry));
    } else {
      throw new UsageException("Unknown format '" + format + "' for rules; expected text or json.");
    }
    return Main.EXIT_OK;
  }

  static String table(RuleRegistry registry) {
    List<RuleMeta> metas = registry.metas();
    int idWidth = 4;
    int categoryWidth = 8;
    for (RuleMeta meta : metas) {
      idWidth = Math.max(idWidth, meta.id().length());
      categoryWidth = Math.max(categoryWidth, meta.category().id().length());
    }
    String row = "%-" + idWidth + "s  %-" + categoryWidth + "s  %-6s  %-7s  %s\n";
    StringBuilder out = new StringBuilder(row.formatted("RULE", "CATEGORY", "TIER", "LEVEL", "SUMMARY"));
    for (RuleMeta meta : metas) {
      out.append(row.formatted(meta.id(), meta.category().id(), meta.tier().id(), meta.defaultLevel().id(),
          meta.summary()));
    }
    return out.toString();
  }

  static String json(RuleRegistry registry) {
    List<Object> list = new ArrayList<>();
    for (RuleMeta meta : registry.metas()) {
      Map<String, Object> entry = new LinkedHashMap<>();
      entry.put("id", meta.id());
      entry.put("category", meta.category().id());
      entry.put("tier", meta.tier().id());
      entry.put("level", meta.defaultLevel().id());
      entry.put("summary", meta.summary());
      entry.put("provider", registry.providerOf(meta.id()).orElse(""));
      list.add(entry);
    }
    return Json.write(list);
  }
}
