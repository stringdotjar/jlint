/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import io.github.stringdotjar.jlint.api.CommentScanner;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.LineIndex;
import io.github.stringdotjar.jlint.api.LintSettings;
import io.github.stringdotjar.jlint.api.Prose;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.RuleRegistry;
import io.github.stringdotjar.jlint.api.SourceComment;
import io.github.stringdotjar.jlint.api.SourceRange;
import io.github.stringdotjar.jlint.api.Tier;
import io.github.stringdotjar.jlint.config.RuleSettings;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import org.jspecify.annotations.Nullable;

/**
 * Runs every enabled rule over one parsed file with a single walk of the syntax tree.
 *
 * <p>The order is: start each rule, walk the tree once while handing nodes to the checks that asked for their kind,
 * finish each check, then apply suppressions and add the engine's own findings.
 */
final class FileRun {

  private final RuleRegistry registry;
  private final Path file;
  private final String source;
  private final CompilationUnitTree unit;
  private final DocTrees trees;
  private final Elements elements;
  private final Types types;
  private final RuleSettings settings;
  private final LintSettings lintSettings;
  private final ProseSource proseSource;
  private final LineIndex lines;
  private final List<Finding> raw = new ArrayList<>();
  private final List<String> notes = new ArrayList<>();
  private final List<Active> actives = new ArrayList<>();
  private final boolean typed;

  FileRun(RuleRegistry registry, Path file, String source, CompilationUnitTree unit, DocTrees trees, Elements elements,
      Types types, boolean typed, RuleSettings settings, LintSettings lintSettings, ProseSource proseSource) {
    this.registry = registry;
    this.file = file;
    this.source = source;
    this.unit = unit;
    this.trees = trees;
    this.elements = elements;
    this.types = types;
    this.typed = typed;
    this.settings = settings;
    this.lintSettings = lintSettings;
    this.proseSource = proseSource;
    this.lines = LineIndex.of(source);
  }

  Outcome run() {
    List<SourceComment> comments = CommentScanner.scan(source);
    List<Prose> prose = prose(comments);
    SourcePositions positions = trees.getSourcePositions();
    Set<String> started = new HashSet<>();
    for (Rule rule : registry.rules()) {
      RuleMeta meta = rule.meta();
      if (EngineRules.IDS.contains(meta.id())) {
        continue;
      }
      Level level = levelOf(meta);
      if (!level.enabled() || (meta.tier() == Tier.TYPED && !typed)) {
        continue;
      }
      Active active = new Active(meta, new Ctx(meta, level, optionsOf(meta), comments, prose, positions));
      try {
        active.check = rule.start(active.ctx);
      } catch (Exception | StackOverflowError e) {
        crash(active, e);
        continue;
      }
      started.add(meta.id());
      if (active.check != null) {
        actives.add(active);
      }
    }
    Suppressions suppressions = new Suppressions(this::knownRule);
    suppressions.scanComments(source, lines, comments);
    walk(positions, suppressions);
    for (Active active : actives) {
      if (!active.dead) {
        try {
          active.check.finish();
        } catch (Exception | StackOverflowError e) {
          crash(active, e);
        }
      }
    }
    return outcome(suppressions, started);
  }

  private boolean knownRule(String id) {
    return id.equals("all") || EngineRules.IDS.contains(id) || registry.rule(id).isPresent();
  }

  private List<Prose> prose(List<SourceComment> comments) {
    try {
      return proseSource.extract(file, source, comments);
    } catch (Exception e) {
      engine(EngineRules.RULE_CRASH, "Prose extraction failed: " + describe(e), 0, 0);
      return List.of();
    }
  }

  private Level levelOf(RuleMeta meta) {
    Level level = settings.levels().get(meta.id());
    return level == null ? meta.defaultLevel() : level;
  }

  private RuleOptions optionsOf(RuleMeta meta) {
    return settings.levels().containsKey(meta.id()) ? settings.options(meta.id()) : RuleOptions.defaults(meta);
  }

  private Level engineLevel(String id) {
    Level level = settings.levels().get(id);
    return level == null ? EngineRules.defaultLevel(id) : level;
  }

  private void engine(String id, String message, int start, int end) {
    Level level = engineLevel(id);
    if (level.enabled()) {
      raw.add(new Finding(id, level, message, file, SourceRange.of(lines, start, end)));
    }
  }

  private void crash(Active active, Throwable error) {
    active.dead = true;
    engine(EngineRules.RULE_CRASH, "Rule '" + active.meta.id() + "' crashed: " + describe(error), 0, 0);
  }

  private static String describe(Throwable error) {
    String message = error.getMessage();
    return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
  }

  private void walk(SourcePositions positions, Suppressions suppressions) {
    List<@Nullable List<Active>> buckets = new ArrayList<>(Collections.nCopies(Tree.Kind.values().length, null));
    for (Active active : actives) {
      Set<Tree.Kind> kinds;
      try {
        kinds = active.check.kinds();
      } catch (Exception | StackOverflowError e) {
        crash(active, e);
        continue;
      }
      for (Tree.Kind kind : kinds) {
        if (buckets.get(kind.ordinal()) == null) {
          buckets.set(kind.ordinal(), new ArrayList<>());
        }
        buckets.get(kind.ordinal()).add(active);
      }
    }
    Walker walker = new Walker(buckets, suppressions, positions);
    TreePath root = new TreePath(unit);
    walker.dispatch(root, true);
    walker.scan(root, null);
    walker.dispatch(root, false);
  }

