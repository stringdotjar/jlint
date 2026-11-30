/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import java.util.List;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.TaskAction;
import org.gradle.api.tasks.UntrackedTask;
import org.gradle.api.tasks.options.Option;

/**
 * Applies the automatic fixes of the findings of one source set to the sources.
 *
 * <p>Fixes are applied in passes, because one fix can make another one possible. With {@code --preview} no file is
 * changed and a unified diff is printed instead. Gradle reserves {@code --dry-run} for its own task preview, so
 * this option has another name. The aggregate {@code jlintFix} task accepts it too and passes it to every source
 * set (see {@link JlintFixAll}):
 *
 * <pre>{@code
 * ./gradlew jlintFixMain --preview
 * ./gradlew jlintFix --preview
 * }</pre>
 *
 * <p>The task changes the sources, so Gradle never treats it as up to date.
 */
@UntrackedTask(because = "It rewrites the sources, so its outputs are the inputs of other tasks.")
public abstract class JlintFix extends JlintWorkTask {

  /** Creates the task; Gradle calls this. */
  public JlintFix() {}

  /**
   * Returns whether fixes are only previewed.
   *
   * @return {@code true} to print a diff and leave the files alone; set it with {@code --preview}
   */
  @Option(option = "preview", description = "Prints a diff instead of changing files.")
  @Input
  public abstract Property<Boolean> getDryRun();

  /**
   * Returns the maximum number of fix passes.
   *
   * @return the pass limit
   */
  @Input
  public abstract Property<Integer> getPasses();

  /** Applies (or previews) the fixes. */
  @TaskAction
  public void fix() {
    execute(JlintWorkParameters.FIX, List.of("console="), getPasses().get(), getDryRun().get());
  }
}
