/**
 * Built-in rules about documentation comments, comments and the prose inside them.
 *
 * <p>Every rule works the same for classic Javadoc comments and for {@code ///} Markdown comments, because the rules
 * read comments through {@link DocComment}. The rules are registered by {@link DocRuleProvider}.
 */
@NullMarked
package io.github.stringdotjar.jlint.rules.docs;

import io.github.stringdotjar.jlint.doc.DocComment;
import org.jspecify.annotations.NullMarked;
