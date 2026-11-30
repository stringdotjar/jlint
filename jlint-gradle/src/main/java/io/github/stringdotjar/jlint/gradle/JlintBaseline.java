/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import java.util.List;
import org.gradle.api.tasks.TaskAction;
import org.gradle.api.tasks.UntrackedTask;

/**
 * Records every current finding in the baseline file, so that later runs only report new findings.
 *
 * <p>The task replaces only the entries of the files its own sources cover and keeps every other entry, so several
 * tasks (the source sets of a project, or the subprojects of a build) can record into one shared file. Entries are
 * keyed by the path relative to the root project directory, which is why subprojects never collide. Updating the file
 * holds an exclusive lock, so subprojects that run in parallel take turns instead of corrupting it, and the result
 * does not depend on the order. Entries of files that no longer exist are dropped. The file is the configured
 * baseline, or {@code jlint-baseline.yml} next to the configuration file.
 *
 * <p>To baseline a whole project, run the aggregate {@code jlintBaseline} task, whose sources cover every source set.
 * In a multi-project build, {@code ./gradlew jlintBaseline} records every subproject into the shared file.
 */
@UntrackedTask(because = "It writes a file that the developer commits, not a build output.")
public abstract class JlintBaseline extends JlintWorkTask {

  /** Creates the task; Gradle calls this. */
  public JlintBaseline() {}

  /** Writes the baseline. */
  @TaskAction
  public void baseline() {
    execute(JlintWorkParameters.BASELINE);
  }
}
