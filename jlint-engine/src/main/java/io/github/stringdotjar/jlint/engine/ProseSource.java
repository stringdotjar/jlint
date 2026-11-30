/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.SourceComment;
import java.nio.file.Path;
import java.util.List;

/**
 * Turns the comments of one file into cleaned prose for rules that check natural language.
 *
 * <p>The engine does not know how to read Javadoc or Markdown comments. Whoever builds a {@link Linter} plugs in the
 * module that does, which keeps the engine small and lets tests use a fake. Think of it as a translator you hire
 * once: the engine hands over the raw comments and gets plain sentences back.
 *
 * <pre>{@code
 * Linter linter = new Linter(registry, config, (file, source, comments) -> myExtractor.extract(source, comments));
 * }</pre>
 */
@FunctionalInterface
public interface ProseSource {

  /** A source that never produces prose. */
  ProseSource NONE = (file, source, comments) -> List.of();

  /**
   * Extracts the prose of one file.
   *
   * @param file the path of the file
   * @param source the complete source text
   * @param comments every comment of the file, in source order
   * @return the prose pieces in source order, possibly empty
   */
  List<Prose> extract(Path file, String source, List<SourceComment> comments);

  /**
   * Returns a text that changes whenever this source would produce different prose for the same input.
   *
   * <p>The incremental cache mixes this text into its keys, so a plugged-in extractor that is updated invalidates old
   * cache entries. The default is an empty text, which is right for sources that never change.
   *
   * @return a stable identifier of this source and its version
   */
  default String cacheKey() {
    return "";
  }
}
