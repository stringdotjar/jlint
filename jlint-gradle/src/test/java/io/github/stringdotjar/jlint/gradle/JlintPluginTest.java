/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.gradle.api.Project;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;

class JlintPluginTest {

  @Test
  void appliesById() {
    Project project = ProjectBuilder.builder().build();
    project.getPluginManager().apply("io.github.stringdotjar.jlint");
    assertTrue(project.getPlugins().hasPlugin(JlintPlugin.class));
  }
}
