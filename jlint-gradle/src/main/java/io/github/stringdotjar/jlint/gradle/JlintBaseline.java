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
 * <p>The baseline file is replaced as a whole by the findings of the sources of this task. To baseline a whole
 * project, run the aggregate {@code jlintBaseline} task, whose sources cover every source set. The file goes to
 * the configured baseline, or to {@code jlint-baseline.yml} in the project directory.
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
