/**
 * The jlint command-line interface.
 *
 * <p>The entry point is {@link Main}. It reads the command word ({@code check}, {@code fix}, {@code baseline},
 * {@code explain}, {@code rules}, {@code schema} or {@code init}), parses the options of that command, loads the
 * configuration and the rules (including third-party rule jars from {@code --rules-path}), runs the engine and writes
 * the requested reports. Run {@code jlint --help}, or {@code jlint <command> --help}, for every option.
 *
 * <pre>{@code
 * jlint check --report sarif=build/jlint.sarif src
 * jlint fix --dry-run
 * }</pre>
 */
@NullMarked
package io.github.stringdotjar.jlint.cli;

import org.jspecify.annotations.NullMarked;
