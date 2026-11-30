/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.PrimitiveTypeTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreeScanner;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionException;
import io.github.stringdotjar.jlint.api.OptionProblem;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.lang.model.element.Modifier;
import org.jspecify.annotations.Nullable;

/**
 * Checks that the fields of a type are grouped by memory layout, then by access.
 *
 * <p>Think of packing a suitcase: big items go in first and small gaps get filled afterwards. The JVM lays out an
 * object in a similar way, and it wastes less space when the widest fields come first. Listing fields from the widest
 * type to the narrowest also makes a class easy to scan.
 *
 * <p>Every field gets a sort key made of up to four parts, and the option {@code sort-by} says which parts count and
 * in which order they are compared. The default is {@code [static, tier, access]}:
 *
 * <ol>
 *   <li>{@code static}: static fields come before instance fields (fields of an interface are static).
 *   <li>{@code tier}: the fields are ordered by the position of their type in the option {@code tiers}.
 *   <li>{@code access}: the fields are ordered by the position of their access level in {@code modifier-order}.
 *   <li>{@code final}: final fields come before non-final ones (not part of the default).
 * </ol>
 *
 * <p>The options {@code static-sort-by} and {@code instance-sort-by} let the static group and the instance group use
 * different keys. They take the same keys as {@code sort-by} except {@code static}, and they only apply when
 * {@code sort-by} contains {@code static}, because that key is what splits the fields into the two groups. When one
 * is not set (or is empty) it falls back to {@code sort-by} without {@code static}, so existing configurations behave
 * exactly as before. For example, {@code static-sort-by: [access, tier]} with {@code instance-sort-by: [tier, access]}
 * orders static fields by access and then by tier, and instance fields by tier and then by access.
 *
 * <p>Fields that compare equal keep their source order. Enum constants and record components are not fields the
 * author can move, so they are ignored.
 *
 * <p>The fix moves each field, together with the comments directly above it and a comment on its last line, into the
 * right slot. A slot is the place a field occupied before, so methods and blank lines between fields stay where they
 * are.
 *
 * <p>Moving a field can change what the program does, because fields are initialized from top to bottom. An
 * initializer that calls a method or creates an object may read or write other fields without naming them (think of a
 * constructor that adds the new object to a registry held in another field), so the rule never reorders such a field
 * relative to another field that can be affected. A field is <em>active</em> when its initializer contains a method
 * call, an object creation, a lambda, an array with active elements or a reference to a field that is not a
 * compile-time constant. Inside the static group and inside the instance group, an active field keeps its position
 * relative to every other field except those without an initializer and final fields set to a compile-time
 * constant, because nothing can observe those. Fields whose initializers are only literals, constants, operators,
 * {@code null}, class literals or arrays of those can be moved freely, as long as no initializer uses a field that
 * would end up after it.
 *
 * <p>The rule still reports a field that is out of place when its fix would break one of those guarantees, or when an
 * initializer block sits between the fields, but then it offers no fix and says why in the message.
 */
