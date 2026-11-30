/**
 * Loads, validates and merges {@code jlint.yml} configuration files.
 *
 * <p>The entry point is {@link ConfigLoader}, which reads a YAML 1.2
 * document, checks it against the metadata of every registered rule and resolves presets, extended files and
 * path overrides into an immutable {@link JlintConfig}.
 */
@NullMarked
package io.github.stringdotjar.jlint.config;

import org.jspecify.annotations.NullMarked;
