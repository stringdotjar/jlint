/**
 * Rules about how a Java file is organized: member and field order, imports, and the file header.
 *
 * <p>Every rule here works on the syntax tree and the raw source text only, so none of them needs the project to
 * compile. They are registered through {@link io.github.stringdotjar.jlint.rules.structure.StructureRuleProvider}.
 */
@NullMarked
package io.github.stringdotjar.jlint.rules.structure;

import org.jspecify.annotations.NullMarked;
