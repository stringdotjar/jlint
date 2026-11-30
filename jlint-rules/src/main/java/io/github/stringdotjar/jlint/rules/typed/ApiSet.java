/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.typed;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import org.jspecify.annotations.Nullable;

/**
 * A set of API entries, resolved against the compilation, that can tell whether a used element is one of them.
 *
 * <p>An entry is written as a type ({@code java.util.Optional}), as a member of a type
 * ({@code java.util.List#getFirst}, any overload; {@code java.lang.Math#clamp}; a field such as
 * {@code java.lang.System#out}; a constructor as {@code java.util.ArrayList#<init>}), or as a member with a
 * descriptor ({@code java.lang.String#repeat(int)}). The descriptor lists the erased, fully qualified parameter types
 * separated by commas, and arrays are written with {@code []}.
 *
 * <p>An entry without a {@code #} that names a package instead of a type bans every type of that package: write
 * {@code java.lang.foreign} or {@code java.lang.foreign.*} for the types of that package only, and
 * {@code java.lang.foreign.**} for the package and all of its subpackages. A package entry matches every use of one of
 * its types, of a member of one of its types, and every import of one of its types. A name that is both a type and a
 * package is read as the type.
 *
 * <p>A member entry matches in three situations. The used method is the entry's method. The used method overrides
 * the entry's method (so {@code List#getFirst} also matches the {@code getFirst} of {@code ArrayList}). Or the entry
 * names a type that merely inherits the method, and the receiver of the use is an instance of that type (so
 * {@code java.util.HashSet#stream} matches calls on a {@code HashSet} but not on other collections).
 *
 * <p>Entries that name a type the compiler cannot find, or a member that none of the type's members fits, are
 * ignored, because there is nothing to match. {@link #unmatched()} lists them so the rule can tell the user.
 */
final class ApiSet {

  private final List<Target> targets = new ArrayList<>();
  private final List<PackageTarget> packages = new ArrayList<>();
  private final Set<String> names = new HashSet<>();
  private final List<String> unmatched = new ArrayList<>();
  private final Elements elements;
  private final Types types;

  ApiSet(List<String> entries, Elements elements, Types types) {
    this.elements = elements;
    this.types = types;
    for (String entry : entries) {
      PackageTarget pack = resolvePackage(entry.strip());
      if (pack != null) {
        packages.add(pack);
        continue;
      }
      Target target = resolve(entry.strip());
      if (target == null || target.members != null && target.members.isEmpty()) {
        if (!entry.isBlank()) {
          unmatched.add(entry.strip());
        }
        continue;
      }
      targets.add(target);
      names.add(target.name);
    }
  }

  static @Nullable String syntaxProblem(String entry) {
    String text = entry.strip();
    if (text.isEmpty()) {
      return null;
    }
    int hash = text.indexOf('#');
    if (hash == 0) {
      return "has no type before the '#'.";
    }
    if (hash < 0 && !validTypeOrPackage(text)) {
      return "is not a type or package name. Write a type such as java.util.Optional, or a package such as "
          + "java.lang.foreign, java.lang.foreign.* or java.lang.foreign.**.";
    }
    if (hash > 0 && text.substring(0, hash).contains("*")) {
      return "uses a wildcard before the '#'. Wildcards only work for whole packages, without a member.";
    }
    if (hash > 0) {
      String member = text.substring(hash + 1).strip();
      int open = member.indexOf('(');
      String name = open < 0 ? member : member.substring(0, open).strip();
      if (name.isEmpty()) {
        return "has no member name after the '#'.";
      }
      if (open >= 0 && !member.endsWith(")")) {
        return "has a descriptor that is not closed with ')'.";
      }
    }
    return null;
  }

  boolean isEmpty() {
    return targets.isEmpty() && packages.isEmpty();
  }

  boolean mentions(CharSequence simpleName) {
    return !packages.isEmpty() || names.contains(simpleName.toString());
  }

  @Nullable String matchImport(Element imported) {
    return matchPackage(imported);
  }

  @Nullable String match(Element used, Supplier<@Nullable TypeMirror> receiver) {
    String inPackage = matchPackage(used);
    if (inPackage != null) {
      return inPackage;
    }
    for (Target target : targets) {
      if (target.members == null) {
        if (used.equals(target.owner)) {
          return target.entry;
        }
        continue;
      }
      if (matchesMember(target, used, receiver)) {
        return target.entry;
      }
    }
    return null;
  }

  @Nullable String matchStaticImport(TypeElement owner, String name) {
    String inPackage = matchPackage(owner);
    if (inPackage != null) {
      return inPackage;
    }
    for (Target target : targets) {
      if (target.members == null || !target.name.equals(name)) {
        continue;
      }
      for (Element member : elements.getAllMembers(owner)) {
        if (member.getSimpleName().contentEquals(name) && matchesMember(target, member, owner::asType)) {
          return target.entry;
        }
      }
    }
    return null;
  }

  private @Nullable String matchPackage(Element used) {
    if (packages.isEmpty()) {
      return null;
    }
    String home = elements.getPackageOf(used).getQualifiedName().toString();
    for (PackageTarget target : packages) {
      if (home.equals(target.name) || target.deep && home.startsWith(target.name + ".")) {
        return target.entry;
      }
    }
    return null;
  }

