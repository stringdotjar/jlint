/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Path;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JdkDaemonTest {

  @TempDir
  Path dir;

  @Test
  void pluginLoadsOnADaemonRunningJdk17AndTheWorkerRunsOnJdk25() {
    Path jdk17 = Fixture.jdk17();
    assumeTrue(jdk17 != null, "No JDK 17 installation was found.");
    String config = "extends: []\nrules:\n  fixture/jdk: info\n  fixture/no-todo: error\n";
    Fixture f = new Fixture(dir)
        .project("println 'daemon-jdk=' + JavaVersion.current().majorVersion", "25", jdk17)
        .write("jlint.yml", config)
        .write("src/main/java/p/A.java", "package p;\n\npublic class A {\n  // TODO\n}\n");
    BuildResult result = f.fail("jlintMain", "-Dorg.gradle.java.home=" + jdk17);
    assertTrue(result.getOutput().contains("daemon-jdk=17"), result.getOutput());
    assertTrue(result.getOutput().contains("worker-jdk=25"), result.getOutput());
    assertTrue(result.getOutput().contains("jlint found 1 error"), result.getOutput());
    assertEquals(TaskOutcome.FAILED, result.task(":jlintMain").getOutcome());
  }
}
