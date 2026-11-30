/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import org.gradle.api.Plugin;
import org.gradle.api.Project;

/**
 * The {@code io.github.stringdotjar.jlint} Gradle plugin.
 *
 * <p>The plugin is a placeholder for now: applying it succeeds but adds no tasks or extensions yet.
 */
public final class JlintPlugin implements Plugin<Project> {

  /** Creates the plugin; Gradle calls this when the plugin is applied. */
  public JlintPlugin() {}

  /**
   * Applies the plugin to a project.
   *
   * @param project the project the plugin is applied to
   */
  @Override
  public void apply(Project project) {}
}