  private static boolean validTypeOrPackage(String text) {
    String name = text;
    if (name.endsWith(".**")) {
      name = name.substring(0, name.length() - 3);
    } else if (name.endsWith(".*")) {
      name = name.substring(0, name.length() - 2);
    }
    if (name.isEmpty()) {
      return false;
    }
    for (String part : name.split("\\.", -1)) {
      if (part.isEmpty() || !Character.isJavaIdentifierStart(part.charAt(0))
          || !part.chars().allMatch(Character::isJavaIdentifierPart)) {
        return false;
      }
    }
    return true;
  }

  private @Nullable PackageTarget resolvePackage(String entry) {
    if (entry.isEmpty() || entry.indexOf('#') >= 0) {
      return null;
    }
    boolean deep = entry.endsWith(".**");
    boolean wild = deep || entry.endsWith(".*");
    String name = wild ? entry.substring(0, entry.length() - (deep ? 3 : 2)) : entry;
    if (!wild && elements.getTypeElement(name.replace('$', '.')) != null) {
      return null;
    }
    if (elements.getPackageElement(name) == null && !deep) {
      return null;
    }
    return new PackageTarget(entry, name, deep);
  }

  static String describe(Element element, Types types) {
    if (element instanceof TypeElement type) {
      return type.getQualifiedName().toString();
    }
    String owner = element.getEnclosingElement() instanceof TypeElement type ? type.getQualifiedName() + "#" : "";
    if (element instanceof ExecutableElement method) {
      StringBuilder text = new StringBuilder(owner).append(method.getSimpleName()).append('(');
      for (int i = 0; i < method.getParameters().size(); i++) {
        text.append(i == 0 ? "" : ", ").append(types.erasure(method.getParameters().get(i).asType()));
      }
      return text.append(')').toString();
    }
    return owner + element.getSimpleName();
  }

  private boolean matchesMember(Target target, Element used, Supplier<@Nullable TypeMirror> receiver) {
    if (!used.getSimpleName().contentEquals(target.name)) {
      return false;
    }
    for (Element candidate : target.members) {
      if (!same(candidate, used)) {
        continue;
      }
      if (candidate.getEnclosingElement().equals(target.owner)) {
        return true;
      }
      TypeMirror actual = receiver.get();
      if (actual != null && types.isSubtype(types.erasure(actual), types.erasure(target.owner.asType()))) {
        return true;
      }
    }
    return false;
  }

  private boolean same(Element candidate, Element used) {
    if (candidate.equals(used)) {
      return true;
    }
    if (candidate.getKind() != ElementKind.METHOD || used.getKind() != ElementKind.METHOD
        || !(used.getEnclosingElement() instanceof TypeElement home)) {
      return false;
    }
    return elements.overrides((ExecutableElement) used, (ExecutableElement) candidate, home);
  }

  private @Nullable Target resolve(String entry) {
    if (entry.isEmpty()) {
      return null;
    }
    int hash = entry.indexOf('#');
    String typeName = (hash < 0 ? entry : entry.substring(0, hash)).strip().replace('$', '.');
    TypeElement owner = elements.getTypeElement(typeName);
    if (owner == null) {
      return null;
    }
    if (hash < 0) {
      return new Target(entry, owner, owner.getSimpleName().toString(), null);
    }
    String member = entry.substring(hash + 1).strip();
    List<String> params = null;
    int paren = member.indexOf('(');
    if (paren >= 0) {
      params = descriptor(member.substring(paren + 1, member.lastIndexOf(')') < 0 ? member.length()
          : member.lastIndexOf(')')));
      member = member.substring(0, paren).strip();
    }
    List<Element> found = new ArrayList<>();
    for (Element candidate : elements.getAllMembers(owner)) {
      if (candidate.getSimpleName().contentEquals(member) && fits(candidate, params)) {
        found.add(candidate);
      }
    }
    return new Target(entry, owner, member, found);
  }

  private boolean fits(Element candidate, @Nullable List<String> params) {
    return switch (candidate.getKind()) {
      case METHOD, CONSTRUCTOR -> {
        ExecutableElement method = (ExecutableElement) candidate;
        if (params == null) {
          yield true;
        }
        if (method.getParameters().size() != params.size()) {
          yield false;
        }
        for (int i = 0; i < params.size(); i++) {
          if (!types.erasure(method.getParameters().get(i).asType()).toString().equals(params.get(i))) {
            yield false;
          }
        }
        yield true;
      }
      case FIELD, ENUM_CONSTANT -> params == null && candidate instanceof VariableElement;
      default -> false;
    };
  }

  private static List<String> descriptor(String text) {
    List<String> params = new ArrayList<>();
    String cleaned = text.replace("...", "[]").replaceAll("\\s+", "").replace('$', '.');
    if (!cleaned.isEmpty()) {
      for (String part : cleaned.split(",")) {
        params.add(part);
      }
    }
    return params;
  }

  List<String> unmatched() {
    return unmatched;
  }

  private record PackageTarget(String entry, String name, boolean deep) {}

  private record Target(String entry, TypeElement owner, String name, @Nullable List<Element> members) {}
}
