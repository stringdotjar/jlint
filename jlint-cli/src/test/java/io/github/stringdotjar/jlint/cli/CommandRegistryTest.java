/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;

class CommandRegistryTest {

  @Test
  void standardRegistryListsEveryCommandInHelpOrder() {
    assertEquals(List.of("check", "fix", "baseline", "explain", "rules", "schema", "init"),
        List.copyOf(CommandRegistry.STANDARD.names()));
  }

  @Test
  void findReturnsTheRegisteredCommand() {
    Command hello = new Hello("hello");
    CommandRegistry registry = CommandRegistry.of(List.of(hello));
    assertSame(hello, registry.find("hello").orElseThrow());
    assertTrue(registry.find("bye").isEmpty());
    assertEquals(List.of(hello), List.copyOf(registry.commands()));
  }

  @Test
  void duplicateNamesAreRejected() {
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> CommandRegistry.of(List.of(new Hello("same"), new Hello("same"))));
    assertTrue(e.getMessage().contains("'same'"));
  }

  @Test
  void usageListsEachCommandWithItsSummary() {
    String usage = Help.usage(CommandRegistry.STANDARD);
    assertTrue(usage.startsWith("Usage: jlint <command> [options] [arguments]\n\nCommands:\n"));
    assertTrue(usage.contains("\n  check [paths...]       Lint Java files and report the findings.\n"));
    assertTrue(usage.contains("\n  explain <rule-id>      Describe one rule: options, defaults and examples.\n"));
    assertTrue(usage.contains("\n  init                   Write a starter jlint.yml.\n\nExit status:"));
    assertTrue(usage.endsWith(Help.GLOBAL_OPTIONS));
    assertTrue(Help.usage(CommandRegistry.of(List.of(new Hello("hello")))).contains("\n  hello  "));
  }

  @Test
  void lintCommandsShareTheLintingOptions() {
    Command check = CommandRegistry.STANDARD.find("check").orElseThrow();
    Command baseline = CommandRegistry.STANDARD.find("baseline").orElseThrow();
    assertTrue(check.flags().containsAll(Set.of("typed", "clear-cache", "no-baseline", "changed")));
    assertTrue(check.valued().containsAll(Set.of("classpath", "release", "rule", "baseline", "max-warnings")));
    assertTrue(baseline.flags().contains("typed"));
    assertFalse(baseline.flags().contains("no-baseline"), "baseline never reads a baseline");
    assertFalse(baseline.valued().contains("baseline"));
    assertEquals("baseline [paths...]", baseline.synopsis());
  }

  private static final class Hello extends Command {

    Hello(String name) {
      super(name, name, "Say hello.", "Usage: jlint " + name + "\n");
    }

    @Override
    int execute(@NonNull Env env) {
      return Main.EXIT_OK;
    }
  }
}
