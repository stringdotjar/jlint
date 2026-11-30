/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import java.io.File;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ValueSource;
import org.gradle.api.provider.ValueSourceParameters;

/**
 * A Gradle value source that scans the configuration file with {@link ConfigScanner}.
 *
 * <p>Using a value source instead of reading the file directly lets Gradle's configuration cache notice when the
 * result changes, so a stored build never uses a stale list of files.
 */
public abstract class ConfigScan implements ValueSource<ConfigInfo, ConfigScan.Parameters> {

  /** Creates the value source; Gradle calls this. */
  public ConfigScan() {}

  @Override
  public ConfigInfo obtain() {
    File file = getParameters().getConfigFile().getAsFile().getOrNull();
    if (file == null || !file.isFile()) {
      return ConfigInfo.NONE;
    }
    return ConfigScanner.scan(file.toPath());
  }

  /** The parameters of {@link ConfigScan}. */
  public interface Parameters extends ValueSourceParameters {

    /**
     * Returns the configuration file to scan.
     *
     * @return the file, which may be missing
     */
    RegularFileProperty getConfigFile();
  }
}
