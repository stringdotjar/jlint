/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.stream.Collectors;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JlintPluginTest {

  @TempDir
  File dir;

  private Project project() {
    Project project = ProjectBuilder.builder().withProjectDir(dir).build();
    project.getPluginManager().apply("java");
    project.getPluginManager().apply("io.github.stringdotjar.jlint");
    return project;
  }

  private static List<String> modules(Project project) {
    Configuration configuration = project.getConfigurations().getByName("jlint");
    return configuration.getDependencies().stream().map(d -> d.getName()).collect(Collectors.toList());
  }

  @Test
  void appliesById() {
    assertTrue(project().getPlugins().hasPlugin(JlintPlugin.class));
  }

  @Test
  void createsTasksForEverySourceSet() {
    Project project = project();
    for (String name : List.of("jlintMain", "jlintTest", "jlintCheck", "jlintFixMain", "jlintFixTest", "jlintFix",
        "jlintBaselineMain", "jlintBaselineTest", "jlintBaseline")) {
      assertNotNull(project.getTasks().findByName(name), name);
    }
    assertTrue(project.getTasks().getByName("jlintMain") instanceof JlintCheck);
    assertTrue(project.getTasks().getByName("jlintFixMain") instanceof JlintFix);
    assertTrue(project.getTasks().getByName("jlintBaselineMain") instanceof JlintBaseline);
  }

  @Test
  void checkDependsOnTheAggregateWhichDependsOnEverySourceSet() {
    Project project = project();
    assertTrue(project.getTasks().getByName("check").getTaskDependencies().getDependencies(null).stream()
        .anyMatch(t -> t.getName().equals("jlintCheck")));
    List<String> names = project.getTasks().getByName("jlintCheck").getTaskDependencies().getDependencies(null)
        .stream().map(t -> t.getName()).collect(Collectors.toList());
    assertTrue(names.containsAll(List.of("jlintMain", "jlintTest")), names.toString());
  }

  @Test
  void extensionHasDocumentedDefaults() {
    Project project = project();
    JlintExtension jlint = project.getExtensions().getByType(JlintExtension.class);
    assertEquals(JlintPlugin.pluginVersion(), jlint.getToolVersion().get());
    assertFalse(jlint.getTyped().get());
    assertFalse(jlint.getIgnoreFailures().get());
    assertFalse(jlint.getMaxWarnings().isPresent());
    assertFalse(jlint.getBaseline().isPresent());
    assertEquals(10, jlint.getFixPasses().get());
    assertTrue(jlint.getCacheDir().get().getAsFile().getPath().endsWith("jlint-cache"));
    assertTrue(jlint.getReports().getConsole().getRequired().get());
    assertFalse(jlint.getReports().getJson().getRequired().get());
    assertFalse(jlint.getReports().getSarif().getRequired().get());
    assertFalse(jlint.getConfigFile().isPresent());
  }

  @Test
  void configFileDefaultsToTheProjectDirectory() throws IOException {
    Files.writeString(new File(dir, "jlint.yaml").toPath(), "extends: []\n");
    Project project = project();
    assertEquals("jlint.yaml", project.getExtensions().getByType(JlintExtension.class).getConfigFile().get()
        .getAsFile().getName());
  }

  @Test
  void rootConfigFileWinsOverTheProjectOne() throws IOException {
    Files.writeString(new File(dir, "jlint.yml").toPath(), "extends: []\n");
    File sub = new File(dir, "sub");
    Files.createDirectories(sub.toPath());
    Files.writeString(new File(sub, "jlint.yml").toPath(), "extends: []\n");
    Project root = ProjectBuilder.builder().withProjectDir(dir).build();
    Project child = ProjectBuilder.builder().withName("sub").withParent(root).withProjectDir(sub).build();
    child.getPluginManager().apply("java");
    child.getPluginManager().apply("io.github.stringdotjar.jlint");
    assertEquals(new File(dir, "jlint.yml"), child.getExtensions().getByType(JlintExtension.class).getConfigFile()
        .get().getAsFile());
  }

  @Test
  void tasksInheritExtensionValuesAndReportDefaults() {
    Project project = project();
    JlintExtension jlint = project.getExtensions().getByType(JlintExtension.class);
    jlint.getMaxWarnings().set(3);
    jlint.getReports().sarif(report -> report.getRequired().set(true));
    JlintCheck check = (JlintCheck) project.getTasks().getByName("jlintMain");
    assertEquals(3, check.getMaxWarnings().get());
    assertTrue(check.getReports().getSarif().getRequired().get());
    assertTrue(check.getReports().getSarif().getOutputLocation().get().getAsFile().getPath()
        .endsWith("reports/jlint/jlintMain.sarif"));
    assertFalse(check.getReports().getJson().getOutputLocation().isPresent());
    assertFalse(check.getReports().getConsole().getOutputLocation().isPresent());
    assertTrue(check.getCacheDir().get().getAsFile().getPath().endsWith("jlint-cache/jlintMain"));
    assertTrue(check.getResultFile().get().getAsFile().getPath().endsWith("jlint/jlintMain/result.properties"));
    assertTrue(check.getTypedClasspath().isEmpty());
  }

  @Test
  void typedAddsTheCompileDependency() {
    Project project = project();
    project.getExtensions().getByType(JlintExtension.class).getTyped().set(true);
    JlintCheck check = (JlintCheck) project.getTasks().getByName("jlintMain");
    assertTrue(check.getTaskDependencies().getDependencies(check).stream()
        .anyMatch(t -> t.getName().equals("compileJava")));
  }

  @Test
  void workerConfigurationListsTheJlintModules() {
    Project project = project();
    List<String> modules = modules(project);
    assertTrue(modules.containsAll(List.of("jlint-gradle-worker", "jlint-engine", "jlint-rules", "jlint-grammar",
        "jlint-doc", "jlint-report")), modules.toString());
    assertFalse(modules.contains("jlint-languagetool"));
  }

  @Test
  void languageToolJoinsTheWorkerWhenTheConfigurationEnablesIt() throws IOException {
    Files.writeString(new File(dir, "jlint.yml").toPath(), "grammar:\n  languagetool:\n    enabled: true\n");
    assertTrue(modules(project()).contains("jlint-languagetool"));
  }

  @Test
  void toolVersionSelectsTheArtifactVersions() {
    Project project = project();
    project.getExtensions().getByType(JlintExtension.class).getToolVersion().set("9.9.9");
    Configuration configuration = project.getConfigurations().getByName("jlint");
    assertTrue(configuration.getDependencies().stream().allMatch(d -> "9.9.9".equals(d.getVersion())));
    assertFalse(configuration.isCanBeConsumed());
  }

  @Test
  void taskNamesCapitalizeTheSourceSet() {
    assertEquals("jlintMain", JlintPlugin.taskName("jlint", "main"));
    assertEquals("jlintFixIntegrationTest", JlintPlugin.taskName("jlintFix", "integrationTest"));
  }

  @Test
  void versionComesFromTheGeneratedResource() {
    assertFalse(JlintPlugin.pluginVersion().isBlank());
  }
}
