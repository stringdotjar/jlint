/**
 * Syntax rules about how Java code is written: modifier order, braces, naming, banned constructs and banned types.
 *
 * <p>Every rule here works on the syntax tree and the raw source text only, so none of them needs the project to
 * compile. They are registered through {@link io.github.stringdotjar.jlint.rules.code.CodeRuleProvider}.
 */
@NullMarked
package io.github.stringdotjar.jlint.rules.code;

import org.jspecify.annotations.NullMarked;
