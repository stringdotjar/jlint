/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.RuleMeta;
import java.util.List;
import java.util.Set;

/**
 * Describes the findings the engine itself produces.
 *
 * <p>These rule ids are reserved: no other rule may use them. They exist so reporters, the generated documentation
 * and the configuration can treat engine findings like any other finding, including turning them off with
 * {@code rules: { "jlint/suppression": off }}. {@link EngineRuleProvider} exposes them through a registry.
 */
public final class EngineRules {

  /** The id of findings about files that javac could not parse. */
  public static final String PARSE_ERROR = "jlint/parse-error";

  /** The id of findings about rules that threw an exception. */
  public static final String RULE_CRASH = "jlint/rule-crash";

  /** The id of findings about malformed or unknown suppression comments. */
  public static final String SUPPRESSION = "jlint/suppression";

  /** The id of findings about suppressions that did not suppress anything. */
  public static final String UNUSED_SUPPRESSION = "jlint/unused-suppression";

  /** The id of findings about compile errors that typed analysis ran into. */
  public static final String TYPED_ERRORS = "jlint/typed-errors";

  /** The ids of every engine rule. */
  public static final Set<String> IDS =
      Set.of(PARSE_ERROR, RULE_CRASH, SUPPRESSION, UNUSED_SUPPRESSION, TYPED_ERRORS);

  /** The metadata of {@link #PARSE_ERROR}. */
  public static final RuleMeta PARSE_ERROR_META = RuleMeta.builder(PARSE_ERROR)
      .category(Category.CORRECTNESS)
      .level(Level.ERROR)
      .summary("A file must be valid Java so it can be checked.")
      .description("""
          The compiler front end could not parse the file. The other rules are skipped for this file, because a
          broken syntax tree would give misleading results.
          """)
      .example(CodeExample.bad("class A { void f( }", "The parameter list is never closed."))
      .build();

  /** The metadata of {@link #RULE_CRASH}. */
  public static final RuleMeta RULE_CRASH_META = RuleMeta.builder(RULE_CRASH)
      .category(Category.CORRECTNESS)
      .level(Level.ERROR)
      .summary("A rule must not fail while checking a file.")
      .description("""
          A rule threw an exception. The run continues and the other rules still see the file, but the crashed rule
          reports nothing more for it. This points to a bug in the rule, not in the checked code.
          """)
      .build();

  /** The metadata of {@link #SUPPRESSION}. */
  public static final RuleMeta SUPPRESSION_META = RuleMeta.builder(SUPPRESSION)
      .category(Category.STYLE)
      .level(Level.WARN)
      .summary("A suppression must name known rules and give a reason.")
      .description("""
          A jlint:ignore comment must list at least one known rule id and explain itself after two hyphens. A
          comment without a rule id, with an unknown rule id, or without a reason is reported, and so is an unknown
          rule id after the jlint: prefix in a SuppressWarnings annotation. A suppression without a reason still
          suppresses its findings.
          """)
      .example(CodeExample.bad("// jlint:ignore need-braces", "The reason is missing."))
      .example(CodeExample.good("// jlint:ignore need-braces -- the guard reads better on one line"))
      .build();

  /** The metadata of {@link #UNUSED_SUPPRESSION}. */
  public static final RuleMeta UNUSED_SUPPRESSION_META = RuleMeta.builder(UNUSED_SUPPRESSION)
      .category(Category.STYLE)
      .level(Level.WARN)
      .summary("A suppression must suppress something.")
      .description("""
          A suppression comment or SuppressWarnings annotation did not match any finding. Remove it so it cannot hide
          a future problem by accident. A suppression of a rule that did not run on the file, for example because
          it is turned off there, is never reported.
          """)
      .example(CodeExample.bad("""
          class A {
            // jlint:ignore upper-ell -- old literal
            long n = 0L;
          }
          """, "The literal already uses an uppercase L, so the suppression hides nothing."))
      .example(CodeExample.good("""
          class A {
            long n = 0L;
          }
          """))
      .build();

  /** The metadata of {@link #TYPED_ERRORS}. */
  public static final RuleMeta TYPED_ERRORS_META = RuleMeta.builder(TYPED_ERRORS)
      .category(Category.CORRECTNESS)
      .level(Level.INFO)
      .summary("Typed analysis must be able to resolve every symbol.")
      .description("""
          The compiler reported an error, such as an unresolved symbol, while attributing the sources for typed
          rules. The run continues, but typed rules may miss problems around the reported location. This usually
          means a dependency is missing from the class path given to typed analysis. The error locations are also
          summarized in one note per run. Typed analysis must be enabled for this to be reported.
          """)
      .example(CodeExample.bad("class A { Missing field; }", "The type Missing is not on the class path."))
      .build();

  /** The metadata of every engine rule, in id order. */
  public static final List<RuleMeta> METAS = List.of(PARSE_ERROR_META, RULE_CRASH_META, SUPPRESSION_META,
      UNUSED_SUPPRESSION_META, TYPED_ERRORS_META);

  private EngineRules() {}

  /**
   * Returns the default level of an engine rule.
   *
   * @param id one of {@link #IDS}
   * @return the level the rule has when the configuration does not mention it
   * @throws IllegalArgumentException if the id is not an engine rule
   */
  public static Level defaultLevel(String id) {
    for (RuleMeta meta : METAS) {
      if (meta.id().equals(id)) {
        return meta.defaultLevel();
      }
    }
    throw new IllegalArgumentException("Not an engine rule: " + id);
  }
}
