/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.TypeParameterTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreeScanner;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.lang.model.element.Name;

/**
 * The names a compilation unit declares or mentions, used so that comments may talk about the code around them.
 *
 * <p>Prose often names a parameter, a field or a type, such as "the fps counter" next to a field called
 * {@code fps}. A spelling check that did not know these names would complain about every one of them. This class
 * collects the simple names of classes, methods, fields, variables, parameters, type parameters, imports, package
 * segments and every plain identifier used in the file, and also the lowercase pieces of camelCase and snake_case
 * names.
 */
final class FileNames {

  private final Set<String> names = new HashSet<>();
  private final Set<String> pieces = new HashSet<>();

  private FileNames() {}

  /**
   * Collects the names of a compilation unit.
   *
   * @param unit the parsed file
   * @return the names found in it
   */
  static FileNames of(CompilationUnitTree unit) {
    FileNames found = new FileNames();
    new TreeScanner<Void, Void>() {
      @Override
      public Void visitClass(ClassTree tree, Void unused) {
        found.add(tree.getSimpleName());
        return super.visitClass(tree, unused);
      }

      @Override
      public Void visitMethod(MethodTree tree, Void unused) {
        found.add(tree.getName());
        return super.visitMethod(tree, unused);
      }

      @Override
      public Void visitVariable(VariableTree tree, Void unused) {
        found.add(tree.getName());
        return super.visitVariable(tree, unused);
      }

      @Override
      public Void visitTypeParameter(TypeParameterTree tree, Void unused) {
        found.add(tree.getName());
        return super.visitTypeParameter(tree, unused);
      }

      @Override
      public Void visitIdentifier(IdentifierTree tree, Void unused) {
        found.add(tree.getName());
        return super.visitIdentifier(tree, unused);
      }

      @Override
      public Void visitMemberSelect(MemberSelectTree tree, Void unused) {
        found.add(tree.getIdentifier());
        return super.visitMemberSelect(tree, unused);
      }
    }.scan(unit, null);
    return found;
  }

  /**
   * Splits a camelCase, PascalCase, snake_case or SCREAMING_CASE name into its pieces.
   *
   * <p>A run of capitals followed by a lowercase letter keeps all but its last capital together, so
   * {@code XMLParser} becomes {@code XML} and {@code Parser}. Digits are separators and never part of a piece.
   *
   * @param name the name
   * @param out the list that receives the pieces, in order
   */
  static void split(String name, List<String> out) {
    int n = name.length();
    int start = -1;
    for (int i = 0; i <= n; i++) {
      char c = i < n ? name.charAt(i) : '_';
      boolean letter = Character.isLetter(c);
      if (letter && start < 0) {
        start = i;
      } else if (start >= 0) {
        boolean boundary = !letter;
        if (letter && Character.isUpperCase(c)) {
          boolean previousLower = Character.isLowerCase(name.charAt(i - 1));
          boolean nextLower = i + 1 < n && Character.isLowerCase(name.charAt(i + 1));
          boundary = previousLower || Character.isUpperCase(name.charAt(i - 1)) && nextLower;
        }
        if (boundary) {
          out.add(name.substring(start, i));
          start = letter ? i : -1;
        }
      }
    }
  }

  /**
   * Tells whether the file declares or uses exactly this name.
   *
   * @param name the name, with its exact letter case
   * @return {@code true} if the name appears
   */
  boolean has(String name) {
    return names.contains(name);
  }

  /**
   * Tells whether a lowercase word is a piece of one of the names of the file.
   *
   * @param lower the word in lowercase
   * @return {@code true} if some name contains it as a whole camelCase or snake_case piece
   */
  boolean hasPiece(String lower) {
    return pieces.contains(lower);
  }

  private void add(Name name) {
    String text = name.toString();
    if (text.isEmpty() || text.charAt(0) == '<' || !names.add(text)) {
      return;
    }
    List<String> parts = new ArrayList<>();
    split(text, parts);
    for (String part : parts) {
      if (part.length() > 1) {
        pieces.add(part.toLowerCase(Locale.ROOT));
      }
    }
  }
}
