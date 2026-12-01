/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import java.io.Serial;

/** Signals invalid command-line usage; the command line exits with status 2 and prints the message. */
final class UsageException extends Exception {

  @Serial
  private static final long serialVersionUID = 1L;

  UsageException(String message) {
    super(message);
  }
}
