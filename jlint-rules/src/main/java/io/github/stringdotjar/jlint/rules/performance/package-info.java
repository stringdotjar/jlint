/**
 * Rules about code that is slow or wasteful at run time: allocations in hot code, iterators and reflection.
 *
 * <p>Every rule here works on the syntax tree only, so none of them needs the project to compile. They are
 * registered through {@link io.github.stringdotjar.jlint.rules.performance.PerformanceRuleProvider}.
 */
@NullMarked
package io.github.stringdotjar.jlint.rules.performance;

import org.jspecify.annotations.NullMarked;
