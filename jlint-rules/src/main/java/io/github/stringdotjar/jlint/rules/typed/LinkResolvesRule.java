/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.typed;

import com.sun.source.doctree.DocCommentTree;
import com.sun.source.doctree.ReferenceTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.DocSourcePositions;
import com.sun.source.util.DocTreePath;
import com.sun.source.util.DocTreePathScanner;
import com.sun.source.util.DocTrees;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Checks that every reference in a documentation comment points to something that exists.
 *
 * <p>Think of it as clicking every link of the generated documentation before you publish it. The rule asks the
 * compiler to look up each reference in the scope of the documented declaration, so imports, nested types and
 * members that are only visible from there all resolve as the documentation tool would resolve them.
 *
 * <p>The references checked are {@code {@link}} and {@code {@linkplain}} tags, {@code @see} tags, the exception
 * names of {@code @throws} and {@code @exception} tags, and the reference links of Markdown comments such as
 * {@code [List]} or {@code [java.util.Map#size()]}. Markdown text in brackets that is not a reference (such as
 * {@code array[0]} or a link with a URL) is left alone, because the compiler does not treat it as a reference
 * either. A reference to a type from a dependency that is missing from the class path of typed analysis cannot be
 * resolved and is reported too, so fix the class path first when many findings appear.
 */
public final class LinkResolvesRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "link-resolves";

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.DOCS)
      .tier(Tier.TYPED)
      .level(Level.WARN)
      .summary("Documentation links must point to something that exists.")
      .description("""
          Reports every reference of a documentation comment that the compiler cannot resolve in the scope of the \
          documented declaration: link and linkplain tags, see tags, the exception names of throws tags and \
          Markdown reference links. The finding names the unresolved target text. A reference to a type from a \
          dependency that is missing from the class path of typed analysis is reported as well. This rule is typed, \
          so it only runs when typed analysis is enabled.""")
      .example(CodeExample.good("""
          import java.util.List;

          /** Wraps a {@link List} of names. */
          class Names {

            /**
             * Returns the first name.
             *
             * @throws IllegalStateException if there is none
             * @see #count()
             */
            String first() {
              throw new IllegalStateException();
            }

            int count() {
              return 0;
            }
          }
          """))
      .example(CodeExample.bad("""
          /** Wraps a {@link Missing} list of names. */
          class Names {}
          """, "The type Missing does not exist."))
      .example(CodeExample.bad("""
          class Names {

            /// Returns the size of the [java.util.List#length()] list.
            int count() {
              return 0;
            }
          }
          """, "A Markdown reference to a method that does not exist."))
      .build();

  /** Creates the rule. */
  public LinkResolvesRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext ctx) {
    return ctx.typed() && ctx.trees().isPresent() ? new Check(ctx, ctx.trees().get()) : null;
  }

  private static final class Check implements FileCheck {

    private static final Set<Tree.Kind> KINDS = Set.of(Tree.Kind.PACKAGE, Tree.Kind.CLASS,
        Tree.Kind.INTERFACE, Tree.Kind.ENUM, Tree.Kind.ANNOTATION_TYPE, Tree.Kind.RECORD, Tree.Kind.METHOD,
        Tree.Kind.VARIABLE);

    private final RuleContext ctx;
    private final DocTrees trees;

    Check(RuleContext ctx, DocTrees trees) {
      this.ctx = ctx;
      this.trees = trees;
    }

    @Override
    public Set<Tree.Kind> kinds() {
      return KINDS;
    }

    @Override
    public void enter(TreePath path) {
      DocCommentTree comment = trees.getDocCommentTree(path);
      if (comment == null) {
        return;
      }
      CompilationUnitTree unit = ctx.compilationUnit();
      DocSourcePositions positions = trees.getSourcePositions();
      new DocTreePathScanner<@Nullable Void, @Nullable Void>() {
        @Override
        public @Nullable Void visitReference(ReferenceTree reference, @Nullable Void unused) {
          if (trees.getElement(getCurrentPath()) == null) {
            long start = positions.getStartPosition(unit, comment, reference);
            long end = positions.getEndPosition(unit, comment, reference);
            String message = "The documentation link target '" + reference.getSignature() + "' does not resolve.";
            if (start >= 0 && end >= start && end <= ctx.source().length()) {
              ctx.report(message, (int) start, (int) end);
            } else if (path.getLeaf() != unit) {
              ctx.report(message, path.getLeaf());
            }
          }
          return null;
        }
      }.scan(new DocTreePath(path, comment), null);
    }
  }
}
