/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.CommentKind;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.ProseKind;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.api.Tier;
import io.github.stringdotjar.jlint.config.JlintConfig;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DispatchTest {

  @TempDir
  Path dir;

  private LintResult lint(RuleRegistry registry, String yaml, LintRequest request) {
    JlintConfig config = Fx.config(registry, dir, yaml);
    return new Linter(registry, config).lint(request);
  }

  @Test
  void walksOnceAndDispatchesByKind() {
    Fx.write(dir, "A.java", "class A { void f() {} int g() { return 1; } }");
    List<String> events = new ArrayList<>();
    List<String> wholeFile = new ArrayList<>();
    Rule classes = Fx.rule(Fx.meta("class-rule", Tier.SYNTAX, Level.WARN), ctx -> new FileCheck() {
      @Override
      public Set<Tree.Kind> kinds() {
        return Set.of(Tree.Kind.COMPILATION_UNIT, Tree.Kind.CLASS);
      }

      @Override
      public void enter(TreePath path) {
        events.add("enter-" + path.getLeaf().getKind());
      }

      @Override
      public void leave(TreePath path) {
        events.add("leave-" + path.getLeaf().getKind());
      }
    });
    Rule methods = Fx.onKinds("method-rule", Set.of(Tree.Kind.METHOD), (ctx, path) -> events.add("method"));
    Rule whole = Fx.rule(Fx.meta("whole-rule", Tier.SYNTAX, Level.WARN), ctx -> new FileCheck() {
      @Override
      public void enter(TreePath path) {
        wholeFile.add("never");
      }

      @Override
      public void finish() {
        wholeFile.add("finish");
      }
    });
    LintResult result = lint(Fx.registry(classes, methods, whole), "", Fx.request(dir).build());
    assertTrue(result.findings().isEmpty());
    assertEquals(List.of("enter-COMPILATION_UNIT", "enter-CLASS", "method", "method", "leave-CLASS",
        "leave-COMPILATION_UNIT"), events);
    assertEquals(List.of("finish"), wholeFile);
  }

  @Test
  void scansEachTreeOncePerRunNotPerRule() {
    Fx.write(dir, "A.java", "class A { int x; }");
    AtomicInteger starts = new AtomicInteger();
    AtomicInteger visits = new AtomicInteger();
    List<Rule> rules = new ArrayList<>();
    for (int i = 0; i < 3; i++) {
      rules.add(Fx.rule(Fx.meta("rule-" + i, Tier.SYNTAX, Level.WARN), ctx -> {
        starts.incrementAndGet();
        return new FileCheck() {
          @Override
          public Set<Tree.Kind> kinds() {
            return Set.of(Tree.Kind.VARIABLE);
          }

          @Override
          public void enter(TreePath path) {
            visits.incrementAndGet();
          }
        };
      }));
    }
    lint(Fx.registry(rules.toArray(new Rule[0])), "", Fx.request(dir).build());
    assertEquals(3, starts.get());
    assertEquals(3, visits.get());
  }

  @Test
  void contextExposesFileSourceCommentsAndOptions() {
    Path file = Fx.write(dir, "A.java", "// hello\nclass A {}");
    List<Object> seen = new ArrayList<>();
    Rule rule = Fx.rule(Fx.meta("probe", Tier.SYNTAX, Level.INFO), ctx -> {
      seen.add(ctx.file());
      seen.add(ctx.comments().getFirst().kind());
      seen.add(ctx.level());
      seen.add(ctx.typed());
      seen.add(ctx.trees().isPresent());
      seen.add(ctx.settings().javaRelease());
      seen.add(ctx.lines().lineCount());
      return null;
    });
    lint(Fx.registry(rule), "", Fx.request(dir).build());
    assertEquals(List.of(file, CommentKind.LINE, Level.INFO, false, true, 25, 2), seen);
  }

  @Test
  void levelsAreResolvedPerFileAndOverride() {
    Fx.write(dir, "src/A.java", "class A {} // TODO\n");
    Fx.write(dir, "gen/B.java", "class B {} // TODO\n");
    Fx.write(dir, "test/C.java", "class C {} // TODO\n");
    String yaml = """
        rules:
          todo: error
        overrides:
          - paths: ["gen/**"]
            rules:
              todo: off
          - paths: ["test/**"]
            rules:
              todo: info
        """;
    List<Finding> found = lint(Fx.registry(Fx.text("todo", "TODO")), yaml, Fx.request(dir).build()).findings();
    assertEquals(2, found.size());
    assertEquals("A.java", found.get(0).file().getFileName().toString());
    assertEquals(Level.ERROR, found.get(0).level());
    assertEquals("C.java", found.get(1).file().getFileName().toString());
    assertEquals(Level.INFO, found.get(1).level());
  }

  @Test
  void typedRulesAreSkippedWithOneNoteWhenTypedIsOff() {
    Fx.write(dir, "A.java", "class A { String s; }");
    Fx.write(dir, "B.java", "class B { String s; }");
    Rule typed = typedRule(new ArrayList<>());
    LintResult result = lint(Fx.registry(typed), "", Fx.request(dir).build());
    assertTrue(result.findings().isEmpty());
    assertEquals(1, result.notes().size());
    assertTrue(result.notes().getFirst().contains("typed-rule"));
  }

  @Test
  void typedRulesRunWhenTypedIsOn() {
    Fx.write(dir, "A.java", "class A { String s; }");
    List<Boolean> flags = new ArrayList<>();
    LintResult result = lint(Fx.registry(typedRule(flags)), "", Fx.request(dir).typed(true).build());
    assertEquals(List.of(true), flags);
    assertEquals(1, result.findings().size());
    assertEquals("Resolved s.", result.findings().getFirst().message());
    assertTrue(result.notes().isEmpty());
  }

  @Test
  void typedRulesThatAreOffDoNotTriggerAnalysisOrNote() {
    Fx.write(dir, "A.java", "class A {}");
    LintResult result = lint(Fx.registry(typedRule(new ArrayList<>())), "rules:\n  typed-rule: off\n",
        Fx.request(dir).build());
    assertTrue(result.notes().isEmpty());
  }

  @Test
  void typedAnalysisSurvivesBrokenSiblingFiles() {
    Fx.write(dir, "A.java", "class A { String s; }");
    Fx.write(dir, "B.java", "class B { void f( }");
    LintResult result = lint(Fx.registry(typedRule(new ArrayList<>())), "", Fx.request(dir).typed(true).build());
    assertEquals(List.of("typed-rule@A.java:1", "jlint/parse-error@B.java:1"), Fx.summary(result));
  }

  @Test
  void classpathIsPassedToTheCompiler() {
    Fx.write(dir, "A.java", "class A { String s; }");
    LintResult result = lint(Fx.registry(typedRule(new ArrayList<>())), "",
        Fx.request(dir).typed(true).classpath(List.of(dir.resolve("missing.jar"))).release(17).build());
    assertEquals(1, result.findings().size());
  }

  @Test
  void parseErrorsBecomeFindingsAndSkipOtherRules() {
    Fx.write(dir, "A.java", "class A { void f( }\n// TODO\n");
    Fx.write(dir, "B.java", "class B {} // TODO\n");
    LintResult result = lint(Fx.registry(Fx.text("todo", "TODO")), "", Fx.request(dir).build());
    List<String> summary = Fx.summary(result);
    assertTrue(summary.contains("todo@B.java:1"));
    assertFalse(summary.contains("todo@A.java:2"));
    Finding error = result.findings().stream().filter(f -> f.ruleId().equals("jlint/parse-error")).findFirst()
        .orElseThrow();
    assertEquals(Level.ERROR, error.level());
    assertEquals("A.java", error.file().getFileName().toString());
    assertTrue(result.hasErrors());
    assertEquals(1, result.count(Level.WARN));
  }

  @Test
  void parseErrorsCanBeTurnedOff() {
    Fx.write(dir, "A.java", "class A { void f( }\n");
    LintResult result = lint(Fx.registry(Fx.text("todo", "TODO")), "rules:\n  jlint/parse-error: off\n",
        Fx.request(dir).build());
    assertTrue(result.findings().isEmpty());
  }

  @Test
  void unreadableFilesGiveAParseError() {
    LintResult result = lint(Fx.registry(), "", Fx.request(dir).file(dir.resolve("Missing.java")).build());
    assertEquals(1, result.findings().size());
    assertTrue(result.findings().getFirst().message().startsWith("Cannot read the file"));
  }

  @Test
  void crashesAreIsolated() {
    Fx.write(dir, "A.java", "class A { int x; } // TODO\n");
    Rule inStart = Fx.rule(Fx.meta("crash-start", Tier.SYNTAX, Level.WARN), ctx -> {
      throw new IllegalStateException("boom in start");
    });
    Rule inEnter = Fx.onKinds("crash-enter", Set.of(Tree.Kind.CLASS), (ctx, path) -> {
      throw new IllegalStateException("boom in enter");
    });
    Rule inFinish = Fx.rule(Fx.meta("crash-finish", Tier.SYNTAX, Level.WARN), ctx -> new FileCheck() {
      @Override
      public void finish() {
        throw new IllegalStateException();
      }
    });
    Rule inLeave = Fx.rule(Fx.meta("crash-leave", Tier.SYNTAX, Level.WARN), ctx -> new FileCheck() {
      @Override
      public Set<Tree.Kind> kinds() {
        return Set.of(Tree.Kind.CLASS);
      }

      @Override
      public void leave(TreePath path) {
        ctx.report("bad", 5, 1);
      }
    });
    Rule inKinds = Fx.rule(Fx.meta("crash-kinds", Tier.SYNTAX, Level.WARN), ctx -> new FileCheck() {
      @Override
      public Set<Tree.Kind> kinds() {
        throw new IllegalStateException("boom in kinds");
      }
    });
    AtomicInteger afterCrash = new AtomicInteger();
    Rule healthy = Fx.onKinds("healthy", Set.of(Tree.Kind.VARIABLE), (ctx, path) -> afterCrash.incrementAndGet());
    LintResult result = lint(Fx.registry(inStart, inEnter, inFinish, inLeave, inKinds, healthy, Fx.text("todo", "TODO")),
        "", Fx.request(dir).build());
    List<String> messages = result.findings().stream().map(Finding::message).toList();
    assertTrue(messages.contains("Rule 'crash-start' crashed: boom in start"));
    assertTrue(messages.contains("Rule 'crash-enter' crashed: boom in enter"));
    assertTrue(messages.contains("Rule 'crash-finish' crashed: IllegalStateException"));
    assertTrue(messages.stream().anyMatch(m -> m.startsWith("Rule 'crash-leave' crashed: Range [5, 1)")));
    assertTrue(messages.contains("Rule 'crash-kinds' crashed: boom in kinds"));
    assertTrue(messages.contains("Found TODO."));
    assertEquals(1, afterCrash.get());
    assertEquals(5, result.findings().stream().filter(f -> f.ruleId().equals("jlint/rule-crash")).count());
  }

  @Test
  void crashFindingsRespectTheConfiguredLevel() {
    Fx.write(dir, "A.java", "class A {}");
    Rule bad = Fx.rule(Fx.meta("bad", Tier.SYNTAX, Level.WARN), ctx -> {
      throw new IllegalStateException("x");
    });
    LintResult result = lint(Fx.registry(bad), "rules:\n  jlint/rule-crash: warn\n", Fx.request(dir).build());
    assertEquals(Level.WARN, result.findings().getFirst().level());
    result = lint(Fx.registry(bad), "rules:\n  jlint/rule-crash: off\n", Fx.request(dir).build());
    assertTrue(result.findings().isEmpty());
  }

  @Test
  void reportingOutsideTheSourceCrashesTheRule() {
    Fx.write(dir, "A.java", "class A {}");
    Rule bad = Fx.rule(Fx.meta("bad-range", Tier.SYNTAX, Level.WARN), ctx -> new FileCheck() {
      @Override
      public void finish() {
        ctx.report("too far", 0, 999);
      }
    });
    LintResult result = lint(Fx.registry(bad), "", Fx.request(dir).build());
    assertEquals("jlint/rule-crash", result.findings().getFirst().ruleId());
  }

  @Test
  void prosePluggedInIsVisibleToRules() {
    Fx.write(dir, "A.java", "// hi\nclass A {}");
    List<Integer> sizes = new ArrayList<>();
    Rule rule = Fx.rule(Fx.meta("prose-probe", Tier.SYNTAX, Level.WARN), ctx -> {
      sizes.add(ctx.prose().size());
      return null;
    });
    Prose one = new Prose() {
      @Override
      public ProseKind kind() {
        return ProseKind.values()[0];
      }

      @Override
      public String text() {
        return "hi";
      }

      @Override
      public String tag() {
        return null;
      }

      @Override
      public int sourceStart(int index) {
        return 3 + index;
      }

      @Override
      public int sourceEnd(int index) {
        return 4 + index;
      }
    };
    RuleRegistry registry = Fx.registry(rule);
    JlintConfig config = Fx.config(registry, dir, "");
    new Linter(registry, config, (file, source, comments) -> List.of(one)).lint(Fx.request(dir).build());
    assertEquals(List.of(1), sizes);
    new Linter(registry, config).lint(Fx.request(dir).build());
    assertEquals(List.of(1, 0), sizes);
  }

  @Test
  void proseFailuresAreReportedAsCrashes() {
    Fx.write(dir, "A.java", "class A {}");
    RuleRegistry registry = Fx.registry();
    LintResult result = new Linter(registry, Fx.config(registry, dir, ""), (file, source, comments) -> {
      throw new IllegalStateException("no prose today");
    }).lint(Fx.request(dir).build());
    assertEquals("Prose extraction failed: no prose today", result.findings().getFirst().message());
  }

  @Test
  void resultsAreSameForAnyBatchSize() {
    for (int i = 0; i < 5; i++) {
      Fx.write(dir, "P" + i + ".java", "class P" + i + " {} // TODO\n");
    }
    Fx.write(dir, "Broken.java", "class {");
    RuleRegistry registry = Fx.registry(Fx.text("todo", "TODO"));
    JlintConfig config = Fx.config(registry, dir, "");
    Linter linter = new Linter(registry, config);
    LintResult big = linter.lint(Fx.request(dir).build());
    LintResult small = linter.lint(Fx.request(dir).batchSize(2).build());
    LintResult single = linter.lint(Fx.request(dir).batchSize(1).build());
    assertEquals(6, big.filesChecked());
    assertEquals(big.findings(), small.findings());
    assertEquals(big.findings(), single.findings());
    assertTrue(big.findings().size() >= 6);
  }

  @Test
  void classTreesCanBeInspectedThroughThePath() {
    Fx.write(dir, "A.java", "class Alpha {}");
    Rule rule = Fx.onKinds("names", Set.of(Tree.Kind.CLASS), (ctx, path) -> ctx.report(
        "Class " + ((ClassTree) path.getLeaf()).getSimpleName() + ".", path.getLeaf()));
    LintResult result = lint(Fx.registry(rule), "", Fx.request(dir).build());
    assertEquals("Class Alpha.", result.findings().getFirst().message());
    assertEquals(1, result.findings().getFirst().range().startColumn());
  }

  private static Rule typedRule(List<Boolean> flags) {
    return Fx.rule(Fx.meta("typed-rule", Tier.TYPED, Level.WARN), ctx -> {
      flags.add(ctx.typed());
      return new FileCheck() {
        @Override
        public Set<Tree.Kind> kinds() {
          return Set.of(Tree.Kind.VARIABLE);
        }

        @Override
        public void enter(TreePath path) {
          if (ctx.trees().orElseThrow().getElement(path) != null) {
            ctx.report("Resolved s.", path.getLeaf());
          }
        }
      };
    });
  }
}
