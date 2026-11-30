/**
 * Built-in rules that need symbols and types, so they only run when typed analysis is enabled.
 *
 * <p>These rules read resolved elements and types from the compiler, which makes them precise (a call is matched by
 * the method it really invokes, not by its name) but also slower than syntax rules. They are registered by
 * {@link TypedRuleProvider}.
 */
@NullMarked
package io.github.stringdotjar.jlint.rules.typed;

import org.jspecify.annotations.NullMarked;
