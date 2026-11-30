/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.api;

import java.util.regex.Pattern;

/** Validation of the kebab-case names used for rule identifiers and option names. */
final class Identifiers {

  static final Pattern KEBAB = Pattern.compile("[a-z][a-z0-9]*(?:-[a-z0-9]+)*");
  static final Pattern RULE_ID =
      Pattern.compile("(?:[a-z][a-z0-9]*(?:-[a-z0-9]+)*/)?[a-z][a-z0-9]*(?:-[a-z0-9]+)*");

  private Identifiers() {}

  static boolean isKebab(String text) {
    return KEBAB.matcher(text).matches();
  }

  static boolean isRuleId(String text) {
    return RULE_ID.matcher(text).matches();
  }
}