public final class FieldLayoutRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "field-layout";

  private static final List<String> DEFAULT_TIERS =
      List.of("long, double", "int, float, reference", "short, char", "boolean, byte");

  private static final List<String> DEFAULT_ACCESS = List.of("public", "protected", "package", "private");

  private static final List<String> DEFAULT_SORT = List.of("static", "tier", "access");

  private static final Set<String> TYPE_NAMES =
      Set.of("boolean", "byte", "short", "char", "int", "long", "float", "double", "reference");

  private static final Set<String> SORT_KEYS = Set.of("static", "tier", "access", "final");

  private static final Map<String, Object> EXAMPLE_OPTIONS =
      Map.of("static-sort-by", List.of("access", "tier"), "instance-sort-by", List.of("tier", "access"));

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STRUCTURE)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.OFF)
      .summary("Requires the fields of a type to be grouped by memory layout, then by access.")
      .description("""
          Fields are sorted by a key. With the default sort-by of static, tier, access, static fields come first, \
          then fields are grouped by memory tier (wide types first, so objects pack tightly), and fields of one \
          tier are ordered by access (public, protected, package-private, private). Fields with an equal key keep \
          their source order. The rule is opinionated, so the presets leave it off. It reports the first field that \
          is out of place and offers a fix that reorders the fields together with their comments. The fix is only \
          offered when it cannot change the order in which initializers run: a field whose initializer calls a \
          method, creates an object, uses a lambda or reads a non-constant field keeps its position relative to \
          every other field that has an initializer, a field's initializer must not use a field that would move \
          behind it, and no initializer block may sit between the fields. Otherwise the finding says why there is \
          no fix. The options static-sort-by and instance-sort-by give the static and instance groups their own key order.""")
      .option(OptionSpec.stringList("tiers", DEFAULT_TIERS, """
          The memory tiers from first to last. Each entry is one tier, written as a comma separated list of \
          primitive type names; the word "reference" stands for every non-primitive type, arrays included. Types \
          that are not listed come after the last tier."""))
      .option(OptionSpec.stringList("modifier-order", DEFAULT_ACCESS, """
          The access levels from first to last: public, protected, package (no modifier) and private. Levels \
          that are not listed come last."""))
      .option(OptionSpec.stringList("sort-by", DEFAULT_SORT, """
          The parts of the sort key from most to least important: static (static fields first), tier, access and \
          final (final fields first). Parts that are not listed are ignored."""))
      .option(OptionSpec.stringList("static-sort-by", List.of(), """
          The sort key parts used inside the group of static fields, from most to least important: tier, access \
          and final. When empty, the parts of sort-by are used. Needs static in sort-by."""))
      .option(OptionSpec.stringList("instance-sort-by", List.of(), """
          The sort key parts used inside the group of instance fields, from most to least important: tier, access \
          and final. When empty, the parts of sort-by are used. Needs static in sort-by."""))
      .example(CodeExample.good("""
          class Particle {

            static final int LIMIT = 10;

            long born;
            double speed;
            int id;
            String name;
            boolean alive;
          }
          """))
      .example(CodeExample.bad("""
          class Particle {

            boolean alive;
            long born;
          }
          """, "The long field is wider than the boolean field, so it should come first."))
      .example(CodeExample.bad("""
          class Particle {

            int id;
            static final int LIMIT = 10;
          }
          """, "Static fields come before instance fields."))
      .example(CodeExample.bad("""
          class Particle {

            public static byte mode;
            private static int count;
          }
          """, "By default the int field comes first, because tier is compared before access."))
      .example(CodeExample.good("""
          class Particle {

            public static byte mode;
            private static int count;

            private long born;
            public int id;
          }
          """, "Static fields are ordered by access first, instance fields by tier first.")
          .with(EXAMPLE_OPTIONS))
      .example(CodeExample.bad("""
          class Particle {

            public int id;
            private long born;
          }
          """, "The long field has the wider tier, so it must come before the int field.")
          .with(EXAMPLE_OPTIONS))
      .build();

  /** Creates the rule. */
  public FieldLayoutRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public List<OptionProblem> validate(RuleOptions options) {
    return OptionProblem.collect(() -> parse(options));
  }

  @Override
  public FileCheck start(RuleContext ctx) {
    Layout layout = parse(ctx.options());
    return new Check(ctx, new Chunks(ctx), layout.tiers(), layout.tierCount(), layout.access(),
        layout.accessCount(), layout.sortBy(), layout.staticKeys(), layout.instanceKeys());
  }

  private static Layout parse(RuleOptions options) {
    Map<String, Integer> tiers = new HashMap<>();
    List<String> tierOption = options.stringList("tiers");
    for (int i = 0; i < tierOption.size(); i++) {
      for (String raw : tierOption.get(i).split("[,\\s]+")) {
        String name = raw.strip().toLowerCase(Locale.ROOT);
        if (name.isEmpty()) {
          continue;
        }
        if (!TYPE_NAMES.contains(name)) {
          throw new OptionException("tiers", "Option 'tiers' of rule '" + ID + "' lists '" + name
              + "', which is not a primitive type or 'reference'.");
        }
        if (tiers.put(name, i) != null) {
          throw new OptionException("tiers", "Option 'tiers' of rule '" + ID + "' lists '" + name + "' twice.");
        }
      }
    }
    Map<String, Integer> access = new HashMap<>();
    List<String> accessOption = options.stringList("modifier-order");
    for (int i = 0; i < accessOption.size(); i++) {
      String name = accessOption.get(i);
      if (!DEFAULT_ACCESS.contains(name)) {
        throw new OptionException("modifier-order", "Option 'modifier-order' of rule '" + ID + "' lists '" + name
            + "'. Use one of " + DEFAULT_ACCESS + ".");
      }
      if (access.put(name, i) != null) {
        throw new OptionException("modifier-order", "Option 'modifier-order' of rule '" + ID + "' lists '" + name + "' twice.");
      }
    }
    List<String> sortBy = options.stringList("sort-by");
    validateKeys("sort-by", sortBy, true);
    List<String> staticKeys = options.stringList("static-sort-by");
    List<String> instanceKeys = options.stringList("instance-sort-by");
    validateKeys("static-sort-by", staticKeys, false);
    validateKeys("instance-sort-by", instanceKeys, false);
    if (!sortBy.contains("static")) {
      if (!staticKeys.isEmpty()) {
        throw new OptionException("static-sort-by", "Option 'static-sort-by' of rule '" + ID
            + "' needs 'static' in option 'sort-by'.");
      }
      if (!instanceKeys.isEmpty()) {
        throw new OptionException("instance-sort-by", "Option 'instance-sort-by' of rule '" + ID
            + "' needs 'static' in option 'sort-by'.");
      }
    }
    List<String> derived = sortBy.stream().filter(key -> !key.equals("static")).toList();
    return new Layout(tiers, tierOption.size(), access, accessOption.size(), sortBy,
        staticKeys.isEmpty() ? derived : staticKeys, instanceKeys.isEmpty() ? derived : instanceKeys);
  }

  private static void validateKeys(String option, List<String> keys, boolean allowStatic) {
    Set<String> seen = new HashSet<>();
    for (String key : keys) {
      if (!SORT_KEYS.contains(key)) {
        throw new OptionException(option, "Option '" + option + "' of rule '" + ID + "' lists '" + key
            + "'. Use " + (allowStatic ? "static, " : "") + "tier, access or final.");
      }
      if (!allowStatic && key.equals("static")) {
        throw new OptionException(option, "Option '" + option + "' of rule '" + ID
            + "' cannot list 'static'. Put it in option 'sort-by' instead.");
      }
      if (!seen.add(key)) {
        throw new OptionException(option, "Option '" + option + "' of rule '" + ID + "' lists '" + key + "' twice.");
      }
    }
  }

  private static final class Unit {

    private final List<VariableTree> variables = new ArrayList<>();
    private final Set<String> names = new HashSet<>();
    private final Set<String> used = new HashSet<>();
    private final VariableTree first;
    private final int memberStart;
    private final int tier;
    private final int access;
    private Initializers.Level level = Initializers.Level.INERT;
    private int memberEnd;
    private final boolean isStatic;
    private final boolean isFinal;

    Unit(VariableTree first, int memberStart, ClassTree type, Check check, Initializers initializers) {
      this.first = first;
      this.memberStart = memberStart;
      this.tier = check.tierOf(first);
      this.access = check.accessOf(first, type);
      Set<Modifier> flags = first.getModifiers().getFlags();
      this.isStatic = flags.contains(Modifier.STATIC) || Members.isInterfaceLike(type);
      this.isFinal = flags.contains(Modifier.FINAL) || Members.isInterfaceLike(type);
      add(first, initializers);
    }

    void add(VariableTree variable, Initializers initializers) {
      Initializers.Level own = initializers.levelOf(variable);
      level = own.compareTo(level) > 0 ? own : level;
      variables.add(variable);
      names.add(variable.getName().toString());
      if (variable.getInitializer() != null) {
        new TreeScanner<Void, Void>() {
          @Override
          public Void visitIdentifier(IdentifierTree node, Void unused) {
            used.add(node.getName().toString());
            return null;
          }
        }.scan(variable.getInitializer(), null);
      }
    }

    boolean pinnedWith(Unit other) {
      return isStatic == other.isStatic && (level == Initializers.Level.ACTIVE && other.level != Initializers.Level.INERT
          || other.level == Initializers.Level.ACTIVE && level != Initializers.Level.INERT);
    }

    String name() {
      return first.getName().toString();
    }

    boolean uses(Unit other) {
      for (String name : other.names) {
        if (used.contains(name)) {
          return true;
        }
      }
      return false;
    }

    int chunkEnd(Chunks chunks) {
      return chunks.end(memberEnd);
    }
  }

  private static final class Check implements FileCheck {

    private final RuleContext ctx;
    private final Chunks chunks;
    private final Map<String, Integer> tiers;
    private final Map<String, Integer> access;
    private final List<String> sortBy;
    private final List<String> staticKeys;
    private final List<String> instanceKeys;
    private final int tierCount;
    private final int accessCount;

    Check(RuleContext ctx, Chunks chunks, Map<String, Integer> tiers, int tierCount, Map<String, Integer> access,
        int accessCount, List<String> sortBy, List<String> staticKeys, List<String> instanceKeys) {
      this.ctx = ctx;
      this.chunks = chunks;
      this.tiers = tiers;
      this.tierCount = tierCount;
      this.access = access;
      this.accessCount = accessCount;
      this.sortBy = sortBy;
      this.staticKeys = staticKeys;
      this.instanceKeys = instanceKeys;
    }

    @Override
    public Set<Tree.Kind> kinds() {
      return Members.TYPES;
    }

    @Override
    public void enter(TreePath path) {
      ClassTree type = (ClassTree) path.getLeaf();
      List<Unit> units = new ArrayList<>();
      Initializers initializers = new Initializers(type);
      Unit last = null;
      int lastIndex = -2;
      List<? extends Tree> members = type.getMembers();
      for (int i = 0; i < members.size(); i++) {
        if (!Members.isField(ctx, members.get(i), type)) {
          continue;
        }
        VariableTree variable = (VariableTree) members.get(i);
        int start = ctx.startOf(variable);
        if (last != null && lastIndex == i - 1 && last.memberStart == start) {
          last.add(variable, initializers);
        } else {
          last = new Unit(variable, start, type, this, initializers);
          units.add(last);
        }
        last.memberEnd = semicolonEnd(ctx.endOf(variable));
        lastIndex = i;
      }
      if (units.size() < 2) {
        return;
      }
      Unit max = units.getFirst();
      Unit culprit = null;
      Unit offender = null;
      for (Unit unit : units) {
        if (compare(unit, max) < 0) {
          if (culprit == null) {
            culprit = unit;
            offender = max;
          }
        } else {
          max = unit;
        }
      }
      if (culprit == null || offender == null) {
        return;
      }
      String message = "Field '" + culprit.name() + "' should come before field '" + offender.name() + "'.";
      List<Unit> sorted = new ArrayList<>(units);
      sorted.sort(this::compare);
      String blocker = blocker(type, units, sorted);
      if (blocker != null) {
        ctx.report(message + " No fix is offered, because " + blocker, culprit.first);
      } else {
        ctx.report(message, culprit.first, fix(units, sorted));
      }
    }

    private @Nullable String blocker(ClassTree type, List<Unit> units, List<Unit> sorted) {
      int from = units.getFirst().memberStart;
      int to = units.getLast().memberEnd;
      for (Tree member : type.getMembers()) {
        if (member instanceof BlockTree block && ctx.startOf(block) > from && ctx.startOf(block) < to) {
          return "an initializer block sits between the fields.";
        }
      }
      for (int i = 0; i < units.size(); i++) {
        for (int j = i + 1; j < units.size(); j++) {
          Unit early = units.get(i);
          Unit late = units.get(j);
          boolean inverted = sorted.indexOf(early) > sorted.indexOf(late);
          if (inverted && late.uses(early)) {
            return "the initializer of '" + late.name() + "' uses '" + early.name() + "', which would end up after it.";
          }
          if (inverted && late.pinnedWith(early)) {
            return "the initializers of '" + early.name() + "' and '" + late.name() + "' may depend on each other "
                + "(a method call, an object creation or a non-constant field), so their order must stay.";
          }
        }
      }
      return null;
    }

    private Fix fix(List<Unit> units, List<Unit> sorted) {
      String source = ctx.source();
      List<TextEdit> edits = new ArrayList<>();
      for (int i = 0; i < units.size(); i++) {
        Unit slot = units.get(i);
        Unit moved = sorted.get(i);
        if (slot != moved) {
          edits.add(TextEdit.replace(chunks.start(slot.memberStart), slot.chunkEnd(chunks), source.substring(
              chunks.start(moved.memberStart), moved.chunkEnd(chunks))));
        }
      }
      return new Fix("Reorder the fields by memory layout and access.", edits);
    }

    private int semicolonEnd(int end) {
      String source = ctx.source();
      int p = end;
      while (p < source.length() && (source.charAt(p) == ' ' || source.charAt(p) == '\t')) {
        p++;
      }
      return p < source.length() && source.charAt(p) == ';' ? p + 1 : end;
    }

    int compare(Unit a, Unit b) {
      for (String key : sortBy) {
        if (key.equals("static")) {
          int result = Boolean.compare(!a.isStatic, !b.isStatic);
          if (result != 0) {
            return result;
          }
          return compareKeys(a.isStatic ? staticKeys : instanceKeys, a, b);
        }
        int result = compareKey(key, a, b);
        if (result != 0) {
          return result;
        }
      }
      return 0;
    }

    private int compareKeys(List<String> keys, Unit a, Unit b) {
      for (String key : keys) {
        int result = compareKey(key, a, b);
        if (result != 0) {
          return result;
        }
      }
      return 0;
    }

    private int compareKey(String key, Unit a, Unit b) {
      return switch (key) {
        case "final" -> Boolean.compare(!a.isFinal, !b.isFinal);
        case "tier" -> Integer.compare(a.tier, b.tier);
        default -> Integer.compare(a.access, b.access);
      };
    }

    int tierOf(VariableTree variable) {
      String name = variable.getType() instanceof PrimitiveTypeTree primitive
          ? primitive.getPrimitiveTypeKind().name().toLowerCase(Locale.ROOT) : "reference";
      return tiers.getOrDefault(name, tierCount);
    }

    int accessOf(VariableTree variable, ClassTree type) {
      Set<Modifier> flags = variable.getModifiers().getFlags();
      String name;
      if (flags.contains(Modifier.PUBLIC) || Members.isInterfaceLike(type)) {
        name = "public";
      } else if (flags.contains(Modifier.PROTECTED)) {
        name = "protected";
      } else if (flags.contains(Modifier.PRIVATE)) {
        name = "private";
      } else {
        name = "package";
      }
      return access.getOrDefault(name, accessCount);
    }
  }

  private record Layout(Map<String, Integer> tiers, int tierCount, Map<String, Integer> access, int accessCount,
      List<String> sortBy, List<String> staticKeys, List<String> instanceKeys) {}
}
