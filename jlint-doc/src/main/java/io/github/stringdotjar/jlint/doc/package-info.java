/**
 * Parses Javadoc and ordinary comments into the prose model.
 *
 * <p>Classic and Markdown documentation comments are reduced to plain prose with code, tags and links removed, while
 * keeping an offset map back to the original source so that documentation and grammar rules can report precise
 * locations.
 *
 * <p>{@link DocComment} models one documentation comment of either style, {@link ProseExtractor} produces the prose
 * of a whole file, and {@link DocStyleConverter} rewrites a comment from one style to the other.
 */
@NullMarked
package io.github.stringdotjar.jlint.doc;

import org.jspecify.annotations.NullMarked;
