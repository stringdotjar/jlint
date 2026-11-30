/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.gradle;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.Callable;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.Dependency;
import org.gradle.api.file.Directory;
import org.gradle.api.file.ProjectLayout;
import org.gradle.api.file.RegularFile;
import org.gradle.api.model.ObjectFactory;
import org.gradle.api.plugins.JavaBasePlugin;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.Provider;
import org.gradle.api.provider.ProviderFactory;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.compile.JavaCompile;
import org.gradle.jvm.toolchain.JavaLanguageVersion;
import org.gradle.jvm.toolchain.JavaLauncher;
import org.gradle.jvm.toolchain.JavaToolchainService;
import org.gradle.language.base.plugins.LifecycleBasePlugin;

/**
 * The {@code io.github.stringdotjar.jlint} Gradle plugin.
 *
 * <p>Applying it adds the {@code jlint} extension and these tasks for every source set (shown for {@code main}):
 *
 * <ul>
 *   <li>{@code jlintMain} ({@link JlintCheck}) lints the sources and writes reports. The aggregate
 *       {@code jlintCheck} runs all of them, and {@code check} depends on it.
 *   <li>{@code jlintFixMain} ({@link JlintFix}) applies automatic fixes, with the aggregate {@code jlintFix}
 *       ({@link JlintFixAll}). Both accept {@code --preview} to print a diff instead of changing files.
 *   <li>{@code jlintBaselineMain} ({@link JlintBaseline}) records the findings as baseline, and the aggregate
 *       {@code jlintBaseline} does so for all source sets at once.
 * </ul>
 *
 * <p>The linter does not run inside Gradle. Each task forks a worker process on the project's Java toolchain and
 * puts the {@code jlint} configuration on its class path. That configuration resolves the jlint modules at the
 * configured tool version, and users can add third-party rule jars to it:
 *
 * <pre>{@code
 * dependencies {
 *   jlint("com.example:my-jlint-rules:1.0")
 * }
 * }</pre>
 *
 * <p>The plugin classes are compiled for Java 17, so the plugin loads on any Gradle daemon from JDK 17 up, while
 * the worker needs JDK 25. If the project's toolchain is older than that, the worker uses a JDK 25 toolchain and the
 * sources are still parsed at the project's release level.
 */
public final class JlintPlugin implements Plugin<Project> {

  /** The name of the extension and of the configuration that holds the linter. */
  public static final String NAME = "jlint";

  /** The group of the jlint artifacts. */
  public static final String GROUP = "io.github.stringdotjar.jlint";

  /** The conventional name of the baseline file, which jlint finds next to the configuration file. */
  public static final String BASELINE_FILE = "jlint-baseline.yml";

  /** The lowest JDK that can run the linter. */
  public static final int MIN_WORKER_JDK = 25;

  /** Creates the plugin; Gradle calls this when the plugin is applied. */
  public JlintPlugin() {}

