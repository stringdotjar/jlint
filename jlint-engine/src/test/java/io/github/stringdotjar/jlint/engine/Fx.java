/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleProvider;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import io.github.stringdotjar.jlint.config.JlintConfig;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

final class Fx {

  private Fx() {}

  static RuleMeta meta(String id, Tier tier, Level level) {
    return RuleMeta.builder(id).category(Category.STYLE).tier(tier).level(level).summary("Checks " + id + ".")
        .build();
  }

  static Rule rule(RuleMeta meta, Function<RuleContext, @Nullable FileCheck> start) {
    return new Rule() {
      @Override
      public RuleMeta meta() {
        return meta;
      }

      @Override
      public @Nullable FileCheck start(RuleContext context) {
        return start.apply(context);
      }
    };
  }

  static Rule onKinds(String id, Set<Tree.Kind> kinds, BiConsumer<RuleContext, TreePath> enter) {
    return rule(meta(id, Tier.SYNTAX, Level.WARN), ctx -> new FileCheck() {
      @Override
      public Set<Tree.Kind> kinds() {
        return kinds;
      }

      @Override
      public void enter(TreePath path) {
        enter.accept(ctx, path);
      }
    });
  }

  static Rule text(String id, String needle) {
    return rule(meta(id, Tier.SYNTAX, Level.WARN), ctx -> new FileCheck() {
      @Override
      public void finish() {
        String source = ctx.source();
        for (int i = source.indexOf(needle); i >= 0; i = source.indexOf(needle, i + 1)) {
          ctx.report("Found " + needle + ".", i, i + needle.length());
        }
      }
    });
  }

  static Rule shrink(String id, String pair, String single) {
    return rule(meta(id, Tier.SYNTAX, Level.WARN), ctx -> new FileCheck() {
      @Override
      public void finish() {
        String source = ctx.source();
        for (int i = source.indexOf(pair); i >= 0; i = source.indexOf(pair, i + 1)) {
          ctx.report("Shrink " + pair + ".", i, i + pair.length(),
              Fix.of("Shrink.", TextEdit.replace(i, i + pair.length(), single)));
        }
      }
    });
  }

  static RuleRegistry registry(Rule... rules) {
    List<Rule> list = List.of(rules);
    return RuleRegistry.of(List.of(new EngineRuleProvider(), new RuleProvider() {
      @Override
      public String id() {
        return "fixture";
      }

      @Override
      public List<Rule> rules() {
        return list;
      }
    }));
  }

  static JlintConfig config(RuleRegistry registry, Path dir, String yaml) {
    try {
      return new ConfigLoader(registry).parse(yaml, dir, "test.yml");
    } catch (ConfigException e) {
      throw new IllegalStateException(e.getMessage(), e);
    }
  }

  static Path write(Path dir, String name, String content) {
    try {
      Path file = dir.resolve(name);
      Files.createDirectories(file.getParent());
      Files.writeString(file, content, StandardCharsets.UTF_8);
      return file.toAbsolutePath().normalize();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static LintRequest.Builder request(Path dir) {
    return LintRequest.builder().baseDirectory(dir).root(dir);
  }

  static List<String> summary(LintResult result) {
    List<String> out = new ArrayList<>();
    for (Finding finding : result.findings()) {
      out.add(finding.ruleId() + "@" + finding.file().getFileName() + ":" + finding.range().startLine());
    }
    return out;
  }
}
