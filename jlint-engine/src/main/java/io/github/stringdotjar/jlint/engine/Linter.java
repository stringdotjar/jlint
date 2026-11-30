/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.LineIndex;
import io.github.stringdotjar.jlint.api.Plurals;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.api.SourceRange;
import io.github.stringdotjar.jlint.api.Tier;
import io.github.stringdotjar.jlint.config.JlintConfig;
import io.github.stringdotjar.jlint.config.RuleSettings;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.jspecify.annotations.Nullable;

/**
 * Parses Java files with javac and runs the configured rules over them.
 *
 * <p>Think of the linter as a factory line with one inspection pass per file. For every file it parses the source
 * (files are grouped into batches, one javac task per batch, never one per file), starts every rule that is enabled
 * for that file, walks the syntax tree once while handing each node to the checks interested in its kind, and lets
 * the checks finish. A suppression pass and the optional baseline then decide which findings stay.
 *
 * <pre>{@code
 * RuleRegistry registry = RuleRegistry.load(Linter.class.getClassLoader());
 * JlintConfig config = new ConfigLoader(registry).load(Path.of("jlint.yml"));
 * Linter linter = new Linter(registry, config);
 * LintResult result = linter.lint(LintRequest.builder().root(Path.of("src")).build());
 * }</pre>
 *
 * <p>Behavior worth knowing:
 *
 * <ul>
 *   <li><b>Levels.</b> A rule runs on a file only if {@link JlintConfig#forFile(Path)} gives it a level other than
 *       {@code off} for that file. Rules are started in id order.
 *   <li><b>Tiers.</b> Syntax rules only need the parse tree. Typed rules need attribution, which is expensive, so it
 *       only happens when the request enables typed analysis and some typed rule is enabled for some file. Otherwise
 *       typed rules are skipped and the result carries a single note naming them. A file javac cannot attribute
 *       cleanly (for example because of a missing dependency) still runs its typed rules; they must cope with
 *       missing symbols. Without a class path, typed analysis sees only the JDK and the checked sources, never the
 *       working directory. Compile errors found while attributing become {@code jlint/typed-errors} findings and one
 *       note, and never fail the run.
 *   <li><b>Parse errors.</b> Each syntax error becomes a {@code jlint/parse-error} finding of level error, and all
 *       other rules are skipped for that file. A file that cannot be read gets one such finding as well.
 *   <li><b>Crashes.</b> An exception thrown by a rule becomes a {@code jlint/rule-crash} finding naming the rule and
 *       the exception message. The rule is not called again for that file; other rules and files are unaffected.
 *   <li><b>Engine rules.</b> The five engine rule ids (see {@link EngineRules}) use the level from the configuration
 *       when the registry contains {@link EngineRuleProvider}, and their default level otherwise.
 *   <li><b>Comment suppressions.</b> {@code // jlint:ignore rule-a, rule-b -- reason} (ids separated by commas, the
 *       reason after two hyphens surrounded by spaces; {@code all} matches every rule). A trailing comment (code
 *       before it on the same line) suppresses findings that start on its own line. Any other comment suppresses
 *       findings that start on the next line that is neither blank nor made only of comments. Only line comments
 *       count. A missing reason, no id at all, or an unknown id gives a {@code jlint/suppression} warning; the valid
 *       ids still suppress.
 *   <li><b>Annotation suppressions.</b> {@code @SuppressWarnings("jlint:rule-a")}, also inside an array or as
 *       {@code value = ...}, on a class, method, field or variable suppresses findings that start inside that
 *       declaration (modifiers and body included). {@code "jlint:all"} matches every rule; strings without the
 *       {@code jlint:} prefix are ignored. No reason is needed.
 *   <li><b>Unused suppressions.</b> Every rule id of a suppression that hid nothing gives a
 *       {@code jlint/unused-suppression} warning, unless that rule did not run on the file (turned off, skipped by
 *       tier, or crashed). Findings of the engine rules themselves cannot be suppressed.
 *   <li><b>Baseline.</b> Findings known to the {@link Baseline} are removed after suppression and counted in
 *       {@link LintResult#baselined()}. The file is the one of the request, else the {@code baseline:} entry of the
 *       configuration, else {@value Baseline#FILE_NAME} in the base directory of the configuration when that file
 *       exists (a note says so). A named baseline file that does not exist is ignored with a note.
 *   <li><b>Cache.</b> With a cache directory, the findings of a file are reused when nothing that could change them
 *       changed: the file path and content, the resolved rule settings of the file, the jlint version, the ids and
 *       metadata of all rules, the prose source key, the Java release and, for typed runs, the class path and the
 *       content of every checked file, because attribution of one file can depend on its neighbors. A damaged cache
 *       file is ignored.
 *   <li><b>Paths.</b> Files are resolved against the base directory, made absolute and normalized. Findings carry
 *       these paths. Files that match an {@code exclude} glob are never checked, even when listed explicitly.
 * </ul>
 */
