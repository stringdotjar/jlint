/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import io.github.stringdotjar.jlint.api.CommentScanner;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.LineIndex;
import io.github.stringdotjar.jlint.api.LintSettings;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.SourceComment;
import io.github.stringdotjar.jlint.api.SourceRange;
import io.github.stringdotjar.jlint.api.TextEdit;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import org.jspecify.annotations.Nullable;

/** Runs a rule over a source text with a minimal fake context, for tests. */
final class Lint {

  private Lint() {}

  static List<Finding> run(Rule rule, String source) {
    return run(rule, source, Map.of(), LintSettings.DEFAULTS);
  }

  static List<Finding> run(Rule rule, String source, Map<String, ?> options) {
    return run(rule, source, options, LintSettings.DEFAULTS);
  }

  static List<Finding> run(Rule rule, String source, Map<String, ?> options, LintSettings settings) {
    Context context = new Context(rule.meta(), source, options, settings, TestProse.of(source));
    FileCheck check = rule.start(context);
    if (check != null) {
      check.finish();
    }
    return context.findings;
  }

  static List<Finding> runWithProse(Rule rule, String source, List<Prose> prose) {
    Context context = new Context(rule.meta(), source, Map.of(), LintSettings.DEFAULTS, prose);
    rule.start(context);
    return context.findings;
  }

  static String apply(String source, List<Finding> findings) {
    List<TextEdit> edits = new ArrayList<>();
    for (Finding finding : findings) {
      Fix fix = finding.fix();
      if (fix != null) {
        edits.addAll(fix.edits());
      }
    }
    return edits.isEmpty() ? source : new Fix("all", edits).apply(source);
  }

  static String wrap(String code) {
    return "class Example {\n" + code + "}\n";
  }

  static String text(String source, Finding finding) {
    return source.substring(finding.range().start(), finding.range().end());
  }

  private static final class Context implements RuleContext {

    private final RuleMeta meta;
    private final String source;
    private final RuleOptions options;
    private final LintSettings settings;
    private final List<Prose> prose;
    private final LineIndex lines;
    private final CompilationUnitTree unit;
    private final SourcePositions positions;
    private final DocTrees trees;
    private final List<Finding> findings = new ArrayList<>();

    Context(RuleMeta meta, String source, Map<String, ?> options, LintSettings settings, List<Prose> prose) {
      this.meta = meta;
      this.source = source;
      this.options = RuleOptions.of(meta, options);
      this.settings = settings;
      this.prose = prose;
      this.lines = LineIndex.of(source);
      JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
      JavaFileObject file = new SimpleJavaFileObject(URI.create("string:///A.java"), JavaFileObject.Kind.SOURCE) {
        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
          return source;
        }
      };
      JavacTask task = (JavacTask) compiler.getTask(null, null, diagnostic -> {}, null, null, List.of(file));
      try {
        this.unit = task.parse().iterator().next();
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
      this.trees = DocTrees.instance(task);
      this.positions = trees.getSourcePositions();
    }

    @Override
    public RuleMeta meta() {
      return meta;
    }

    @Override
    public Path file() {
      return Path.of("A.java");
    }

    @Override
    public String source() {
      return source;
    }

    @Override
    public LineIndex lines() {
      return lines;
    }

    @Override
    public CompilationUnitTree compilationUnit() {
      return unit;
    }

    @Override
    public SourcePositions positions() {
      return positions;
    }

    @Override
    public Optional<DocTrees> trees() {
      return Optional.of(trees);
    }

    @Override
    public boolean typed() {
      return false;
    }

    @Override
    public List<SourceComment> comments() {
      return CommentScanner.scan(source);
    }

    @Override
    public List<Prose> prose() {
      return prose;
    }

    @Override
    public RuleOptions options() {
      return options;
    }

    @Override
    public Level level() {
      return Level.WARN;
    }

    @Override
    public LintSettings settings() {
      return settings;
    }

    @Override
    public void report(String message, int start, int end, @Nullable Fix fix) {
      findings.add(new Finding(meta.id(), level(), message, file(), SourceRange.of(lines, start, end), fix));
    }
  }
}
