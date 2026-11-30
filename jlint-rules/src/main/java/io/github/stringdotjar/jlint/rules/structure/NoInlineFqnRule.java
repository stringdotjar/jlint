/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.structure;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.PackageTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeParameterTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreeScanner;
import io.github.stringdotjar.jlint.api.Category;
import io.github.stringdotjar.jlint.api.CodeExample;
import io.github.stringdotjar.jlint.api.FileCheck;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.Rule;
import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.RuleMeta;
import io.github.stringdotjar.jlint.api.TextEdit;
import io.github.stringdotjar.jlint.api.Tier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Reports fully qualified type names written in code where a normal import would do.
 *
 * <p>Writing {@code java.util.List} at every use is like spelling out a person's full postal address each time you
 * mention them: an import at the top says it once. The rule finds names made of at least two lowercase package parts
 * followed by a capitalized type name, such as {@code java.util.List} or {@code org.example.Util}. It leaves a name
 * alone when shortening it could change what the file means: when the file declares or already imports a different
 * type with the same simple name, when the simple name is already used without an import, when two different
 * qualified names would shorten to the same simple name, when the first part is the name of a variable declared in
 * the file, or when the simple name is one of the common {@code java.lang} types. Imports, the package declaration
 * and {@code package-info.java} files are never touched.
 *
 * <p>The fix shortens the name and adds the import in sorted order among the other imports, unless the type is in
 * {@code java.lang}, in the file's own package, or already imported. A name like {@code java.util.Map.Entry} is
 * shortened to {@code Map.Entry}. A syntax-only check cannot tell a package from a field, so names with a single
 * package part (such as {@code util.Helper}) are not reported.
 */
public final class NoInlineFqnRule implements Rule {

  /** The id of this rule. */
  public static final String ID = "no-inline-fqn";

  private static final Pattern PACKAGE_PART = Pattern.compile("[a-z][a-z0-9_]*");

  private static final Set<String> LANG_TYPES = Set.of("String", "Object", "Integer", "Long", "Short", "Byte",
      "Character", "Boolean", "Double", "Float", "Number", "Math", "System", "Thread", "Runnable", "Exception",
      "Error", "Throwable", "RuntimeException", "Class", "Record", "Enum", "Override", "Deprecated", "Iterable",
      "Comparable", "Void", "StringBuilder", "Process", "Package", "Module", "SafeVarargs",
      "FunctionalInterface", "AutoCloseable", "CharSequence", "Cloneable", "StackWalker", "Appendable");

  private static final RuleMeta META = RuleMeta.builder(ID)
      .category(Category.STRUCTURE)
      .fixable()
      .tier(Tier.SYNTAX)
      .level(Level.INFO)
      .summary("Reports fully qualified type names in code where an import would be clearer.")
      .description("""
          A name such as java.util.List written in the middle of code is noisy; an import states it once. The rule \
          reports qualified names (two or more lowercase package parts followed by a type) unless the shortened \
          name could mean something else in the file. The fix shortens the name and adds the import in sorted \
          position. Recommended reports it as information; strict fails the build.""")
      .example(CodeExample.good("""
          import java.util.List;

          class Names {

            List<String> list;
          }
          """))
      .example(CodeExample.bad("""
          class Names {

            java.util.List<String> list;
          }
          """, "Import java.util.List and write List."))
      .build();

  /** Creates the rule. */
  public NoInlineFqnRule() {}

  @Override
  public RuleMeta meta() {
    return META;
  }

  @Override
  public @Nullable FileCheck start(RuleContext ctx) {
    String file = ctx.file().getFileName().toString();
    if (file.equals("package-info.java") || file.equals("module-info.java")) {
      return null;
    }
    return new FileCheck() {
      @Override
      public void finish() {
        new Analysis(ctx).run();
      }
    };
  }

  private static final class Analysis {

    private final RuleContext ctx;
    private final CompilationUnitTree unit;
    private final Chunks chunks;
    private final Map<String, Set<String>> imports = new HashMap<>();
    private final Set<String> declaredTypes = new HashSet<>();
    private final Set<String> declaredVariables = new HashSet<>();
    private final Set<String> usedSimple = new HashSet<>();
    private final Map<String, Set<String>> matchedNames = new HashMap<>();
    private final List<ExpressionTree> matches = new ArrayList<>();

    Analysis(RuleContext ctx) {
      this.ctx = ctx;
      this.unit = ctx.compilationUnit();
      this.chunks = new Chunks(ctx);
    }

