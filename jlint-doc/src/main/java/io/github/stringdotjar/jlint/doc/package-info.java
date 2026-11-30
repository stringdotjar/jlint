/**
 * Parses Javadoc and ordinary comments into the prose model.
 *
 * <p>Classic and Markdown documentation comments are reduced to plain prose with code, tags and links removed, while
 * keeping an offset map back to the original source so that documentation and grammar rules can report precise
 * locations.
 */
@NullMarked
package io.github.stringdotjar.jlint.doc;

import org.jspecify.annotations.NullMarked;
