/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Properties;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Classpath;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Nested;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.SkipWhenEmpty;
import org.gradle.jvm.toolchain.JavaLauncher;
import org.gradle.work.DisableCachingByDefault;
import org.gradle.workers.WorkQueue;
import org.gradle.workers.WorkerExecutor;

/**
 * The common part of the tasks that run jlint: it declares the inputs and starts the isolated worker.
 *
 * <p>Why a worker process? The linter parses sources with the compiler of the JDK that runs it, so it should run on
 * the project's JDK rather than on whatever JDK happens to run Gradle. The task forks a worker with the project's
 * Java toolchain, puts the {@code jlint} configuration on its class path and waits for it to finish.
 *
 * <p>Every task of this family reads the sources of one source set (or several for the aggregate baseline task).
 * After the worker finished, {@link #execute(String)} returns the worker's result so that subclasses can decide
 * whether the build fails.
 */
@DisableCachingByDefault(because = "Only the concrete tasks decide whether they are cacheable.")
public abstract class JlintWorkTask extends DefaultTask {

  /** Creates the task; Gradle calls this. */
  public JlintWorkTask() {}

  /**
   * Returns the Java files to process.
   *
   * @return the source files; the task is skipped when there are none
   */
  @InputFiles
  @SkipWhenEmpty
  @PathSensitive(PathSensitivity.RELATIVE)
  public abstract ConfigurableFileCollection getSources();

  /**
   * Returns the configuration file.
   *
   * @return the file, or nothing to use the default configuration
   */
  @Internal
  public abstract RegularFileProperty getConfigFile();

  /**
   * Returns every file the configuration reads.
   *
   * <p>This is the configuration file, the files it {@code extends} and the baseline it names. Files that do not
   * exist are allowed, so a baseline that is created later does not break the task.
   *
   * @return the files that decide the outcome
   */
  @InputFiles
  @PathSensitive(PathSensitivity.NONE)
  public abstract ConfigurableFileCollection getConfigFiles();

  /**
   * Returns the baseline file.
   *
   * @return the file, or nothing to use the one named in the configuration
   */
  @Internal
  public abstract RegularFileProperty getBaseline();

  /**
   * Returns whether the baseline is applied.
   *
   * @return {@code false} to report every finding; ignored when the baseline is recorded
   */
  @Input
  public abstract Property<Boolean> getUseBaseline();

  /**
   * Returns the baseline file as an input, so that changing it re-runs the task.
   *
   * @return the baseline file if one is set; it may not exist yet
   */
  @InputFiles
  @PathSensitive(PathSensitivity.NONE)
  public abstract ConfigurableFileCollection getBaselineInput();

  /**
   * Returns the class path of the worker.
   *
   * @return the resolved {@code jlint} configuration
   */
  @Classpath
  public abstract ConfigurableFileCollection getWorkerClasspath();

  /**
   * Returns the class path that typed rules attribute against.
   *
   * @return the compile class path and compiled classes when typed analysis is on, otherwise empty
   */
  @Classpath
  public abstract ConfigurableFileCollection getTypedClasspath();

  /**
   * Returns whether typed rules may run.
   *
   * @return {@code true} to attribute the sources
   */
  @Input
  public abstract Property<Boolean> getTyped();

  /**
   * Returns the Java release passed to javac.
   *
   * @return the release, or nothing to use the one from the configuration
   */
  @Input
  @Optional
  public abstract Property<Integer> getRelease();

  /**
   * Returns the jlint version.
   *
   * @return the version written into reports
   */
  @Input
  public abstract Property<String> getToolVersion();

  /**
   * Returns the launcher of the JDK that runs the worker.
   *
   * @return the launcher; when absent the worker runs on the JVM that runs Gradle
   */
  @Nested
  @Optional
  public abstract Property<JavaLauncher> getJavaLauncher();

  /**
   * Returns the directory that reports show paths relative to.
   *
   * @return the root project directory
   */
  @Internal
  public abstract DirectoryProperty getBaseDir();

  /**
   * Returns the directory of the incremental cache of the engine.
   *
   * @return the directory; the engine validates its entries itself, so it is not an input or an output
   */
  @Internal
  public abstract DirectoryProperty getCacheDir();

  /**
   * Returns the file the worker writes its result to.
   *
   * @return a properties file; the check task declares it as its output, which also gives the task something to
   *     cache and to compare when it has no report files
   */
  @Internal
  public abstract RegularFileProperty getResultFile();

  /**
   * Returns the worker executor of Gradle.
   *
   * @return the executor
   */
  @Inject
  protected abstract WorkerExecutor getWorkerExecutor();

  /**
   * Runs the worker in the given mode and returns what it wrote to the result file.
   *
   * @param mode one of the mode constants of {@link JlintWorkParameters}
   * @return the result properties of the worker
   */
  protected Properties execute(String mode) {
    return execute(mode, List.of(), 0, false);
  }

  /**
   * Runs the worker and returns what it wrote to the result file.
   *
   * @param mode one of the mode constants of {@link JlintWorkParameters}
   * @param reports the reports to write, as {@code format=path} entries
   * @param fixPasses the maximum number of fix passes
   * @param dryRun whether fixes are only previewed
   * @return the result properties of the worker
   */
  protected Properties execute(String mode, List<String> reports, int fixPasses, boolean dryRun) {
    File resultFile = getResultFile().get().getAsFile();
    try {
      Files.createDirectories(resultFile.toPath().getParent());
      Files.deleteIfExists(resultFile.toPath());
    } catch (IOException e) {
      throw new GradleException("Cannot delete " + resultFile + ": " + e.getMessage(), e);
    }
    WorkQueue queue = getWorkerExecutor().processIsolation(spec -> {
      spec.getClasspath().from(getWorkerClasspath());
      if (getJavaLauncher().isPresent()) {
        spec.getForkOptions().setExecutable(getJavaLauncher().get().getExecutablePath().getAsFile().getPath());
      }
    });
    queue.submit(JlintWorkAction.class, parameters -> {
      parameters.getMode().set(mode);
      parameters.getSources().from(getSources());
      parameters.getConfigFile().set(getConfigFile());
      parameters.getBaseline().set(getBaseline());
      parameters.getUseBaseline().set(getUseBaseline());
      parameters.getBaseDir().set(getBaseDir());
      parameters.getCacheDir().set(getCacheDir());
      parameters.getClasspath().from(getTypedClasspath());
      parameters.getRelease().set(getRelease());
      parameters.getTyped().set(getTyped());
      parameters.getFixPasses().set(fixPasses);
      parameters.getDryRun().set(dryRun);
      parameters.getToolVersion().set(getToolVersion());
      parameters.getReports().set(reports);
      parameters.getResultFile().set(resultFile);
    });
    queue.await();
    Properties result = new Properties();
    try (Reader in = Files.newBufferedReader(resultFile.toPath(), StandardCharsets.UTF_8)) {
      result.load(in);
    } catch (IOException e) {
      throw new GradleException("The jlint worker did not write its result: " + e.getMessage(), e);
    }
    String configError = result.getProperty("configError");
    if (configError != null) {
      throw new GradleException(configError);
    }
    return result;
  }

  /**
   * Reads an integer from a worker result.
   *
   * @param result the result properties
   * @param key the key
   * @return the value, or 0 when missing
   */
  protected static int count(Properties result, String key) {
    return Integer.parseInt(result.getProperty(key, "0"));
  }
}
