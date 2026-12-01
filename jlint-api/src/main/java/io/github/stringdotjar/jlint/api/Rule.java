/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A single lint check.
 *
 * <p>A rule is a stateless factory: the engine creates one instance per run, asks for its {@link #meta()} once, and
 * calls {@link #start(RuleContext)} once for every file the rule is enabled on. Any state that belongs to one file,
 * such as a counter or a stack of enclosing classes, lives in the {@link FileCheck} that {@code start} returns. This
 * split is what lets the engine check several files on different threads with the same rule instance. Think of the
 * rule as a recipe and each file check as one cook following it in their own kitchen.
 *
 * <p>There are three ways to inspect a file, and a rule can mix them freely:
 *
 * <ul>
 *   <li>Tree hooks: return a {@link FileCheck} whose {@link FileCheck#kinds()} lists the tree node kinds of interest.
 *       The engine walks each syntax tree once for all rules and calls {@link FileCheck#enter} and
 *       {@link FileCheck#leave} for matching nodes. This is the cheapest option and should be the default.
 *   <li>Whole-file work: read {@link RuleContext#source()}, {@link RuleContext#comments()} or
 *       {@link RuleContext#prose()} directly in {@code start} or in {@link FileCheck#finish()}. Text, comment and
 *       grammar rules work this way.
 *   <li>Custom traversal: run your own {@code TreePathScanner} over {@link RuleContext#compilationUnit()}. Use this
 *       only when the shared walk cannot express the check, because it costs an extra pass over the tree.
 * </ul>
 *
 * <p>Example:
 *
 * <pre>{@code
 * public final class NoEmptyBlocks implements Rule {
 *   private static final RuleMeta META = RuleMeta.builder("no-empty-blocks")
 *       .category(Category.CORRECTNESS)
 *       .summary("Blocks must not be empty.")
 *       .build();
 *
 *   public RuleMeta meta() {
 *     return META;
 *   }
 *
 *   public FileCheck start(RuleContext context) {
 *     return new FileCheck() {
 *       public Set<Tree.Kind> kinds() {
 *         return EnumSet.of(Tree.Kind.BLOCK);
 *       }
 *
 *       public void enter(TreePath path) {
 *         if (((BlockTree) path.getLeaf()).getStatements().isEmpty()) {
 *           context.report("Empty block.", path.getLeaf());
 *         }
 *       }
 *     };
 *   }
 * }
 * }</pre>
 *
 * <p>Implementations must be thread-safe, which a stateless rule is automatically. A rule must not throw from
 * {@code start} or from its file check to signal a finding; exceptions are treated as bugs in the rule and are
 * reported by the engine as a {@code jlint/rule-crash} finding for that file, after which the rule reports nothing
 * more there.
 */
public interface Rule {

  /**
   * Returns the metadata of this rule.
   *
   * <p>The engine reads this once, so the method must always return equal metadata. Keeping it in a
   * {@code static final} field is the usual approach.
   *
   * @return the metadata
   */
  RuleMeta meta();

  /**
   * Checks the option values of this rule when the configuration is loaded.
   *
   * <p>Option types and enum values are already checked against {@link RuleMeta#options()}. Override this method for
   * rules whose options need more, such as a list that may only contain known keys, a regular expression that must
   * compile or a glob that must be valid. The configuration loader calls it for every configured rule, in the top
   * level and in overrides, and shows each problem at the position of its option in the YAML file. A rule should
   * still cope with bad values in {@link #start(RuleContext)}, because tools can run rules without a loader.
   *
   * <p>The default implementation accepts everything. Example:
   *
   * <pre>{@code
   * public List<OptionProblem> validate(RuleOptions options) {
   *   return OptionProblem.collect(() -> parse(options));
   * }
   * }</pre>
   *
   * @param options the options as configured, with defaults for options that were not set
   * @return the problems found, or an empty list if the values are acceptable
   */
  default List<OptionProblem> validate(RuleOptions options) {
    return List.of();
  }

  /**
   * Starts checking one file.
   *
   * <p>The engine only calls this for files where the rule is enabled, and only gives {@link Tier#TYPED} rules files
   * that were attributed (see {@link RuleContext#typed()}). The context stays valid until the returned check's
   * {@link FileCheck#finish()} has run and must not be kept afterwards.
   *
   * @param context everything the rule may read about the file, and the way to report findings
   * @return the per-file check, or {@code null} if the rule has nothing more to do for this file, for example
   *     because it already did all of its work inside this method
   */
  @Nullable FileCheck start(RuleContext context);
}
