/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleProvider;
import java.util.List;
import java.util.ServiceLoader;

/**
 * Registers the grammar and spelling rules of this module with the engine.
 *
 * <p>The provider is discovered through {@link ServiceLoader}, so adding the module to the class path is
 * enough to make the rules available. The rules are {@code repeated-word}, {@code article-agreement},
 * {@code sentence-case}, {@code sentence-end}, {@code double-space} and {@code spelling}.
 */
public final class GrammarProvider implements RuleProvider {

  @Override
  public String id() {
    return "grammar";
  }

  @Override
  public List<Rule> rules() {
    return List.of(new RepeatedWordRule(), new ArticleAgreementRule(), new SentenceCaseRule(), new SentenceEndRule(),
        new DoubleSpaceRule(), new SpellingRule());
  }
}
