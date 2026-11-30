/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import org.gradle.api.DefaultTask;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.UntrackedTask;
import org.gradle.api.tasks.options.Option;

/**
 * The aggregate {@code jlintFix} task: it runs the fix task of every source set and passes its options on to them.
 *
 * <p>Why does this class exist? Gradle only accepts a command-line option on the task that declares it, so a plain
 * lifecycle task could not take {@code --preview}. This task declares the same option as {@link JlintFix} and hands
 * it to every per-source-set task, so both spellings behave the same:
 *
 * <pre>{@code
 * ./gradlew jlintFix --preview        # every source set, diff only
 * ./gradlew jlintFixMain --preview    # the main sources, diff only
 * }</pre>
 *
 * <p>The option is called {@code --preview} and not {@code --dry-run}, because Gradle reserves {@code --dry-run} for
 * its own task preview and handles it before any task sees it.
 */
@UntrackedTask(because = "It only runs the fix tasks of the source sets.")
public abstract class JlintFixAll extends DefaultTask {

  /** Creates the task; Gradle calls this. */
  public JlintFixAll() {}

  /**
   * Returns the fix tasks of the source sets.
   *
   * @return the tasks this task runs and forwards its options to
   */
  @Internal
  public abstract ListProperty<JlintFix> getFixTasks();

  /**
   * Sets whether fixes are only previewed, on every fix task of this task.
   *
   * @param preview {@code true} to print a diff and leave the files alone; set it with {@code --preview}
   */
  @Option(option = "preview", description = "Prints a diff instead of changing files.")
  public void setPreview(boolean preview) {
    for (JlintFix fix : getFixTasks().get()) {
      fix.getDryRun().set(preview);
    }
  }
}
