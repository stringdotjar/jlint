/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.doc;

/** Signals that a comment uses a construct the converter refuses to translate. */
final class NotConvertible extends RuntimeException {

  private static final long serialVersionUID = 1L;

  NotConvertible(String reason) {
    super(reason, null, false, false);
  }
}
