/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import java.util.Locale;

/** How visible a declaration is, from the least to the most visible. */
enum Access {
  PRIVATE,
  PACKAGE,
  PROTECTED,
  PUBLIC;

  static Access parse(String text) {
    return valueOf(text.toUpperCase(Locale.ROOT));
  }

  String word() {
    return name().toLowerCase(Locale.ROOT);
  }
}
