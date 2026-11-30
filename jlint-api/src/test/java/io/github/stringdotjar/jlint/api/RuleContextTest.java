/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class RuleContextTest {

  @Test
  void elementAndTypeUtilitiesAreEmptyByDefault() throws IOException {
    TestContext context = TestContext.parse("class A {}", SampleProvider.LITERALS);
    assertTrue(context.elements().isEmpty());
    assertTrue(context.types().isEmpty());
  }

  @Test
  void defaultReportMethodsUseTreePositions() throws IOException {
    String source = "class A { String s = \"hi\"; }";
    TestContext context = TestContext.parse(source, SampleProvider.LITERALS);
    FileCheck check = new SampleProvider.LiteralRule().start(context);
    walk(context, check);
    assertEquals(1, context.findings.size());
    Finding finding = context.findings.getFirst();
    assertEquals("\"hi\"", source.substring(finding.range().start(), finding.range().end()));
    assertEquals(22, finding.range().startColumn());
    assertNull(finding.fix());
    assertTrue(context.trees().isPresent());
  }

  @Test
  void reportOverloadsDelegate() throws IOException {
    TestContext context = TestContext.parse("class A {}", SampleProvider.NOTHING);
    context.report("Range.", 0, 5);
    Fix fix = Fix.of("Remove.", TextEdit.delete(0, 5));
    context.report("Tree.", context.compilationUnit().getTypeDecls().getFirst(), fix);
    assertEquals(2, context.findings.size());
    assertEquals(10, context.findings.get(1).range().end());
    assertEquals(fix, context.findings.get(1).fix());
  }

  @Test
  void missingPositionsAreRejected() throws IOException {
    TestContext context = TestContext.parse("class A {}", SampleProvider.NOTHING);
    Tree synthetic = context.compilationUnit().getTypeDecls().getFirst();
    TestContext broken = new TestContext(context.source, context.unit, new SourcePositions() {
      @Override
      public long getStartPosition(CompilationUnitTree file, Tree tree) {
        return -1;
      }

      @Override
      public long getEndPosition(CompilationUnitTree file, Tree tree) {
        return -1;
      }
    }, context.docTrees, SampleProvider.NOTHING);
    assertThrows(IllegalArgumentException.class, () -> broken.startOf(synthetic));
    assertThrows(IllegalArgumentException.class, () -> broken.endOf(synthetic));
  }

  @Test
  void ruleReturningNullHasNothingToDo() throws IOException {
    TestContext context = TestContext.parse("class A {}", SampleProvider.NOTHING);
    assertNull(new SampleProvider.NothingRule().start(context));
  }

  @Test
  void fileCheckDefaultsAreEmpty() {
    FileCheck check = new FileCheck() {};
    assertTrue(check.kinds().isEmpty());
    check.enter(null);
    check.leave(null);
    check.finish();
  }

  private static void walk(TestContext context, @Nullable FileCheck check) {
    if (check == null) {
      return;
    }
    new TreePathScanner<Void, Void>() {
      @Override
      public Void scan(@Nullable Tree tree, Void unused) {
        if (tree == null) {
          return null;
        }
        TreePath path = new TreePath(getCurrentPath(), tree);
        boolean wanted = check.kinds().contains(tree.getKind());
        if (wanted) {
          check.enter(path);
        }
        super.scan(tree, unused);
        if (wanted) {
          check.leave(path);
        }
        return null;
      }
    }.scan(new TreePath(context.unit), null);
    check.finish();
  }

  private static final class TestContext implements RuleContext {

    private final String source;
    private final CompilationUnitTree unit;
    private final SourcePositions positions;
    private final DocTrees docTrees;
    private final RuleMeta meta;
    private final LineIndex lines;
    private final List<Finding> findings = new ArrayList<>();

    TestContext(String source, CompilationUnitTree unit, SourcePositions positions, DocTrees docTrees,
        RuleMeta meta) {
      this.source = source;
      this.unit = unit;
      this.positions = positions;
      this.docTrees = docTrees;
      this.meta = meta;
      this.lines = LineIndex.of(source);
    }

    static TestContext parse(String source, RuleMeta meta) throws IOException {
      JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
      JavaFileObject file = new SimpleJavaFileObject(URI.create("string:///A.java"), JavaFileObject.Kind.SOURCE) {
        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
          return source;
        }
      };
      JavacTask task = (JavacTask) compiler.getTask(null, null, null, null, null, List.of(file));
      CompilationUnitTree unit = task.parse().iterator().next();
      DocTrees trees = DocTrees.instance(task);
      return new TestContext(source, unit, trees.getSourcePositions(), trees, meta);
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
      return Optional.of(docTrees);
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
      return List.of();
    }

    @Override
    public RuleOptions options() {
      return RuleOptions.defaults(meta);
    }

    @Override
    public Level level() {
      return Level.WARN;
    }

    @Override
    public LintSettings settings() {
      return LintSettings.DEFAULTS;
    }

    @Override
    public void report(String message, int start, int end, @Nullable Fix fix) {
      findings.add(new Finding(meta.id(), level(), message, file(), SourceRange.of(lines, start, end), fix));
    }
  }
}
