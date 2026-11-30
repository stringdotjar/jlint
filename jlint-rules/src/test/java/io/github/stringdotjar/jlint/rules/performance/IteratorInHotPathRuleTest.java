/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.performance;

import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class IteratorInHotPathRuleTest {

  private final RuleHarness harness = RuleHarness.of(new IteratorInHotPathRule());

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new IteratorInHotPathRule());
  }

  @Test
  void outermostLoopsAreCold() {
    harness.assertClean("""
        import java.util.List;

        class A {
          void f(List<String> names) {
            for (String n : names) {
              System.out.println(n);
            }
          }
        }
        """);
  }

  @Test
  void nestedLoopsOverCollectionsAreReported() {
    harness.assertFindings("""
        import java.util.List;

        class A {
          void f(List<String> names, int n) {
            for (int i = 0; i < n; i++) {
              for (String s : names) { // expect: iterator-in-hot-path "(loop)"
              }
            }
            while (n > 0) {
              for (String s : names.subList(0, 1)) { // expect: iterator-in-hot-path
              }
              n--;
            }
            do {
              for (String s : getNames()) { // expect: iterator-in-hot-path
              }
            } while (n > 0);
          }

          List<String> getNames() {
            return null;
          }
        }
        """);
  }

  @Test
  void arraysAreRecognizedByDeclarationAndByShape() {
    harness.assertFindings("""
        import java.util.List;

        enum Color { RED }

        class A {
          int[] data;
          String[][] grid;
          Object[] varargs(String... rest) {
            for (int i = 0; i < 2; i++) {
              for (String s : rest) {}
              for (int d : data) {}
              for (int d : this.data) {}
              for (int d : (data)) {}
              for (int d : data.clone()) {}
              for (int d : new int[] {1}) {}
              for (String[] row : grid) {
                for (String cell : row) {}
              }
              for (String[] row : grid) {}
              for (String s : grid[0]) {}
              for (Color c : Color.values()) {}
              for (char c : "abc".toCharArray()) {}
              for (String p : "a,b".split(",")) {}
              for (byte b : "x".getBytes()) {}
              for (Object o : List.of().toArray()) {}
              for (Object o : (Object[]) null) {}
              for (Object o : List.of()) {} // expect: iterator-in-hot-path
              for (Object o : java.util.Map.of().values()) {} // expect: iterator-in-hot-path
              for (Object o : CACHE.values()) {} // expect: iterator-in-hot-path
              for (Object o : cache) {} // expect: iterator-in-hot-path
              for (Object o : this.cache) {} // expect: iterator-in-hot-path
              for (Object o : (cache)) {} // expect: iterator-in-hot-path
              for (Object o : (List<?>) cache) {} // expect: iterator-in-hot-path
              for (Object o : cache.get()) {} // expect: iterator-in-hot-path
              for (Object o : get()) {} // expect: iterator-in-hot-path
            }
            return null;
          }

          List<Object> cache;
        }
        """.replace("(CACHE.values())", "(CACHE.values())"));
  }

  @Test
  void hotMethodsAndAnnotations() {
    String source = """
        import java.util.List;

        class A {
          void update(List<String> names) {
            for (String s : names) {} // expect: iterator-in-hot-path "method 'update'"
          }
          @Hot
          void draw(List<String> names) {
            for (String s : names) {} // expect: iterator-in-hot-path
          }
          void load(List<String> names) {
            for (String s : names) {}
          }
        }
        @interface Hot {}
        """;
    harness.options(Map.of("methods", List.of("update"), "annotations", List.of("Hot"))).assertFindings(source);
    harness.assertClean(source.replace(" // expect: iterator-in-hot-path \"method 'update'\"", "")
        .replace(" // expect: iterator-in-hot-path", ""));
  }
}
