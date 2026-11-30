/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleProvider;
import java.util.List;
import java.util.ServiceLoader;

/**
 * Registers the documentation and comment rules of this package with the engine.
 *
 * <p>The provider is discovered through {@link ServiceLoader}, so having the rules module on the class path
 * is enough. The rules are {@code missing-javadoc}, {@code doc-tags}, {@code tag-order}, {@code non-empty-tags},
 * {@code summary-sentence}, {@code short-links}, {@code doc-style}, {@code ascii-prose},
 * {@code no-section-comments}, {@code comment-markup}, {@code method-parens}, {@code banned-phrases} and
 * {@code spelling-locale}.
 */
public final class DocRuleProvider implements RuleProvider {

  @Override
  public String id() {
    return "docs";
  }

  @Override
  public List<Rule> rules() {
    return List.of(new MissingJavadoc(), new DocTags(), new TagOrder(), new NonEmptyTags(), new SummarySentence(),
        new ShortLinks(), new DocStyleRule(), new AsciiProse(), new NoSectionComments(), new CommentMarkup(),
        new MethodParens(), new BannedPhrases(), new SpellingLocale());
  }
}