public final class Linter {

  // javac treats an empty class path as the working directory, so an explicit entry that does not exist stands in.
  private static final String EMPTY_CLASSPATH =
      Path.of(System.getProperty("java.io.tmpdir"), "jlint-empty-classpath-4f2c9a7e").toString();

  private static final String LANGUAGETOOL_RULE = "languagetool";

  private final RuleRegistry registry;
  private final JlintConfig config;
  private final ProseSource prose;
  private final String ruleDigest;
  private final Map<RuleSettings, String> settingsDigests = new IdentityHashMap<>();

  /**
   * Creates a linter that extracts no prose.
   *
   * @param registry the available rules
   * @param config the resolved configuration, loaded with a loader built on the same registry
   */
  public Linter(RuleRegistry registry, JlintConfig config) {
    this(registry, config, ProseSource.NONE);
  }

  /**
   * Creates a linter.
   *
   * @param registry the available rules
   * @param config the resolved configuration, loaded with a loader built on the same registry
   * @param prose extracts the prose that documentation rules read
   */
  public Linter(RuleRegistry registry, JlintConfig config, ProseSource prose) {
    this.registry = registry;
    this.config = config;
    this.prose = prose;
    this.ruleDigest = ruleDigest(registry);
  }

  /**
   * Returns a note for the case that LanguageTool is switched on but its rule is not installed.
   *
   * <p>The configuration switch {@code grammar.languagetool.enabled} only has an effect when the optional
   * {@code languagetool} rule is on the class path. Without the rule the switch silently does nothing, so a run
   * should tell the user how to add it. Pass the registry with every installed rule, not a registry narrowed to a
   * few rules.
   *
   * @param config the resolved configuration
   * @param registry the installed rules
   * @return the note, or {@code null} when LanguageTool is off or its rule is available
   */
  public static @Nullable String languageToolNote(JlintConfig config, RuleRegistry registry) {
    if (!config.settings().languageTool() || registry.meta(LANGUAGETOOL_RULE).isPresent()) {
      return null;
    }
    return "grammar.languagetool.enabled is true, but the " + LANGUAGETOOL_RULE + " rule is not installed, so no "
        + "LanguageTool checks ran. On the command line, pass the jlint-languagetool jars with --rules-path "
        + "(see the handbook, page 8). The Gradle plugin adds them by itself.";
  }

  /**
   * Deletes every entry of an incremental cache directory.
   *
   * @param cacheDir the directory passed as {@link LintRequest#cacheDir()}
   * @throws IOException if deleting fails
   */
  public static void clearCache(Path cacheDir) throws IOException {
    LintCache.clear(cacheDir);
  }

