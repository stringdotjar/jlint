/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jspecify.annotations.Nullable;

/**
 * Everything a command needs from its surroundings: the output streams, the working directory and its arguments.
 *
 * @param out where normal output goes
 * @param err where notes, status lines and errors go
 * @param cwd the working directory that relative paths of the global options are resolved against
 * @param args the parsed arguments of the command
 */
record Env(PrintStream out, PrintStream err, Path cwd, Args args) {

  /**
   * Returns the base directory: {@code --base-dir}, or the working directory.
   *
   * @return the absolute, normalized directory
   * @throws UsageException if it is not an existing directory
   */
  Path baseDir() throws UsageException {
    @Nullable String given = args.value("base-dir");
    Path dir = (given == null ? cwd : cwd.resolve(given)).toAbsolutePath().normalize();
    if (!Files.isDirectory(dir)) {
      throw new UsageException("The base directory " + dir + " does not exist.");
    }
    return dir;
  }

  /**
   * Resolves a path against the base directory.
   *
   * @param path an absolute or relative path
   * @return the absolute, normalized path
   * @throws UsageException if the base directory is invalid
   */
  Path resolve(String path) throws UsageException {
    return baseDir().resolve(path).toAbsolutePath().normalize();
  }

  /**
   * Tells whether {@code --quiet} was given.
   *
   * @return {@code true} to suppress notes and status lines
   */
  boolean quiet() {
    return args.has("quiet");
  }

  /**
   * Prints a status line to the error stream unless {@code --quiet} was given.
   *
   * @param message the text without the {@code jlint:} prefix
   */
  void status(String message) {
    if (!quiet()) {
      err.println("jlint: " + message);
    }
  }
}
