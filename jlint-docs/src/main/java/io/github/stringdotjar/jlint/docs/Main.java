/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.docs;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * The command-line entry point of the documentation generator, run by the {@code generateDocs} and
 * {@code checkDocs} Gradle tasks.
 *
 * <p>It understands two commands:
 *
 * <ul>
 *   <li>{@code generate <docs-dir>} writes every page into the documentation directory.
 *   <li>{@code check <docs-dir> <scratch-dir> [<stamp-file>]} writes a fresh copy of every page into the scratch
 *       directory (emptied first, so the two can be compared with any diff tool) and fails when the documentation
 *       directory differs from it. On success it writes the stamp file, if one is given, so that Gradle can tell
 *       when the check is up to date.
 * </ul>
 *
 * <p>The exit status is 0 on success, 1 when the documentation is stale and 2 for bad usage.
 */
public final class Main {

  /** The exit status of a successful run. */
  public static final int EXIT_OK = 0;

  /** The exit status when the committed documentation is out of date. */
  public static final int EXIT_STALE = 1;

  /** The exit status for unknown commands or missing arguments. */
  public static final int EXIT_USAGE = 2;

  private static final String USAGE =
      "Usage: generate <docs-dir> | check <docs-dir> <scratch-dir> [<stamp-file>]";

  private Main() {}

  /**
   * Runs the generator and exits with its status.
   *
   * @param args the command and its arguments
   * @throws IOException if a page cannot be read or written
   */
  public static void main(String[] args) throws IOException {
    int status = run(args, System.out, System.err);
    if (status != EXIT_OK) {
      System.exit(status);
    }
  }

  /**
   * Runs one command.
   *
   * @param args the command and its arguments
   * @param out where progress messages go
   * @param err where problems go
   * @return the exit status: {@link #EXIT_OK}, {@link #EXIT_STALE} or {@link #EXIT_USAGE}
   * @throws IOException if a page cannot be read or written
   */
  public static int run(String[] args, PrintStream out, PrintStream err) throws IOException {
    if (args.length == 2 && args[0].equals("generate")) {
      DocsGenerator generator = DocsGenerator.load(Main.class.getClassLoader());
      generator.write(Path.of(args[1]));
      out.println("Wrote the documentation to " + Path.of(args[1]).toAbsolutePath().normalize() + ".");
      return EXIT_OK;
    }
    if ((args.length == 3 || args.length == 4) && args[0].equals("check")) {
      DocsGenerator generator = DocsGenerator.load(Main.class.getClassLoader());
      Path scratch = Path.of(args[2]);
      clear(scratch);
      generator.write(scratch);
      List<String> stale = generator.stale(Path.of(args[1]));
      if (!stale.isEmpty()) {
        err.println("The generated documentation in " + args[1] + " is out of date:");
        for (String file : stale) {
          err.println("  " + file);
        }
        err.println("Run ./gradlew generateDocs to update it, then commit the changes. The fresh pages are in "
            + scratch.toAbsolutePath().normalize() + ".");
        return EXIT_STALE;
      }
      if (args.length == 4) {
        Path stamp = Path.of(args[3]);
        if (stamp.getParent() != null) {
          Files.createDirectories(stamp.getParent());
        }
        Files.writeString(stamp, "The documentation is current.\n", StandardCharsets.UTF_8);
      }
      out.println("The documentation in " + args[1] + " is current.");
      return EXIT_OK;
    }
    err.println(USAGE);
    return EXIT_USAGE;
  }

  private static void clear(Path directory) throws IOException {
    if (!Files.exists(directory)) {
      return;
    }
    try (Stream<Path> walk = Files.walk(directory)) {
      for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(path);
      }
    }
  }
}
