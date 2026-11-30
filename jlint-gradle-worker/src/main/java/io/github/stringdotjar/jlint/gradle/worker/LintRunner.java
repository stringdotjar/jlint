/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle.worker;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Plurals;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.ConfigLoader;
import io.github.stringdotjar.jlint.config.JlintConfig;
import io.github.stringdotjar.jlint.doc.ProseExtractor;
import io.github.stringdotjar.jlint.engine.Baseline;
import io.github.stringdotjar.jlint.engine.FixResult;
import io.github.stringdotjar.jlint.engine.LintRequest;
import io.github.stringdotjar.jlint.engine.LintResult;
import io.github.stringdotjar.jlint.engine.Linter;
import io.github.stringdotjar.jlint.gradle.JlintRunner;
import io.github.stringdotjar.jlint.gradle.JlintWorkParameters;
import io.github.stringdotjar.jlint.report.ReportContext;
import io.github.stringdotjar.jlint.report.ReportFormat;
import java.io.File;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.ServiceLoader;
import org.jspecify.annotations.Nullable;

/**
 * Runs the linter for the Gradle plugin; it is found with {@link ServiceLoader} inside the worker process.
 *
 * <p>The runner builds the rule registry from its own class path (so third-party rule jars on the {@code jlint}
 * configuration take part), loads the configuration, runs the requested mode and writes a small properties file
 * that the task reads afterward. Findings are never exceptions: the task decides whether they fail the build.
 * An invalid configuration is reported through the {@code configError} key of the result file.
 */
public final class LintRunner implements JlintRunner {

  /** Creates the runner; the service loader calls this. */
  public LintRunner() {}

  @Override
  public void run(JlintWorkParameters parameters) throws Exception {
    Properties result = new Properties();
    try {
      runMode(parameters, result);
    } catch (ConfigException e) {
      result.setProperty("configError", e.getMessage());
    }
    Path resultFile = parameters.getResultFile().get().getAsFile().toPath();
    try (Writer out = Files.newBufferedWriter(resultFile, StandardCharsets.UTF_8)) {
      result.store(out, null);
    }
  }

  private void runMode(JlintWorkParameters parameters, Properties result) throws ConfigException, IOException {
    ClassLoader loader = LintRunner.class.getClassLoader();
    RuleRegistry registry = RuleRegistry.load(loader);
    Path baseDir = parameters.getBaseDir().get().getAsFile().toPath();
    ConfigLoader configLoader = new ConfigLoader(registry, loader);
    JlintConfig config = parameters.getConfigFile().isPresent()
        ? configLoader.load(parameters.getConfigFile().get().getAsFile().toPath())
        : configLoader.defaults(baseDir);
    Linter linter = new Linter(registry, config, ProseExtractor::extract);
    LintRequest request = request(parameters);
    ReportContext context = new ReportContext(baseDir, registry.metas(), parameters.getToolVersion().get());
    switch (parameters.getMode().get()) {
      case JlintWorkParameters.FIX -> fix(parameters, linter, request, context, result);
      case JlintWorkParameters.BASELINE -> baseline(parameters, linter, request, result);
      default -> check(parameters, linter, request, context, result, Linter.languageToolNote(config, registry));
    }
  }

  private static LintRequest request(JlintWorkParameters parameters) {
    LintRequest.Builder builder = LintRequest.builder();
    for (File file : parameters.getSources().getFiles()) {
      builder.file(file.toPath());
    }
    List<Path> classpath = new ArrayList<>();
    for (File file : parameters.getClasspath().getFiles()) {
      classpath.add(file.toPath());
    }
    builder.classpath(classpath).typed(parameters.getTyped().getOrElse(false));
    if (parameters.getRelease().isPresent()) {
      builder.release(parameters.getRelease().get());
    }
    if (parameters.getCacheDir().isPresent()) {
      builder.cacheDir(parameters.getCacheDir().get().getAsFile().toPath());
    }
    if (!JlintWorkParameters.BASELINE.equals(parameters.getMode().get())) {
      builder.useBaseline(parameters.getUseBaseline().getOrElse(true));
      if (parameters.getBaseline().isPresent()) {
        builder.baseline(parameters.getBaseline().get().getAsFile().toPath());
      }
    }
    return builder.build();
  }

  private static void check(JlintWorkParameters parameters, Linter linter, LintRequest request,
      ReportContext context, Properties result, @Nullable String languageToolNote) throws IOException {
    LintResult lint = linter.lint(request);
    for (String note : lint.notes()) {
      System.out.println("jlint: " + note);
    }
    if (languageToolNote != null) {
      System.out.println("jlint: " + languageToolNote);
    }
    report(parameters.getReports().get(), lint.findings(), context);
    counts(result, lint);
  }

  private static void fix(JlintWorkParameters parameters, Linter linter, LintRequest request, ReportContext context,
      Properties result) throws IOException {
    boolean dryRun = parameters.getDryRun().get();
    FixResult fixed = linter.fix(request, parameters.getFixPasses().get(), dryRun);
    if (dryRun && fixed.diff() != null && !fixed.diff().isEmpty()) {
      System.out.println(fixed.diff());
    }
    System.out.println("jlint: " + (dryRun ? "Would apply " : "Applied ") + Plurals.count(fixed.applied(), "fix")
        + " (" + fixed.skipped() + " skipped) in " + Plurals.count(fixed.changedFiles().size(), "file") + " after "
        + Plurals.count(fixed.passes(), "pass") + ".");
    report(parameters.getReports().get(), fixed.remaining().findings(), context);
    counts(result, fixed.remaining());
    result.setProperty("applied", Integer.toString(fixed.applied()));
    result.setProperty("skipped", Integer.toString(fixed.skipped()));
    result.setProperty("changed", Integer.toString(fixed.changedFiles().size()));
  }

  private static void baseline(JlintWorkParameters parameters, Linter linter, LintRequest request,
      Properties result) throws IOException {
    Path file = parameters.getBaseline().get().getAsFile().toPath();
    Baseline written = linter.mergeBaseline(request, file);
    System.out.println("jlint: Updated " + file + ", which now holds "
        + Plurals.count(written.entries().size(), "baseline entry", "baseline entries") + ".");
    result.setProperty("baselined", Integer.toString(written.entries().size()));
  }

  private static void report(List<String> targets, List<Finding> findings, ReportContext context)
      throws IOException {
    for (String target : targets) {
      int split = target.indexOf('=');
      ReportFormat format = ReportFormat.parse(target.substring(0, split));
      String path = target.substring(split + 1);
      StringBuilder text = new StringBuilder();
      format.create(context).write(findings, text);
      if (path.equals(JlintWorkParameters.CONSOLE_TARGET)) {
        System.out.print(text);
        System.out.flush();
      } else {
        Path file = Path.of(path);
        if (file.getParent() != null) {
          Files.createDirectories(file.getParent());
        }
        Files.writeString(file, text, StandardCharsets.UTF_8);
      }
    }
  }

  private static void counts(Properties result, LintResult lint) {
    result.setProperty("errors", Integer.toString(lint.count(Level.ERROR)));
    result.setProperty("warnings", Integer.toString(lint.count(Level.WARN)));
    result.setProperty("infos", Integer.toString(lint.count(Level.INFO)));
    result.setProperty("files", Integer.toString(lint.filesChecked()));
    result.setProperty("baselined", Integer.toString(lint.baselined()));
  }
}
