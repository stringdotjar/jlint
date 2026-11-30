/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Reads the version of the command from the resource that the build fills in. */
final class Version {

  private static final String UNKNOWN = "dev";

  private Version() {}

  /**
   * Returns the jlint version.
   *
   * @return the version, or {@code dev} when the resource is missing (for example when running from class files)
   */
  static String get() {
    try (InputStream in = Version.class.getResourceAsStream("/jlint-cli.properties")) {
      if (in == null) {
        return UNKNOWN;
      }
      Properties properties = new Properties();
      properties.load(in);
      String version = properties.getProperty("version", UNKNOWN).strip();
      return version.isEmpty() || version.startsWith("$") ? UNKNOWN : version;
    } catch (IOException e) {
      return UNKNOWN;
    }
  }
}