    void run() {
      for (ImportTree imported : unit.getImports()) {
        String name = imported.getQualifiedIdentifier().toString();
        String simple = name.substring(name.lastIndexOf('.') + 1);
        if (!simple.equals("*")) {
          imports.computeIfAbsent(simple, _ -> new HashSet<>()).add(imported.isStatic() ? "static " + name : name);
        }
      }
      new TreeScanner<Void, Void>() {
        @Override
        public Void visitImport(ImportTree node, Void unused) {
          return null;
        }

        @Override
        public Void visitPackage(PackageTree node, Void unused) {
          return null;
        }

        @Override
        public Void visitClass(ClassTree node, Void unused) {
          declaredTypes.add(node.getSimpleName().toString());
          return super.visitClass(node, unused);
        }

        @Override
        public Void visitTypeParameter(TypeParameterTree node, Void unused) {
          declaredTypes.add(node.getName().toString());
          return super.visitTypeParameter(node, unused);
        }

        @Override
        public Void visitVariable(VariableTree node, Void unused) {
          declaredVariables.add(node.getName().toString());
          return super.visitVariable(node, unused);
        }

        @Override
        public Void visitIdentifier(IdentifierTree node, Void unused) {
          usedSimple.add(node.getName().toString());
          return null;
        }

        @Override
        public Void visitMemberSelect(MemberSelectTree node, Void unused) {
          String qualified = qualifiedName(node);
          if (qualified != null) {
            matches.add(node);
            matchedNames.computeIfAbsent(node.getIdentifier().toString(), _ -> new HashSet<>()).add(qualified);
            return null;
          }
          return super.visitMemberSelect(node, unused);
        }
      }.scan(unit, null);
      for (ExpressionTree match : matches) {
        check((MemberSelectTree) match);
      }
    }

    private @Nullable String qualifiedName(MemberSelectTree node) {
      String simple = node.getIdentifier().toString();
      if (simple.isEmpty() || !Character.isUpperCase(simple.charAt(0))) {
        return null;
      }
      List<String> parts = new ArrayList<>();
      ExpressionTree current = node.getExpression();
      while (current instanceof MemberSelectTree select) {
        parts.addFirst(select.getIdentifier().toString());
        current = select.getExpression();
      }
      if (!(current instanceof IdentifierTree root)) {
        return null;
      }
      parts.addFirst(root.getName().toString());
      if (parts.size() < 2 || declaredVariables.contains(parts.getFirst())) {
        return null;
      }
      for (String part : parts) {
        if (!PACKAGE_PART.matcher(part).matches()) {
          return null;
        }
      }
      return String.join(".", parts) + "." + simple;
    }

    private void check(MemberSelectTree node) {
      String simple = node.getIdentifier().toString();
      String qualified = qualifiedName(node);
      if (qualified == null) {
        return;
      }
      String pkg = qualified.substring(0, qualified.length() - simple.length() - 1);
      Set<String> imported = imports.getOrDefault(simple, Set.of());
      boolean alreadyImported = imported.contains(qualified);
      if (declaredTypes.contains(simple) || matchedNames.get(simple).size() > 1
          || !imported.isEmpty() && !(imported.size() == 1 && alreadyImported)
          || usedSimple.contains(simple) && !alreadyImported && !pkg.equals("java.lang")
          || LANG_TYPES.contains(simple) && !pkg.equals("java.lang")) {
        return;
      }
      List<TextEdit> edits = new ArrayList<>();
      edits.add(TextEdit.replace(ctx.startOf(node), ctx.endOf(node), simple));
      PackageTree declared = unit.getPackage();
      boolean samePackage = declared != null && declared.getPackageName().toString().equals(pkg);
      if (!alreadyImported && !pkg.equals("java.lang") && !samePackage) {
        edits.add(importEdit(qualified));
      }
      ctx.report("Import '" + qualified + "' instead of writing the full name.", node,
          new Fix("Import " + qualified + " and use the simple name.", edits));
    }

    private TextEdit importEdit(String qualified) {
      String text = "import " + qualified + ";";
      ImportTree lastPlain = null;
      for (ImportTree imported : unit.getImports()) {
        if (imported.isStatic()) {
          continue;
        }
        if (imported.getQualifiedIdentifier().toString().compareTo(qualified) > 0) {
          return TextEdit.insert(chunks.start(ctx.startOf(imported)), text + "\n");
        }
        lastPlain = imported;
      }
      if (lastPlain != null) {
        return TextEdit.insert(chunks.end(ctx.endOf(lastPlain)), "\n" + text);
      }
      List<? extends ImportTree> all = unit.getImports();
      if (!all.isEmpty()) {
        return TextEdit.insert(chunks.end(ctx.endOf(all.getLast())), "\n\n" + text);
      }
      PackageTree declared = unit.getPackage();
      if (declared != null) {
        int end = chunks.end(ctx.endOf(declared));
        return TextEdit.insert(end, "\n\n" + text);
      }
      List<? extends Tree> types = unit.getTypeDecls();
      int at = types.isEmpty() ? 0 : chunks.start(ctx.startOf(types.getFirst()));
      return TextEdit.insert(at, text + "\n\n");
    }
  }
}
