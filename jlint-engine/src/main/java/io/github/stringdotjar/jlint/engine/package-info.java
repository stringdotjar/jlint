/**
 * Parses Java sources and runs the configured rules over them.
 *
 * <p>The engine owns the javac front end, builds the per-file rule context (syntax tree, comments, prose model and
 * options), walks each tree once while dispatching nodes to the interested rules, and collects the findings.
 */
@NullMarked
package io.github.stringdotjar.jlint.engine;

import org.jspecify.annotations.NullMarked;
