/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import java.io.Serializable;
import java.util.List;

/**
 * What the plugin needs to know about a configuration file without loading it with the linter.
 *
 * @param files the absolute paths of every file the configuration reads: the main file, the files it
 *     {@code extends}, and the baseline it names; some may not exist
 * @param languageTool whether {@code grammar.languagetool.enabled} is {@code true} after merging
 * @param baseline the absolute path of the baseline the configuration names, or an empty string
 */
public record ConfigInfo(List<String> files, boolean languageTool, String baseline) implements Serializable {

  /** The value for a project without a configuration file. */
  public static final ConfigInfo NONE = new ConfigInfo(List.of(), false, "");

  private static final long serialVersionUID = 1L;
}
