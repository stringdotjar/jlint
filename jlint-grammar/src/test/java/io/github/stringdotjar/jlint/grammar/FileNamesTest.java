/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.grammar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.JavacTask;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;

class FileNamesTest {

  private static FileNames parse(String source) throws IOException {
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    JavaFileObject file = new SimpleJavaFileObject(URI.create("string:///A.java"), JavaFileObject.Kind.SOURCE) {
      @Override
      public CharSequence getCharContent(boolean ignoreEncodingErrors) {
        return source;
      }
    };
    JavacTask task = (JavacTask) compiler.getTask(null, null, diagnostic -> {}, null, null, List.of(file));
    CompilationUnitTree unit = task.parse().iterator().next();
    return FileNames.of(unit);
  }

  private static List<String> split(String name) {
    List<String> parts = new ArrayList<>();
    FileNames.split(name, parts);
    return parts;
  }

  @Test
  void splitsCamelPascalSnakeAndScreamingCase() {
    assertEquals(List.of("foo", "Bar", "Baz"), split("fooBarBaz"));
    assertEquals(List.of("Foo", "Bar"), split("FooBar"));
    assertEquals(List.of("foo", "bar"), split("foo_bar"));
    assertEquals(List.of("FOO", "BAR"), split("FOO_BAR"));
    assertEquals(List.of("XML", "Parser"), split("XMLParser"));
    assertEquals(List.of("get", "URL"), split("getURL"));
    assertEquals(List.of("get", "URL", "Now"), split("getURLNow"));
    assertEquals(List.of("utf", "bom"), split("utf8bom"));
    assertEquals(List.of("word"), split("word"));
    assertEquals(List.of(), split("__"));
    assertEquals(List.of(), split(""));
  }

  @Test
  void collectsDeclaredAndUsedNames() throws IOException {
    FileNames names = parse("package org.demo.pkg;\nimport java.util.List;\nclass Gizmo<Tee> extends Base {\n"
        + "  int fieldOne;\n  Gizmo(int arg) { int local = arg + other.count; }\n"
        + "  void doIt(Tee t) { call(local); }\n}\n");
    for (String name : new String[] {"demo", "pkg", "List", "Gizmo", "Tee", "Base", "fieldOne", "arg", "local", "other",
        "count", "doIt", "t", "call"}) {
      assertTrue(names.has(name), name);
    }
    assertFalse(names.has("<init>"));
    assertFalse(names.has("fieldone"));
    assertFalse(names.has("Missing"));
  }

  @Test
  void collectsLowercasePiecesOfNames() throws IOException {
    FileNames names = parse("class Gizmo { int fieldOne; int HTTP_Port; int x; }");
    assertTrue(names.hasPiece("gizmo"));
    assertTrue(names.hasPiece("field"));
    assertTrue(names.hasPiece("one"));
    assertTrue(names.hasPiece("http"));
    assertTrue(names.hasPiece("port"));
    assertFalse(names.hasPiece("x"));
    assertFalse(names.hasPiece("missing"));
  }

  @Test
  void anonymousClassesAreSkipped() throws IOException {
    FileNames names = parse("class A { Object o = new Object() { void run() {} }; }");
    assertTrue(names.has("run"));
    assertFalse(names.has(""));
  }
}
