/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import java.io.PrintStream;

/**
 * The entry point of the {@code jlint} command.
 *
 * <p>The command is not implemented yet: every invocation prints the usage text and exits with status {@code 2},
 * the conventional status for a usage error. The logic lives in {@link #run(String[], PrintStream, PrintStream)} so
 * that it can be tested without exiting the JVM.
 */
public final class Main {

  /** The exit status for a run without errors. */
  public static final int EXIT_OK = 0;

  /** The exit status for a run that found problems at or above the failure level. */
  public static final int EXIT_FINDINGS = 1;

  /** The exit status for invalid arguments, an invalid configuration or another usage error. */
  public static final int EXIT_USAGE = 2;

  /** The usage text printed for invalid invocations. */
  public static final String USAGE = """
      Usage: jlint [options] <path>...

      Lints the Java source files under each path.

      This command is not implemented yet.
      """;

  private Main() {}

  /**
   * Runs the command and exits the JVM with its status.
   *
   * @param args the command-line arguments
   */
  public static void main(String[] args) {
    System.exit(run(args, System.out, System.err));
  }

  /**
   * Runs the command without exiting the JVM.
   *
   * @param args the command-line arguments
   * @param out where normal output goes
   * @param err where usage text and errors go
   * @return the exit status
   */
  public static int run(String[] args, PrintStream out, PrintStream err) {
    err.print(USAGE);
    err.flush();
    return EXIT_USAGE;
  }
}