  /**
   * Returns the version of this plugin, which is the default tool version.
   *
   * @return the version read from the generated resource
   * @throws IllegalStateException if the resource is missing
   */
  public static String pluginVersion() {
    try (InputStream in = JlintPlugin.class.getResourceAsStream("version.properties")) {
      if (in == null) {
        throw new IllegalStateException("The plugin is missing its version.properties resource.");
      }
      Properties properties = new Properties();
      properties.load(in);
      return properties.getProperty("version");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Returns the task name for a source set, such as {@code jlintMain} for the prefix {@code jlint} and {@code main}.
   *
   * @param prefix the task prefix, such as {@code jlintFix}
   * @param sourceSet the name of the source set
   * @return the task name
   */
  public static String taskName(String prefix, String sourceSet) {
    return prefix + sourceSet.substring(0, 1).toUpperCase(Locale.ROOT) + sourceSet.substring(1);
  }

  /**
   * Applies the plugin to a project.
   *
   * @param project the project the plugin is applied to
   */
  @Override
  public void apply(Project project) {
    project.getPluginManager().apply(JavaBasePlugin.class);
    JlintExtension extension = project.getExtensions().create(NAME, JlintExtension.class);
    configureExtension(project, extension);
    Provider<ConfigInfo> info = project.getProviders().of(ConfigScan.class,
        spec -> spec.getParameters().getConfigFile().set(extension.getConfigFile()));
    Configuration configuration = createConfiguration(project, extension, info);

    TaskProvider<Task> check = project.getTasks().register("jlintCheck", task -> {
      task.setGroup(LifecycleBasePlugin.VERIFICATION_GROUP);
      task.setDescription("Lints the Java sources of every source set.");
    });
    TaskProvider<JlintFixAll> fix = project.getTasks().register("jlintFix", JlintFixAll.class, task -> {
      task.setGroup("jlint");
      task.setDescription("Applies the automatic fixes of every source set. Use --preview to only print a diff.");
    });
    TaskProvider<JlintBaseline> baseline = project.getTasks().register("jlintBaseline", JlintBaseline.class);
    project.getTasks().named(LifecycleBasePlugin.CHECK_TASK_NAME, task -> task.dependsOn(check));

    JavaPluginExtension java = project.getExtensions().getByType(JavaPluginExtension.class);
    List<TaskProvider<JlintFix>> fixTasks = new ArrayList<>();
    boolean[] firstSet = {true};
    project.getExtensions().getByType(SourceSetContainer.class).all(sourceSet -> {
      String name = sourceSet.getName();
      TaskProvider<JlintCheck> lint = project.getTasks().register(taskName(NAME, name), JlintCheck.class, task -> {
        task.setGroup(LifecycleBasePlugin.VERIFICATION_GROUP);
        task.setDescription("Lints the " + name + " Java sources.");
        configureCommon(project, task, sourceSet, extension, configuration, info, java);
        configureCheck(project, task, extension);
      });
      check.configure(task -> task.dependsOn(lint));
      TaskProvider<JlintFix> fixer = project.getTasks().register(taskName("jlintFix", name), JlintFix.class, task -> {
        task.setGroup("jlint");
        task.setDescription("Applies the automatic fixes of the " + name + " Java sources.");
        configureCommon(project, task, sourceSet, extension, configuration, info, java);
        task.getDryRun().convention(false);
        task.getPasses().convention(extension.getFixPasses());
        task.getBaseline().convention(extension.getBaseline());
      });
      if (!fixTasks.isEmpty()) {
        TaskProvider<JlintFix> previous = fixTasks.get(fixTasks.size() - 1);
        fixer.configure(task -> task.mustRunAfter(previous));
      }
      fixTasks.add(fixer);
      fix.configure(task -> {
        task.getFixTasks().add(fixer);
        task.dependsOn(fixer);
      });
      project.getTasks().register(taskName("jlintBaseline", name), JlintBaseline.class, task -> {
        task.setGroup("jlint");
        task.setDescription("Records the findings of the " + name + " Java sources as the baseline.");
        configureCommon(project, task, sourceSet, extension, configuration, info, java);
        configureBaseline(project, task, extension, info);
      });
      baseline.configure(task -> {
        task.setGroup("jlint");
        task.setDescription("Records the findings of every source set as the baseline.");
        if (firstSet[0]) {
          firstSet[0] = false;
          configureCommon(project, task, sourceSet, extension, configuration, info, java);
          configureBaseline(project, task, extension, info);
        } else {
          task.getSources().from(sourceSet.getJava());
          addTyped(task, sourceSet, extension);
        }
      });
    });
  }

  private static void configureExtension(Project project, JlintExtension extension) {
    ProviderFactory providers = project.getProviders();
    Directory root = project.getRootProject().getLayout().getProjectDirectory();
    Directory own = project.getLayout().getProjectDirectory();
    extension.getConfigFile().convention(project.getLayout().file(providers.provider(() -> {
      for (Directory directory : List.of(root, own)) {
        for (String file : List.of("jlint.yml", "jlint.yaml")) {
          File candidate = directory.file(file).getAsFile();
          if (candidate.isFile()) {
            return candidate;
          }
        }
      }
      return null;
    })));
    extension.getToolVersion().convention(providers.provider(JlintPlugin::pluginVersion));
    extension.getTyped().convention(false);
    extension.getIgnoreFailures().convention(false);
    extension.getUseBaseline().convention(true);
    extension.getCacheDir().convention(project.getLayout().getBuildDirectory().dir("jlint-cache"));
    extension.getFixPasses().convention(10);
    extension.getReports().getConsole().getRequired().convention(true);
    extension.getReports().getJson().getRequired().convention(false);
    extension.getReports().getSarif().getRequired().convention(false);
    extension.getReports().getGithub().getRequired()
        .convention(providers.environmentVariable("GITHUB_ACTIONS").map("true"::equals).orElse(false));
    Provider<Directory> reportsDir = project.getLayout().getBuildDirectory().dir("reports/jlint");
    extension.getReports().getJson().getOutputLocation().convention(reportsDir);
    extension.getReports().getSarif().getOutputLocation().convention(reportsDir);
  }

  private static Configuration createConfiguration(Project project, JlintExtension extension,
      Provider<ConfigInfo> info) {
    Configuration configuration = project.getConfigurations().create(NAME, config -> {
      config.setCanBeConsumed(false);
      config.setCanBeResolved(true);
      config.setDescription("The jlint linter and its rules, which run in a worker process.");
    });
    configuration.getDependencies().addAllLater(extension.getToolVersion().zip(info, (version, scan) -> {
      List<Dependency> dependencies = new ArrayList<>();
      List<String> modules = new ArrayList<>(List.of("jlint-gradle-worker", "jlint-engine", "jlint-rules",
          "jlint-grammar", "jlint-doc", "jlint-report"));
      if (scan.languageTool()) {
        modules.add("jlint-languagetool");
      }
      for (String module : modules) {
        dependencies.add(project.getDependencies().create(GROUP + ":" + module + ":" + version));
      }
      return dependencies;
    }));
    return configuration;
  }

  private static void configureCommon(Project project, JlintWorkTask task, SourceSet sourceSet,
      JlintExtension extension, Configuration configuration, Provider<ConfigInfo> info, JavaPluginExtension java) {
    task.getSources().from(sourceSet.getJava());
    task.getConfigFile().convention(extension.getConfigFile());
    task.getConfigFiles().from(info.map(scan -> scan.files()));
    task.getUseBaseline().convention(extension.getUseBaseline());
    task.getBaselineInput().from((Callable<Object>) () -> extension.getBaseline().isPresent()
        ? extension.getBaseline().get() : defaultBaseline(project, extension).get());
    task.getWorkerClasspath().from(configuration);
    task.getTyped().convention(extension.getTyped());
    task.getToolVersion().convention(extension.getToolVersion());
    task.getResultFile().convention(project.getLayout().getBuildDirectory().file("jlint/" + task.getName()
        + "/result.properties"));
    task.getBaseDir().convention(project.getRootProject().getLayout().getProjectDirectory());
    task.getCacheDir().convention(extension.getCacheDir().map(dir -> dir.dir(task.getName())));
    task.getRelease().convention(project.getTasks().named(sourceSet.getCompileJavaTaskName(), JavaCompile.class)
        .flatMap(compile -> compile.getOptions().getRelease()));
    task.getJavaLauncher().convention(launcher(project, java));
    addTyped(task, sourceSet, extension);
  }

  private static void addTyped(JlintWorkTask task, SourceSet sourceSet, JlintExtension extension) {
    task.getTypedClasspath().from(extension.getTyped().map(typed -> {
      List<Object> files = new ArrayList<>();
      if (typed) {
        files.add(sourceSet.getCompileClasspath());
        files.add(sourceSet.getOutput().getClassesDirs());
      }
      return files;
    }));
    task.dependsOn(extension.getTyped().map(typed -> {
      List<Object> tasks = new ArrayList<>();
      if (typed) {
        tasks.add(sourceSet.getCompileJavaTaskName());
      }
      return tasks;
    }));
  }

  private static void configureCheck(Project project, JlintCheck task, JlintExtension extension) {
    task.getIgnoreFailures().convention(extension.getIgnoreFailures());
    task.getMaxWarnings().convention(extension.getMaxWarnings());
    task.getBaseline().convention(extension.getBaseline());
    JlintReports reports = task.getReports();
    configureReport(project, task, reports.getConsole(), extension.getReports().getConsole(), "txt");
    configureReport(project, task, reports.getJson(), extension.getReports().getJson(), "json");
    configureReport(project, task, reports.getSarif(), extension.getReports().getSarif(), "sarif");
    configureReport(project, task, reports.getGithub(), extension.getReports().getGithub(), "txt");
  }

  private static void configureReport(Project project, JlintCheck task, JlintReport report, ReportDefault defaults,
      String suffix) {
    report.getRequired().convention(defaults.getRequired());
    Provider<RegularFile> file = defaults.getOutputLocation().map(dir -> dir.file(task.getName() + "." + suffix));
    ObjectFactory objects = project.getObjects();
    report.getOutputLocation().convention(report.getRequired().flatMap(
        required -> required ? file : objects.fileProperty()));
  }

  private static void configureBaseline(Project project, JlintBaseline task, JlintExtension extension,
      Provider<ConfigInfo> info) {
    ObjectFactory objects = project.getObjects();
    ProjectLayout layout = project.getLayout();
    Provider<RegularFile> fromConfig = info.flatMap(scan -> scan.baseline().isEmpty()
        ? objects.fileProperty() : layout.file(project.getProviders().provider(() -> new File(scan.baseline()))));
    task.getBaseline().convention(extension.getBaseline().orElse(fromConfig)
        .orElse(defaultBaseline(project, extension)));
  }

  private static Provider<RegularFile> defaultBaseline(Project project, JlintExtension extension) {
    ProjectLayout layout = project.getLayout();
    Directory root = project.getRootProject().getLayout().getProjectDirectory();
    return layout.file(project.getProviders().provider(() -> {
      File config = extension.getConfigFile().getAsFile().getOrNull();
      File directory = config == null || config.getParentFile() == null ? root.getAsFile() : config.getParentFile();
      return new File(directory, BASELINE_FILE);
    }));
  }

  private static Provider<JavaLauncher> launcher(Project project, JavaPluginExtension java) {
    JavaToolchainService service = project.getExtensions().getByType(JavaToolchainService.class);
    return service.launcherFor(java.getToolchain()).flatMap(launcher ->
        launcher.getMetadata().getLanguageVersion().asInt() >= MIN_WORKER_JDK
            ? project.getProviders().provider(() -> launcher)
            : service.launcherFor(spec -> spec.getLanguageVersion().set(
                JavaLanguageVersion.of(MIN_WORKER_JDK))));
  }
}