  private Outcome outcome(Suppressions suppressions, Set<String> started) {
    for (Active active : actives) {
      if (active.dead) {
        started.remove(active.meta.id());
      }
    }
    List<Finding> kept = new ArrayList<>();
    int suppressed = 0;
    for (Finding finding : raw) {
      if (suppressions.suppresses(finding.ruleId(), finding.range().start())) {
        suppressed++;
      } else {
        kept.add(finding);
      }
    }
    raw.clear();
    for (Suppressions.Problem problem : suppressions.problems()) {
      engine(EngineRules.SUPPRESSION, problem.message(), problem.start(), problem.end());
    }
    for (Suppressions.Entry entry : suppressions.entries()) {
      boolean judged = entry.ruleId.equals("all") || EngineRules.IDS.contains(entry.ruleId)
          || started.contains(entry.ruleId);
      if (!entry.used && judged) {
        engine(EngineRules.UNUSED_SUPPRESSION, "The suppression of '" + entry.ruleId
            + "' did not match any finding; remove it.", entry.anchorStart, entry.anchorEnd);
      }
    }
    kept.addAll(raw);
    kept.sort(Finding.ORDER);
    return new Outcome(kept, suppressed, notes);
  }

  /**
   * The findings of one file after suppression.
   *
   * @param findings the remaining findings, sorted
   * @param suppressed how many findings suppressions hid
   * @param notes the remarks rules made about the run while checking the file; they are merged over all files
   */
  record Outcome(List<Finding> findings, int suppressed, List<String> notes) {

    Outcome(List<Finding> findings, int suppressed) {
      this(findings, suppressed, List.of());
    }
  }

  private static final class Active {

    final RuleMeta meta;
    final Ctx ctx;
    @Nullable FileCheck check;
    boolean dead;

    Active(RuleMeta meta, Ctx ctx) {
      this.meta = meta;
      this.ctx = ctx;
    }
  }

  private final class Walker extends TreePathScanner<Void, Void> {

    private final List<@Nullable List<Active>> buckets;
    private final Suppressions suppressions;
    private final SourcePositions positions;

    Walker(List<@Nullable List<Active>> buckets, Suppressions suppressions, SourcePositions positions) {
      this.buckets = buckets;
      this.suppressions = suppressions;
      this.positions = positions;
    }

    @Override
    public @Nullable Void scan(@Nullable Tree tree, @Nullable Void unused) {
      if (tree == null) {
        return null;
      }
      Tree.Kind kind = tree.getKind();
      boolean declaration = switch (kind) {
        case CLASS, INTERFACE, ENUM, ANNOTATION_TYPE, RECORD, METHOD, VARIABLE -> true;
        default -> false;
      };
      if (declaration) {
        suppressions.scanTree(tree, unit, positions);
      }
      List<Active> interested = buckets.get(kind.ordinal());
      if (interested == null) {
        return super.scan(tree, unused);
      }
      TreePath path = new TreePath(getCurrentPath(), tree);
      call(interested, path, true);
      super.scan(tree, unused);
      call(interested, path, false);
      return null;
    }

    void dispatch(TreePath root, boolean enter) {
      List<Active> interested = buckets.get(root.getLeaf().getKind().ordinal());
      if (interested != null) {
        call(interested, root, enter);
      }
    }

    private void call(List<Active> interested, TreePath path, boolean enter) {
      for (Active active : interested) {
        if (active.dead) {
          continue;
        }
        try {
          if (enter) {
            active.check.enter(path);
          } else {
            active.check.leave(path);
          }
        } catch (Exception | StackOverflowError e) {
          crash(active, e);
        }
      }
    }
  }

  private final class Ctx implements RuleContext {

    private final RuleMeta meta;
    private final Level level;
    private final RuleOptions options;
    private final List<SourceComment> comments;
    private final List<Prose> prose;
    private final SourcePositions positions;

    Ctx(RuleMeta meta, Level level, RuleOptions options, List<SourceComment> comments, List<Prose> prose,
        SourcePositions positions) {
      this.meta = meta;
      this.level = level;
      this.options = options;
      this.comments = comments;
      this.prose = prose;
      this.positions = positions;
    }

    @Override
    public RuleMeta meta() {
      return meta;
    }

    @Override
    public Path file() {
      return file;
    }

    @Override
    public String source() {
      return source;
    }

    @Override
    public LineIndex lines() {
      return lines;
    }

    @Override
    public CompilationUnitTree compilationUnit() {
      return unit;
    }

    @Override
    public SourcePositions positions() {
      return positions;
    }

    @Override
    public Optional<DocTrees> trees() {
      return Optional.of(trees);
    }

    @Override
    public Optional<Elements> elements() {
      return Optional.of(elements);
    }

    @Override
    public Optional<Types> types() {
      return Optional.of(types);
    }

    @Override
    public boolean typed() {
      return typed;
    }

    @Override
    public List<SourceComment> comments() {
      return comments;
    }

    @Override
    public List<Prose> prose() {
      return prose;
    }

    @Override
    public RuleOptions options() {
      return options;
    }

    @Override
    public Level level() {
      return level;
    }

    @Override
    public LintSettings settings() {
      return lintSettings;
    }

    @Override
    public void note(String message) {
      if (!message.isBlank() && !notes.contains(message)) {
        notes.add(message);
      }
    }

    @Override
    public void report(String message, int start, int end, @Nullable Fix fix) {
      if (start < 0 || end < start || end > source.length()) {
        throw new IllegalArgumentException("Range [" + start + ", " + end + ") is outside the source of length "
            + source.length() + ".");
      }
      raw.add(new Finding(meta.id(), level, message, file, SourceRange.of(lines, start, end), fix));
    }
  }
}
