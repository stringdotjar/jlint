/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.typed;

import com.sun.source.tree.ImportTree;
import com.sun.source.util.TreePath;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Glob;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.OptionProblem;
import io.github.stringdotjar.jlint.api.OptionSpec;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.RuleOptions;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import org.jspecify.annotations.Nullable;

/**
 * Bans the use of chosen types, methods, constructors and fields, matched by what the compiler resolves.
 *
 * <p>Unlike a text search, this rule knows which method a call really invokes. Banning {@code java.util.List#getFirst}
 * reports {@code list.getFirst()} on a {@code List}, on an {@code ArrayList} and on any interface or class that
 * inherits or overrides the method, and it ignores an unrelated method that happens to share the name. It needs
 * typed analysis, so it only runs when typed analysis is enabled.
 *
 * <p>Each entry of the {@code apis} option is one of:
 *
 * <ul>
 *   <li>a type, such as {@code java.util.Optional}, which bans every use of the type;
 *   <li>a package, such as {@code java.lang.foreign} or {@code java.lang.foreign.*} (every type of that package, not
 *       of its subpackages) or {@code java.lang.foreign.**} (the package and its subpackages);
 *   <li>a member, such as {@code java.util.List#getFirst} (any overload), a field such as
 *       {@code java.lang.System#out}, or a constructor written as {@code java.util.ArrayList#<init>};
 *   <li>a member with a descriptor, such as {@code java.lang.String#repeat(int)}, which only bans that overload. The
 *       descriptor lists fully qualified erased parameter types, and arrays are written with {@code []}.
 * </ul>
 *
 * <p>Reported are method calls, method references, constructor calls, field accesses, uses of a banned type and static
 * imports (at the import and at each use). Plain imports of a banned type are not reported, because every use is, but imports of the types of a banned
 * package (including imports on demand) are.
 * Entries that name a type or member the compiler cannot find are ignored, and the run reports a note that names
 * each of them once, so a typo does not go unnoticed. The note is not a finding, so it never fails the run.
 *
 * <p>Different parts of a project often need different bans, for example Android code must avoid newer APIs. Do that
 * with configuration {@code overrides}, which apply a rule configuration to some paths only.
 *
 * <pre>{@code
 * rules:
 *   banned-apis:
 *     level: error
 *     apis: ["java.util.List#getFirst"]
 * overrides:
 *   - paths: ["src/test/**"]
 *     rules:
 *       banned-apis: off
 * }</pre>
 */
public final class BannedApisRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "banned-apis";

  private static final Map<String, Object> EXAMPLE_OPTIONS = Map.of("apis", List.of("java.util.List#getFirst"));

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.CORRECTNESS)
      .tier(Tier.TYPED)
      .level(Level.OFF)
      .summary("Bans the types, methods, constructors and fields listed in the apis option.")
      .description("""
          Reports every use of the APIs listed in the apis option. An entry is a type (java.util.Optional), a \
          package (java.lang.foreign or java.lang.foreign.* for the types of that package, java.lang.foreign.** \
          to include subpackages), a member (java.util.List#getFirst for any overload, java.lang.System#out for a \
          field, java.util.ArrayList#<init> for constructors) or a member with a descriptor of fully qualified erased \
          parameter types (java.lang.String#repeat(int)). Entries are matched by what the compiler resolves, so a \
          banned method is found through inheritance: java.util.List#getFirst also matches calls on an ArrayList \
          and on interfaces that extend List, but not an unrelated method with the same name. Method calls, method \
          references, constructor calls, field accesses, uses of a banned type and static imports are reported. \
          Nothing is banned by default. To ban different APIs in different parts of a project, set the option in \
          the overrides section of the configuration for those paths. This rule is typed, so it only runs when \
          typed analysis is enabled. Files that match a glob of the allow-in option are skipped.""")
      .option(OptionSpec.stringList("apis", List.of(), """
          The banned APIs: types such as "java.util.Optional", packages such as "java.lang.foreign", \
          "java.lang.foreign.*" or "java.lang.foreign.**" (with subpackages), members such as "java.util.List#getFirst" or \
          "java.lang.System#out", constructors such as "java.util.ArrayList#<init>", and members with a \
          descriptor such as "java.lang.String#repeat(int)"."""))
      .option(OptionSpec.string("message", "The API '{api}' is banned here.", """
          The message of each finding. The text {api} is replaced by the entry of the apis option that matched."""))
      .option(OptionSpec.stringList("allow-in", List.of(), """
          Globs of file paths where the banned APIs may be used, such as "src/test/**". A glob matches the whole \
          path or any trailing part of it. Supported are * (no slash), ** (any path) and ?."""))
      .example(CodeExample.good("""
          import java.util.List;

          class Names {

            String first(List<String> names) {
              return names.get(0);
            }
          }
          """, "get(int) is a different method.").with(EXAMPLE_OPTIONS))
      .example(CodeExample.bad("""
          import java.util.ArrayList;

          class Names {

            String first(ArrayList<String> names) {
              return names.getFirst();
            }
          }
          """, "The call on an ArrayList is reported.").with(EXAMPLE_OPTIONS))
      .build();

  /** Creates the rule. */
  public BannedApisRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public List<OptionProblem> validate(RuleOptions options) {
    List<OptionProblem> problems = new ArrayList<>();
    for (String entry : options.stringList("apis")) {
      String problem = ApiSet.syntaxProblem(entry);
      if (problem != null) {
        problems.add(new OptionProblem("apis", "Option 'apis' of rule '" + ID + "' lists '" + entry + "', which "
            + problem));
      }
    }
    problems.addAll(OptionProblem.invalidGlobs("allow-in", options.stringList("allow-in")));
    return problems;
  }

  @Override
  public @Nullable FileCheck start(RuleContext ctx) {
    List<String> apis = ctx.options().stringList("apis");
    if (apis.isEmpty() || !ctx.typed() || ctx.elements().isEmpty() || ctx.types().isEmpty()) {
      return null;
    }
    if (Glob.matchesAny(ctx.options().stringList("allow-in"), ctx.file())) {
      return null;
    }
    ApiSet set = new ApiSet(apis, ctx.elements().get(), ctx.types().get());
    for (String entry : set.unmatched()) {
      ctx.note("Rule '" + ID + "' ignores the entry '" + entry + "' of its apis option, because the compiler "
          + "cannot resolve it. Check the spelling, and that the class path has the type.");
    }
    return set.isEmpty() ? null : new Check(ctx, set, ctx.options().string("message"));
  }

  private static final class Check extends UseCheck {

    private final ApiSet set;
    private final String message;

    Check(RuleContext ctx, ApiSet set, String message) {
      super(ctx);
      this.set = set;
      this.message = message;
    }

    @Override
    boolean interested(CharSequence simpleName) {
      return set.mentions(simpleName);
    }

    @Override
    void use(Element used, Supplier<@Nullable TypeMirror> receiver, TreePath path) {
      String entry = set.match(used, receiver);
      if (entry != null) {
        report(message.replace("{api}", entry), path);
      }
    }

    @Override
    void typeImport(Element imported, ImportTree tree) {
      String entry = set.matchImport(imported);
      if (entry != null) {
        ctx.report(message.replace("{api}", entry), tree);
      }
    }

    @Override
    void staticImport(TypeElement owner, String name, ImportTree tree) {
      String entry = set.matchStaticImport(owner, name);
      if (entry != null) {
        ctx.report(message.replace("{api}", entry), tree);
      }
    }
  }
}