  /**
   * Lists the files a request would check, in a stable order.
   *
   * @param request the request
   * @return absolute, normalized, sorted and de-duplicated paths that are not excluded
   * @throws LintException if a root directory cannot be walked
   */
  public List<Path> discover(LintRequest request) {
    Path base = base(request);
    TreeSet<Path> found = new TreeSet<>();
    for (Path file : request.files()) {
      Path absolute = base.resolve(file).toAbsolutePath().normalize();
      if (!config.excluded(absolute)) {
        found.add(absolute);
      }
    }
    for (Path root : request.roots()) {
      Path start = base.resolve(root).toAbsolutePath().normalize();
      try {
        Files.walkFileTree(start, new SimpleFileVisitor<>() {
          @Override
          public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
            if (file.getFileName().toString().endsWith(".java") && !config.excluded(file)) {
              found.add(file.toAbsolutePath().normalize());
            }
            return FileVisitResult.CONTINUE;
          }
        });
      } catch (IOException e) {
        throw new LintException("Cannot search " + start + " for Java files: " + e.getMessage(), e);
      }
    }
    return new ArrayList<>(found);
  }

  /**
   * Lints the files of a request.
   *
   * @param request what to lint
   * @return the findings and statistics
   * @throws LintException if the run cannot be carried out, for example when no Java compiler is available, the
   *     release is not supported, or the baseline is unreadable
   */
  public LintResult lint(LintRequest request) {
    return lint(request, Map.of());
  }

  LintResult lint(LintRequest request, Map<Path, String> overrides) {
    Path base = base(request);
    List<Path> files = discover(request);
    List<String> notes = new ArrayList<>();
    Map<Path, String> sources = new LinkedHashMap<>();
    Map<Path, FileRun.Outcome> outcomes = new HashMap<>();
    for (Path file : files) {
      String text = overrides.get(file);
      if (text == null) {
        try {
          text = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
          String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
          outcomes.put(file, single(file, EngineRules.PARSE_ERROR, "Cannot read the file: " + reason));
          continue;
        }
      }
      sources.put(file, text);
    }
    boolean typed = typedRun(request, files, notes);
    TypedErrors typedErrors = new TypedErrors();
    int release = request.release() != null ? request.release() : config.settings().javaRelease();
    String runKey = runKey(request, typed, release, sources);
    LintCache cache = request.cacheDir() == null ? null : new LintCache(request.cacheDir());
    int cached = 0;
    Map<Path, String> keys = new HashMap<>();
    List<Path> pending = new ArrayList<>();
    for (Map.Entry<Path, String> entry : sources.entrySet()) {
      Path file = entry.getKey();
      if (cache != null) {
        String key = Hashing.sha256(runKey + '\0' + relative(base, file) + '\0'
            + settingsDigest(config.forFile(file)) + '\0' + Hashing.sha256(entry.getValue()));
        keys.put(file, key);
        LintCache.Entry hit = cache.load(key, file);
        if (hit != null) {
          outcomes.put(file, new FileRun.Outcome(hit.findings(), hit.suppressed(), hit.notes()));
          cached++;
          continue;
        }
      }
      pending.add(file);
    }
    for (int from = 0; from < pending.size(); from += request.batchSize()) {
      List<Path> batch = pending.subList(from, Math.min(pending.size(), from + request.batchSize()));
      lintBatch(batch, sources, typed, release, request, outcomes, notes, typedErrors);
      if (cache != null) {
        for (Path file : batch) {
          FileRun.Outcome outcome = outcomes.get(file);
          if (outcome != null) {
            cache.store(keys.get(file), outcome.findings(), outcome.suppressed(), outcome.notes());
          }
        }
      }
    }
    typedErrors.note(notes);
    return assemble(files, sources, outcomes, request, base, cached, notes);
  }

  /**
   * Applies the automatic fixes of the findings of a request.
   *
   * <p>Fixes are applied in source order per file. A fix that conflicts with an already applied fix (see
   * {@link Fix#conflictsWith(Fix)}) is skipped
   * and gets another chance in the next pass, because the files are linted again between passes. In dry-run mode no
   * file is touched and {@link FixResult#diff()} holds a unified diff instead.
   *
   * @param request what to fix
   * @param maxPasses the maximum number of apply passes, at least 1
   * @param dryRun whether to produce a diff instead of writing files
   * @return the counts, the changed files, the remaining findings and the diff
   * @throws IOException if a file cannot be read or written
   * @throws IllegalArgumentException if {@code maxPasses} is below 1
   */
  public FixResult fix(LintRequest request, int maxPasses, boolean dryRun) throws IOException {
    return new Fixer(this).fix(request, maxPasses, dryRun);
  }

  /**
   * Builds a baseline from the findings of a request, ignoring any existing baseline.
   *
   * @param request what to lint; its baseline settings are overridden
   * @param file where to write the baseline
   * @return the baseline that was written
   * @throws IOException if writing fails
   */
  public Baseline writeBaseline(LintRequest request, Path file) throws IOException {
    LintRequest all = new LintRequest(request.files(), request.roots(), request.baseDirectory(),
        request.classpath(), request.release(), request.typed(), null, false, request.cacheDir(),
        request.batchSize());
    LintResult result = lint(all);
    Baseline baseline = Baseline.of(result.findings(), base(request));
    baseline.write(base(request).resolve(file));
    return baseline;
  }

  /**
   * Records the findings of a request in a baseline file that other runs share, keeping their entries.
   *
   * <p>Unlike {@link #writeBaseline(LintRequest, Path)}, which replaces the whole file, this method replaces only
   * the entries of the files the request covers (see {@link Baseline#update(Path, Baseline, Set, Path)}). That is
   * what several subprojects need when they all record into the same file: each run contributes its own files and
   * never erases those of the others. Existing baselines are ignored while the findings are collected.
   *
   * @param request what to lint; its baseline settings are overridden
   * @param file the shared baseline file, resolved against the base directory of the request
   * @return the baseline that was written, including the entries of other files
   * @throws IOException if the file cannot be read, is not a valid baseline, or cannot be written
   */
  public Baseline mergeBaseline(LintRequest request, Path file) throws IOException {
    LintRequest all = new LintRequest(request.files(), request.roots(), request.baseDirectory(),
        request.classpath(), request.release(), request.typed(), null, false, request.cacheDir(),
        request.batchSize());
    LintResult result = lint(all);
    Path base = base(request);
    Set<String> covered = new HashSet<>();
    for (Path checked : discover(request)) {
      covered.add(Baseline.relative(checked, base));
    }
    return Baseline.update(base.resolve(file), Baseline.of(result.findings(), base), covered, base);
  }

  String relative(LintRequest request, Path file) {
    return relative(base(request), file);
  }

  private static String relative(Path base, Path file) {
    Path shown = file.startsWith(base) ? base.relativize(file) : file;
    return shown.toString().replace('\\', '/');
  }

  private LintResult assemble(List<Path> files, Map<Path, String> sources, Map<Path, FileRun.Outcome> outcomes,
      LintRequest request, Path base, int cached, List<String> notes) {
    Baseline.Matcher matcher = matcher(request, base, notes);
    List<Finding> all = new ArrayList<>();
    int suppressed = 0;
    int baselined = 0;
    Set<String> ruleNotes = new LinkedHashSet<>();
    for (Path file : files) {
      FileRun.Outcome outcome = outcomes.get(file);
      if (outcome == null) {
        continue;
      }
      suppressed += outcome.suppressed();
      ruleNotes.addAll(outcome.notes());
      String source = sources.get(file);
      LineIndex lines = source == null ? null : LineIndex.of(source);
      for (Finding finding : outcome.findings()) {
        if (matcher != null && source != null && lines != null && matcher.matches(finding, source, lines)) {
          baselined++;
        } else {
          all.add(finding);
        }
      }
    }
    all.sort(Finding.ORDER);
    List<String> allNotes = new ArrayList<>(notes);
    allNotes.addAll(ruleNotes);
    return new LintResult(all, files.size(), cached, suppressed, baselined, allNotes);
  }

  private Baseline.@Nullable Matcher matcher(LintRequest request, Path base, List<String> notes) {
    if (!request.useBaseline()) {
      return null;
    }
    Path file = request.baseline() != null ? base.resolve(request.baseline())
        : config.baseline().orElse(null);
    if (file == null) {
      Path conventional = config.baseDirectory().resolve(Baseline.FILE_NAME);
      if (!Files.isRegularFile(conventional)) {
        return null;
      }
      notes.add("Using the baseline file " + conventional + ", because it sits next to the configuration. Set "
          + "'baseline:' to choose another file, or turn the baseline off (--no-baseline, or useBaseline = false "
          + "in Gradle).");
      file = conventional;
    }
    if (!Files.exists(file)) {
      notes.add("The baseline file " + file + " does not exist, so nothing is baselined.");
      return null;
    }
    try {
      return Baseline.read(file).matcher(base);
    } catch (IOException e) {
      throw new LintException("Cannot read the baseline: " + e.getMessage(), e);
    }
  }

  private boolean typedRun(LintRequest request, List<Path> files, List<String> notes) {
    TreeSet<String> wanted = new TreeSet<>();
    for (Path file : files) {
      RuleSettings settings = config.forFile(file);
      for (RuleMeta meta : registry.metas()) {
        if (meta.tier() == Tier.TYPED && level(settings, meta).enabled()) {
          wanted.add(meta.id());
        }
      }
    }
    if (wanted.isEmpty()) {
      return false;
    }
    if (!request.typed()) {
      notes.add("Typed analysis is off, so these typed rules were skipped: " + String.join(", ", wanted) + ".");
      return false;
    }
    return true;
  }

  private static Level level(RuleSettings settings, RuleMeta meta) {
    Level level = settings.levels().get(meta.id());
    return level == null ? meta.defaultLevel() : level;
  }

  private void lintBatch(List<Path> batch, Map<Path, String> sources, boolean typed, int release,
      LintRequest request, Map<Path, FileRun.Outcome> outcomes, List<String> notes, TypedErrors typedErrors) {
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    if (compiler == null) {
      throw new LintException("No Java compiler is available; run jlint on a JDK, not a JRE.");
    }
    try (StandardJavaFileManager manager = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
      Map<URI, Path> byUri = new HashMap<>();
      List<JavaFileObject> units = new ArrayList<>(batch.size());
      for (Path file : batch) {
        byUri.put(file.toUri(), file);
        units.add(new SourceFile(file, sources.get(file)));
      }
      DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
      JavacTask task = task(compiler, manager, diagnostics, options(release, typed, request), units);
      List<CompilationUnitTree> trees = new ArrayList<>();
      for (CompilationUnitTree tree : task.parse()) {
        trees.add(tree);
      }
      Map<Path, List<Finding>> errors = parseErrors(diagnostics, byUri, sources);
      for (Map.Entry<Path, List<Finding>> entry : errors.entrySet()) {
        outcomes.put(entry.getKey(), new FileRun.Outcome(entry.getValue(), 0));
      }
      boolean attributed = false;
      if (typed) {
        if (!errors.isEmpty()) {
          List<JavaFileObject> clean = new ArrayList<>();
          for (JavaFileObject unit : units) {
            if (!errors.containsKey(byUri.get(unit.toUri()))) {
              clean.add(unit);
            }
          }
          diagnostics = new DiagnosticCollector<>();
          task = task(compiler, manager, diagnostics, options(release, true, request), clean);
          trees = new ArrayList<>();
          for (CompilationUnitTree tree : task.parse()) {
            trees.add(tree);
          }
        }
        attributed = attribute(task, notes);
        if (attributed) {
          typedErrors.collect(diagnostics, byUri, sources);
        }
      }
      DocTrees docTrees = DocTrees.instance(task);
      for (CompilationUnitTree tree : trees) {
        Path file = byUri.get(tree.getSourceFile().toUri());
        if (file == null || errors.containsKey(file)) {
          continue;
        }
        FileRun run = new FileRun(registry, file, sources.get(file), tree, docTrees, task.getElements(),
            task.getTypes(), attributed, config.forFile(file), config.settings(), prose);
        outcomes.put(file, withTypedErrors(run.run(), file, typedErrors));
      }
    } catch (IOException e) {
      throw new LintException("Compiler failure: " + e.getMessage(), e);
    }
  }

  private FileRun.Outcome withTypedErrors(FileRun.Outcome outcome, Path file, TypedErrors typedErrors) {
    List<Finding> extra = typedErrors.findings(file, engineLevel(file, EngineRules.TYPED_ERRORS));
    if (extra.isEmpty()) {
      return outcome;
    }
    List<Finding> all = new ArrayList<>(outcome.findings());
    all.addAll(extra);
    all.sort(Finding.ORDER);
    return new FileRun.Outcome(all, outcome.suppressed(), outcome.notes());
  }

  private static boolean attribute(JavacTask task, List<String> notes) throws IOException {
    try {
      task.analyze();
      return true;
    } catch (RuntimeException e) {
      notes.add("Typed analysis failed for a batch of files, so typed rules were skipped there: " + e);
      return false;
    }
  }

  private static JavacTask task(JavaCompiler compiler, StandardJavaFileManager manager,
      DiagnosticCollector<JavaFileObject> diagnostics, List<String> options, List<JavaFileObject> units) {
    try {
      return (JavacTask) compiler.getTask(null, manager, diagnostics, options, null, units);
    } catch (IllegalArgumentException e) {
      throw new LintException("The compiler rejected the options " + options + ": " + e.getMessage(), e);
    }
  }

  private static List<String> options(int release, boolean typed, LintRequest request) {
    List<String> options = new ArrayList<>(List.of("-proc:none", "--release", Integer.toString(release)));
    if (typed) {
      options.add("-implicit:none");
      List<String> entries = new ArrayList<>();
      for (Path entry : request.classpath()) {
        entries.add(entry.toString());
      }
      if (entries.isEmpty()) {
        entries.add(EMPTY_CLASSPATH);
      }
      options.add("-classpath");
      options.add(String.join(File.pathSeparator, entries));
    }
    return options;
  }

  private Map<Path, List<Finding>> parseErrors(DiagnosticCollector<JavaFileObject> diagnostics,
      Map<URI, Path> byUri, Map<Path, String> sources) {
    Map<Path, List<Finding>> errors = new TreeMap<>();
    for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
      if (diagnostic.getKind() != Diagnostic.Kind.ERROR || diagnostic.getSource() == null) {
        continue;
      }
      Path file = byUri.get(diagnostic.getSource().toUri());
      if (file == null) {
        continue;
      }
      String source = sources.get(file);
      int start = clamp(diagnostic.getStartPosition() >= 0 ? diagnostic.getStartPosition()
          : Math.max(diagnostic.getPosition(), 0), source.length());
      int end = Math.max(start, clamp(diagnostic.getEndPosition(), source.length()));
      List<Finding> list = errors.computeIfAbsent(file, _ -> new ArrayList<>());
      Level level = engineLevel(file);
      if (level.enabled()) {
        list.add(new Finding(EngineRules.PARSE_ERROR, level, diagnostic.getMessage(Locale.ROOT).strip(), file,
            SourceRange.of(LineIndex.of(source), start, end)));
      }
    }
    return errors;
  }

  private static int clamp(long position, int length) {
    return (int) Math.max(0, Math.min(position, length));
  }

  private Level engineLevel(Path file) {
    return engineLevel(file, EngineRules.PARSE_ERROR);
  }

  private Level engineLevel(Path file, String id) {
    Level level = config.forFile(file).levels().get(id);
    return level == null ? EngineRules.defaultLevel(id) : level;
  }

  private FileRun.Outcome single(Path file, String id, String message) {
    Level level = config.forFile(file).levels().get(id);
    if (level == null) {
      level = EngineRules.defaultLevel(id);
    }
    if (!level.enabled()) {
      return new FileRun.Outcome(List.of(), 0);
    }
    return new FileRun.Outcome(List.of(new Finding(id, level, message, file,
        SourceRange.of(LineIndex.of(""), 0, 0))), 0);
  }

  private String runKey(LintRequest request, boolean typed, int release, Map<Path, String> sources) {
    StringBuilder key = new StringBuilder(256);
    String version = Linter.class.getPackage().getImplementationVersion();
    key.append(version == null ? "dev" : version).append('\0').append(ruleDigest).append('\0')
        .append(prose.cacheKey()).append('\0').append(release).append('\0').append(typed).append('\0');
    if (typed) {
      for (Path entry : request.classpath()) {
        key.append(entry.toAbsolutePath().normalize()).append(':');
        try {
          if (Files.isRegularFile(entry)) {
            key.append(Files.size(entry)).append(':').append(Files.getLastModifiedTime(entry).toMillis());
          }
        } catch (IOException e) {
          key.append("unreadable");
        }
        key.append(';');
      }
      key.append('\0');
      for (Map.Entry<Path, String> source : sources.entrySet()) {
        key.append(Hashing.sha256(source.getKey() + "\0" + source.getValue())).append(',');
      }
    }
    return Hashing.sha256(key.toString());
  }

  private String settingsDigest(RuleSettings settings) {
    return settingsDigests.computeIfAbsent(settings, s -> {
      StringBuilder text = new StringBuilder(config.settings().toString());
      for (Map.Entry<String, Level> entry : s.levels().entrySet()) {
        text.append('\n').append(entry.getKey()).append('=').append(entry.getValue());
        if (entry.getValue().enabled() && registry.rule(entry.getKey()).isPresent()) {
          RuleOptions options = s.options(entry.getKey());
          text.append(' ').append(canonical(options.asMap()));
        }
      }
      return Hashing.sha256(text.toString());
    });
  }

  private static String canonical(@Nullable Object value) {
    if (value instanceof Map<?, ?> map) {
      TreeMap<String, String> sorted = new TreeMap<>();
      for (Map.Entry<?, ?> entry : map.entrySet()) {
        sorted.put(String.valueOf(entry.getKey()), canonical(entry.getValue()));
      }
      return sorted.toString();
    }
    if (value instanceof Iterable<?> list) {
      List<String> items = new ArrayList<>();
      for (Object item : list) {
        items.add(canonical(item));
      }
      return items.toString();
    }
    return String.valueOf(value);
  }

  private static String ruleDigest(RuleRegistry registry) {
    StringBuilder text = new StringBuilder();
    for (Rule rule : registry.rules()) {
      Package owner = rule.getClass().getPackage();
      String version = owner == null ? null : owner.getImplementationVersion();
      text.append(registry.providerOf(rule.meta().id()).orElse("?")).append('|').append(rule.meta()).append('|')
          .append(version).append('\n');
    }
    return Hashing.sha256(text.toString());
  }

  private Path base(LintRequest request) {
    Path base = request.baseDirectory();
    return base == null ? config.baseDirectory() : base.toAbsolutePath().normalize();
  }

  private static final class TypedErrors {

    private static final int SHOWN = 3;

    private final Map<Path, List<Finding>> byFile = new HashMap<>();
    private final List<String> first = new ArrayList<>();
    private int count;

    void collect(DiagnosticCollector<JavaFileObject> diagnostics, Map<URI, Path> byUri, Map<Path, String> sources) {
      for (Diagnostic<? extends JavaFileObject> diagnostic : diagnostics.getDiagnostics()) {
        if (diagnostic.getKind() != Diagnostic.Kind.ERROR) {
          continue;
        }
        count++;
        Path file = diagnostic.getSource() == null ? null : byUri.get(diagnostic.getSource().toUri());
        String message = diagnostic.getMessage(Locale.ROOT).strip();
        int newline = message.indexOf('\n');
        if (newline >= 0) {
          message = message.substring(0, newline).strip();
        }
        if (file == null) {
          if (first.size() < SHOWN) {
            first.add(message);
          }
          continue;
        }
        String source = sources.get(file);
        int start = clamp(diagnostic.getStartPosition() >= 0 ? diagnostic.getStartPosition()
            : Math.max(diagnostic.getPosition(), 0), source.length());
        int end = Math.max(start, clamp(diagnostic.getEndPosition(), source.length()));
        LineIndex lines = LineIndex.of(source);
        SourceRange range = SourceRange.of(lines, start, end);
        if (first.size() < SHOWN) {
          first.add(file.getFileName() + ":" + range.startLine() + ": " + message);
        }
        byFile.computeIfAbsent(file, _ -> new ArrayList<>()).add(new Finding(EngineRules.TYPED_ERRORS, Level.INFO,
            "The compiler could not fully resolve this, so typed rules may be incomplete here: " + message, file,
            range));
      }
    }

    List<Finding> findings(Path file, Level level) {
      List<Finding> list = byFile.get(file);
      if (list == null || !level.enabled()) {
        return List.of();
      }
      List<Finding> out = new ArrayList<>(list.size());
      for (Finding finding : list) {
        out.add(new Finding(finding.ruleId(), level, finding.message(), file, finding.range()));
      }
      return out;
    }

    void note(List<String> notes) {
      if (count > 0) {
        notes.add("The compiler reported " + Plurals.count(count, "error") + " while attributing the "
            + "sources, so typed results may be incomplete. First: " + String.join("; ", first) + ".");
      }
    }
  }

  private static final class SourceFile extends SimpleJavaFileObject {

    private final String text;

    SourceFile(Path path, String text) {
      super(path.toUri(), Kind.SOURCE);
      this.text = text;
    }

    @Override
    public CharSequence getCharContent(boolean ignoreEncodingErrors) {
      return text;
    }
  }
}
