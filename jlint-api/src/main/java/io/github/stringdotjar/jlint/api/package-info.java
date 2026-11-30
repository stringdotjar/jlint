/**
 * The public contract that every jlint rule, rule provider and tool is written against.
 *
 * <p>A rule describes itself with a {@link RuleMeta} and checks one file at a time through a {@link RuleContext},
 * which exposes the parsed syntax tree, the raw source text, its comments, the extracted documentation prose and the
 * configured options. Problems are reported as {@link Finding} values, optionally carrying a {@link Fix}. Rule sets
 * are discovered through the {@link RuleProvider} service interface.
 */
@NullMarked
package io.github.stringdotjar.jlint.api;

import org.jspecify.annotations.NullMarked;
