/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.typed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.rules.testing.RuleHarness;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BannedApisRuleTest {

  private static RuleHarness banning(String... apis) {
    return RuleHarness.of(new BannedApisRule()).options(Map.of("apis", List.of(apis)));
  }

  @Test
  void examplesHold() {
    RuleHarness.verifyExamples(new BannedApisRule(), Map.of("apis", List.of("java.util.List#getFirst")));
  }

  @Test
  void nothingIsBannedByDefault() {
    RuleHarness.of(new BannedApisRule()).assertClean("import java.util.List;\nclass Test { Object f(List<String> l) { "
        + "return l.getFirst(); } }");
  }

  @Test
  void membersAreMatchedThroughInheritanceAndOverrides() {
    banning("java.util.List#getFirst").assertFindings("""
        import java.util.ArrayList;
        import java.util.LinkedList;
        import java.util.List;

        class Test {
          interface Names extends List<String> {}

          static class Mine extends ArrayList<String> {
            String own() {
              return getFirst(); // expect: banned-apis
            }
          }

          static class Unrelated {
            String getFirst() {
              return "";
            }
          }

          void run(List<String> a, ArrayList<String> b, LinkedList<String> c, Names d, Mine e, Unrelated f) {
            a.getFirst(); // expect: banned-apis
            b.getFirst(); // expect: banned-apis
            c.getFirst(); // expect: banned-apis
            d.getFirst(); // expect: banned-apis
            e.getFirst(); // expect: banned-apis
            f.getFirst();
            a.get(0);
            a.getLast();
          }
        }
        """);
  }

  @Test
  void inheritedMembersNeedTheBannedTypeAsReceiver() {
    banning("java.util.HashSet#stream").assertFindings("""
        import java.util.ArrayList;
        import java.util.HashSet;
        import java.util.LinkedHashSet;

        class Test {
          void run(HashSet<String> a, LinkedHashSet<String> b, ArrayList<String> c) {
            a.stream(); // expect: banned-apis
            b.stream(); // expect: banned-apis
            c.stream();
          }
        }
        """);
  }

  @Test
  void descriptorsPickOneOverload() {
    banning("java.lang.String#indexOf(int)", "java.lang.String#format(java.lang.String, java.lang.Object...)",
        "java.util.Arrays#asList(java.lang.Object[])").assertFindings("""
        import java.util.Arrays;

        class Test {
          void run(String s) {
            s.indexOf('a'); // expect: banned-apis
            s.indexOf("a");
            String.format("%d", 1); // expect: banned-apis
            Arrays.asList(1, 2); // expect: banned-apis
            s.lastIndexOf('a');
          }
        }
        """);
  }

  @Test
  void membersWithoutDescriptorMatchEveryOverload() {
    banning("java.lang.String#valueOf").assertFindings("""
        class Test {
          void run(char[] chars) {
            String.valueOf(1); // expect: banned-apis
            String.valueOf(chars); // expect: banned-apis
            Integer.valueOf(1);
          }
        }
        """);
  }

  @Test
  void staticMethodsAndFieldsAreMatched() {
    banning("java.lang.Math#clamp", "java.lang.System#out").assertFindings("""
        class Test {
          void run() {
            Math.clamp(5L, 1, 9); // expect: banned-apis
            Math.max(1, 2);
            System.out.println("x"); // expect: banned-apis
            System.err.println("x");
          }
        }
        """);
  }

  @Test
  void constructorsAreMatchedWithAndWithoutDescriptor() {
    banning("java.util.ArrayList#<init>(int)", "java.lang.StringBuilder#<init>").assertFindings("""
        import java.util.ArrayList;

        class Test {
          void run() {
            new ArrayList<String>(4); // expect: banned-apis
            new ArrayList<String>();
            new StringBuilder(); // expect: banned-apis
            new StringBuilder("x"); // expect: banned-apis
          }
        }
        """);
  }

  @Test
  void methodReferencesAreMatched() {
    banning("java.util.List#getFirst", "java.util.ArrayList#<init>").assertFindings("""
        import java.util.ArrayList;
        import java.util.List;
        import java.util.function.Function;
        import java.util.function.Supplier;

        class Test {
          void run() {
            Function<List<String>, String> a = List::getFirst; // expect: banned-apis
            Supplier<ArrayList<String>> b = ArrayList::new; // expect: banned-apis
            Function<List<String>, Integer> c = List::size;
          }
        }
        """);
  }

  @Test
  void typesAreMatchedEverywhereTheyAreUsedButNotInImports() {
    banning("java.util.Optional").assertFindings("""
        import java.util.Optional;

        class Test {
          Optional<String> field; // expect: banned-apis

          Optional<String> make(java.util.Optional<String> in) { // expect: banned-apis // expect: banned-apis
            Optional<String> out = Optional.of("x"); // expect: banned-apis // expect: banned-apis
            return out;
          }
        }
        """);
  }

  @Test
  void staticImportsAreReportedAtTheImportAndAtTheUse() {
    banning("java.lang.Math#clamp").assertFindings("""
        import static java.lang.Math.clamp; // expect: banned-apis
        import static java.lang.Math.max;

        class Test {
          void run() {
            clamp(5L, 1, 9); // expect: banned-apis
            max(1, 2);
          }
        }
        """);
  }

  @Test
  void starStaticImportsAreIgnored() {
    banning("java.lang.Math#clamp").assertClean("""
        import static java.lang.Math.*;

        class Test {
          int run() {
            return max(1, 2);
          }
        }
        """);
  }

  @Test
  void nestedTypesAndInheritedStaticImportsWork() {
    banning("java.util.Map.Entry", "java.util.ArrayList#removeIf").assertFindings("""
        import java.util.ArrayList;
        import java.util.Map;

        class Test {
          Map.Entry<String, String> entry; // expect: banned-apis

          void run(ArrayList<String> list) {
            list.removeIf(s -> s.isEmpty()); // expect: banned-apis
          }
        }
        """);
  }

  @Test
  void entriesOfUnknownTypesAreIgnored() {
    banning("com.example.Nope#method", "com.example.Gone", "", "java.util.List#nothing")
        .assertClean("class Test { Object run() { return new java.util.ArrayList<String>(); } }");
  }

  @Test
  void unresolvableEntriesAreReportedOnceAsNotes() {
    Map<String, String> files = Map.of("A.java", "class A {}", "B.java", "class B {}");
    List<String> notes = banning("com.example.Nope#method", "java.util.List#nothing", "java.util.List#getFirst")
        .notes(files);
    assertEquals(2, notes.size(), notes.toString());
    assertTrue(notes.get(0).contains("'com.example.Nope#method'"), notes.get(0));
    assertTrue(notes.get(1).contains("'java.util.List#nothing'"), notes.get(1));
    assertTrue(banning("java.util.List#getFirst", "java.util.Optional").notes(files).isEmpty());
  }

  @Test
  void messageAndAllowedFilesAreConfigurable() {
    RuleHarness harness = RuleHarness.of(new BannedApisRule()).options(Map.of("apis",
        List.of("java.lang.System#exit"), "message", "Do not call {api}.", "allow-in", List.of("src/test/**")));
    List<Finding> findings = harness.lint("class Test { void run() { System.exit(1); } }");
    assertEquals(1, findings.size());
    assertEquals("Do not call java.lang.System#exit.", findings.getFirst().message());
    harness.file("src/test/java/Test.java").assertClean("class Test { void run() { System.exit(1); } }");
  }

  @Test
  void bansWorkAcrossFiles() {
    banning("pkg.Base#old").assertFindings(Map.of(
        "pkg/Base.java", "package pkg;\npublic class Base {\n  public void old() {}\n  public void fresh() {}\n}\n",
        "pkg/Sub.java", "package pkg;\npublic class Sub extends Base {\n  public void go() {\n"
            + "    old(); // expect: banned-apis\n    fresh();\n  }\n}\n",
        "pkg/Use.java", "package pkg;\nclass Use {\n  void run(Sub s, Base b) {\n"
            + "    s.old(); // expect: banned-apis\n    b.old(); // expect: banned-apis\n    b.fresh();\n  }\n}\n"));
  }

  @Test
  void aBrokenFixtureIsVisibleAsATypedError() {
    List<Finding> findings = banning("java.util.List#getFirst").lint("class Test { Missing m; }");
    assertEquals(List.of("jlint/typed-errors"), findings.stream().map(Finding::ruleId).toList());
  }

  @Test
  void packageEntriesBanEveryTypeOfThePackage() {
    for (String entry : List.of("java.util.concurrent.atomic", "java.util.concurrent.atomic.*")) {
      banning(entry).assertFindings("""
          import java.util.concurrent.atomic.AtomicInteger; // expect: banned-apis
          import java.util.concurrent.atomic.*; // expect: banned-apis
          import java.util.concurrent.locks.ReentrantLock;

          class Test {
            AtomicInteger counter = new AtomicInteger(); // expect: banned-apis // expect: banned-apis // expect: banned-apis
            ReentrantLock lock = new ReentrantLock();

            int run() {
              return counter.incrementAndGet(); // expect: banned-apis
            }
          }
          """);
    }
  }

  @Test
  void packageEntriesDoNotCoverSubpackagesUnlessTheyEndInTwoStars() {
    String source = """
        class Test {
          java.util.concurrent.atomic.AtomicLong value; // expect: banned-apis
          java.util.concurrent.ConcurrentHashMap<String, String> map; // expect: banned-apis
        }
        """;
    banning("java.util.concurrent").assertFindings(source.replace(" // expect: banned-apis\n  java.util.concurrent.Conc",
        "\n  java.util.concurrent.Conc"));
    banning("java.util.concurrent.**").assertFindings(source);
  }

  @Test
  void packageEntriesMatchStaticMembersAndImports() {
    banning("java.util.concurrent.TimeUnit").assertClean("class Test {}");
    banning("java.util.concurrent").assertFindings("""
        import static java.util.concurrent.TimeUnit.SECONDS; // expect: banned-apis
        import static java.util.concurrent.TimeUnit.*; // expect: banned-apis

        class Test {
          Object run() {
            return SECONDS; // expect: banned-apis
          }
        }
        """);
  }

  @Test
  void aNameThatIsATypeIsNotReadAsAPackage() {
    banning("java.util.List").assertFindings("""
        import java.util.ArrayList;
        import java.util.List;

        class Test {
          List<String> names = new ArrayList<>(); // expect: banned-apis
        }
        """);
  }

  @Test
  void unknownPackagesAreReportedAsNotesButDeepOnesAreKept() {
    Map<String, String> files = Map.of("A.java", "class A {}");
    List<String> notes = banning("com.example.nothing", "com.example.nothing.*").notes(files);
    assertEquals(2, notes.size(), notes.toString());
    assertTrue(banning("java.util.concurrent", "java.util.**").notes(files).isEmpty());
  }

  @Test
  void packageEntrySyntaxIsValidatedWhenTheConfigurationLoads() {
    assertTrue(RuleHarness.problems(new BannedApisRule(), Map.of("apis",
        List.of("java.lang.foreign", "java.lang.foreign.*", "java.lang.foreign.**", "java.util.List#getFirst")))
        .isEmpty());
    for (String bad : List.of("java.lang.*.foreign", "java..foreign", "java.lang.", ".*", "**", "java.lang.foreign.***",
        "java.lang.*#foo", "java lang")) {
      assertEquals(1, RuleHarness.problems(new BannedApisRule(), Map.of("apis", List.of(bad))).size(), bad);
    }
  }
}
