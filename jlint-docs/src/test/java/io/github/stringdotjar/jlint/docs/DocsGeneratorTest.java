/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.docs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleProvider;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.api.Tier;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DocsGeneratorTest {

  private static final ClassLoader LOADER = DocsGeneratorTest.class.getClassLoader();

  private static final RuleMeta TRICKY = RuleMeta.builder("acme/pipe-rule")
      .category(Category.STYLE)
      .tier(Tier.TYPED)
      .level(Level.OFF)
      .fixable()
      .summary("Cells with | pipes and `ticks` stay intact.")
      .description("First paragraph with a_b and <b>.\n\n# Second paragraph that looks like a heading.")
      .option(OptionSpec.string("sep", "a|b`c", "The separator | to use, in `code`."))
      .option(OptionSpec.choice("mode", "fast", "How it runs.", "fast", "slow"))
      .option(OptionSpec.stringMap("names", Map.of("b", "2", "a", "1"), "Renamed things."))
      .example(CodeExample.bad("String s = \"```\";", "Has | a pipe.").with(Map.of("sep", "x", "mode", "slow")))
      .example(CodeExample.good("int x;"))
      .build();

  private static final RuleMeta PLAIN = RuleMeta.builder("plain-rule")
      .category(Category.DOCS)
      .summary("A plain rule.")
      .build();

  @Test
  void fileNamesReplaceTheNamespaceSlash() {
    assertEquals("naming.md", DocsGenerator.fileName("naming"));
    assertEquals("jlint--parse-error.md", DocsGenerator.fileName("jlint/parse-error"));
  }

  @Test
  void rendersEveryPageOfTheRealRules() {
    SortedMap<String, String> pages = DocsGenerator.load(LOADER).render();
    RuleRegistry registry = RuleRegistry.load(LOADER);
    assertTrue(pages.containsKey("rules/README.md"));
    assertTrue(pages.containsKey("presets.md"));
    assertTrue(pages.containsKey("configuration.md"));
    assertTrue(pages.get("jlint.schema.json").startsWith("{"));
    for (RuleMeta meta : registry.metas()) {
      String page = pages.get("rules/" + DocsGenerator.fileName(meta.id()));
      assertTrue(page.startsWith(RulePages.GENERATED + "# `" + meta.id() + "`"), meta.id());
      assertTrue(pages.get("rules/README.md").contains("](" + DocsGenerator.fileName(meta.id()) + ")"), meta.id());
    }
    assertEquals(registry.metas().size() + 4, pages.size());
    assertTrue(pages.containsKey("rules/jlint--parse-error.md"));
    assertFalse(pages.get("configuration.md").contains("{{"));
  }

  @Test
  void configurationSnippetsAreValidConfiguration(@TempDir Path dir) throws ConfigException {
    RuleRegistry registry = RuleRegistry.load(LOADER);
    ConfigLoader loader = new ConfigLoader(registry, LOADER);
    SortedMap<String, String> pages = DocsGenerator.load(LOADER).render();
    for (RuleMeta meta : registry.metas()) {
      String page = pages.get("rules/" + DocsGenerator.fileName(meta.id()));
      int start = page.indexOf("```yaml\n");
      String yaml = page.substring(start + 8, page.indexOf("```\n", start + 8));
      Level expected = meta.defaultLevel() == Level.OFF ? Level.WARN : meta.defaultLevel();
      assertEquals(expected, loader.parse(yaml, dir, meta.id()).forFile(dir.resolve("A.java")).level(meta.id()),
          meta.id());
    }
  }

  @Test
  void presetLevelsComeFromTheRealPresets() {
    PresetLevels presets = PresetLevels.resolve(RuleRegistry.load(LOADER), LOADER);
    assertEquals(List.of("recommended", "strict"), presets.presets());
    assertEquals(Level.WARN, presets.level("recommended", "need-braces"));
    assertEquals(Level.ERROR, presets.level("strict", "need-braces"));
    assertEquals(Level.ERROR, presets.level("recommended", "jlint/parse-error"));
    assertEquals(Level.OFF, presets.level("strict", "hot-path-allocation"));
    assertEquals(Level.OFF, presets.level("unknown", "need-braces"));
  }

  @Test
  void escapesMetadataInTables() {
    DocsGenerator generator = generator(PLAIN, TRICKY);
    String page = generator.render().get("rules/acme--pipe-rule.md");
    assertTrue(page.contains("Cells with \\| pipes and \\`ticks\\` stay intact."), page);
    assertTrue(page.contains("| `sep` | string | ``\"a\\|b`c\"`` |  | The separator \\| to use, in \\`code\\`. |"),
        page);
    assertTrue(page.contains("| `mode` | enum | `\"fast\"` | `fast`, `slow` | How it runs. |"), page);
    assertTrue(page.contains("| `names` | string map | `{\"a\": \"1\", \"b\": \"2\"}` |"), page);
    assertTrue(page.contains("First paragraph with a\\_b and \\<b\\>.\n\n\\# Second paragraph"), page);
    assertTrue(page.contains("[typed](README.md#typed-rules)"), page);
    assertTrue(page.contains("| Automatic fix | yes, for some findings |"), page);
    assertTrue(page.contains("    # The rule is off by default."), page);
    assertTrue(page.contains("    names:\n      a: \"1\"\n      b: \"2\"\n"), page);
    assertTrue(page.contains("    mode: \"slow\"\n    sep: \"x\"\n"), page);
    assertTrue(page.contains("````java\nString s = \"```\";\n````\n"), page);
    String index = generator.render().get("rules/README.md");
    assertTrue(index.contains("| [`acme/pipe-rule`](acme--pipe-rule.md) *typed* | Cells with \\| pipes"), index);
    assertTrue(index.contains("| [`plain-rule`](plain-rule.md) | A plain rule. | `warn` | `error` | no |"), index);
    assertFalse(index.contains("## Grammar"), index);
  }

  @Test
  void outputIsDeterministic() {
    SortedMap<String, String> first = generator(PLAIN, TRICKY).render();
    SortedMap<String, String> second = generator(TRICKY, PLAIN).render();
    assertEquals(first, second);
    assertEquals(List.copyOf(first.keySet()), List.copyOf(second.keySet()));
    assertEquals(DocsGenerator.load(LOADER).render(), DocsGenerator.load(LOADER).render());
  }

  @Test
  void stalePagesAreFoundAndRewritten(@TempDir Path dir) throws IOException {
    DocsGenerator generator = generator(PLAIN, TRICKY);
    assertEquals(List.copyOf(generator.render().keySet()), generator.stale(dir));
    generator.write(dir);
    assertEquals(List.of(), generator.stale(dir));

    Files.writeString(dir.resolve("rules/plain-rule.md"), "edited", StandardCharsets.UTF_8);
    Files.delete(dir.resolve("presets.md"));
    Files.writeString(dir.resolve("rules/removed-rule.md"), "old", StandardCharsets.UTF_8);
    Files.writeString(dir.resolve("rules/notes.txt"), "kept", StandardCharsets.UTF_8);
    Files.writeString(dir.resolve("guide.md"), "kept", StandardCharsets.UTF_8);
    assertEquals(List.of("presets.md", "rules/plain-rule.md", "rules/removed-rule.md"), generator.stale(dir));

    generator.write(dir);
    assertEquals(List.of(), generator.stale(dir));
    assertFalse(Files.exists(dir.resolve("rules/removed-rule.md")));
    assertTrue(Files.exists(dir.resolve("rules/notes.txt")));
    assertTrue(Files.exists(dir.resolve("guide.md")));
  }

  @Test
  void configurationTemplateRejectsUnknownPlaceholders() {
    RuleRegistry registry = registry(PLAIN);
    PresetLevels presets = new PresetLevels(List.of(), Map.of());
    assertThrows(IllegalArgumentException.class, () -> ConfigurationPage.render("{{nope}}", registry, presets));
    String page = ConfigurationPage.render("{{files}} {{levels}} {{java-default}}", registry, presets);
    assertEquals("`jlint.yml` or `jlint.yaml` `off`, `info`, `warn`, `error` `25`", page);
  }

  @Test
  void keyTableCoversNestedKeys() {
    String page = DocsGenerator.load(LOADER).render().get("configuration.md");
    for (String key : List.of("extends", "java", "docs.style", "docs.language", "rules", "overrides[].paths",
        "overrides[].rules", "exclude", "baseline", "grammar.words", "grammar.languagetool.enabled")) {
      assertTrue(page.contains("| [`" + key + "`](#"), key);
    }
    assertTrue(page.contains("| [`docs.style`](#docs) | one of `markdown`, `classic`, `either` | `either` |"), page);
    assertTrue(page.contains("| [`overrides`](#overrides) | list of mappings | `[]` |"), page);
    assertTrue(page.contains("| [`exclude`](#exclude) | list of strings | `[]` |"), page);
  }

  private static DocsGenerator generator(RuleMeta... metas) {
    Map<String, Level> recommended = new TreeMap<>();
    Map<String, Level> strict = new TreeMap<>();
    for (RuleMeta meta : metas) {
      recommended.put(meta.id(), meta.defaultLevel());
      strict.put(meta.id(), meta.defaultLevel().enabled() ? Level.ERROR : Level.OFF);
    }
    PresetLevels presets = new PresetLevels(List.of("recommended", "strict"),
        Map.of("recommended", recommended, "strict", strict));
    return new DocsGenerator(registry(metas), presets, ConfigurationPage.template());
  }

  private static RuleRegistry registry(RuleMeta... metas) {
    return RuleRegistry.of(List.of(new RuleProvider() {
      @Override
      public String id() {
        return "test";
      }

      @Override
      public List<Rule> rules() {
        return List.of(metas).stream().map(DocsGeneratorTest::rule).toList();
      }
    }));
  }

  private static Rule rule(RuleMeta meta) {
    return new Rule() {
      @Override
      public RuleMeta meta() {
        return meta;
      }

      @Override
      public @Nullable FileCheck start(RuleContext context) {
        return null;
      }
    };
  }
}
