/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.api.RuleRegistry;
import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.stream.Stream;

/**
 * The rule registry of a run, together with the class loader that found the rules.
 *
 * <p>Built-in rules come from the class path of the command. Every {@code --rules-path} entry (a jar, or a directory
 * of jars) is added through a {@link URLClassLoader}, so third-party {@code RuleProvider} services are found by the
 * ordinary service loader. Close the object after the run to release the jar files.
 */
final class Rules implements AutoCloseable {

  private final URLClassLoader loader;
  private final RuleRegistry registry;

  private Rules(URLClassLoader loader, RuleRegistry registry) {
    this.loader = loader;
    this.registry = registry;
  }

  /**
   * Loads every rule provider that is visible to the command.
   *
   * @param env the environment; {@code --rules-path} is read from its arguments
   * @return the rules
   * @throws UsageException if a path does not exist or the providers conflict
   */
  static Rules open(Env env) throws UsageException {
    List<URL> urls = new ArrayList<>();
    for (String value : env.args().values("rules-path")) {
      for (String entry : value.split(File.pathSeparator)) {
        if (!entry.isBlank()) {
          add(urls, env.resolve(entry.strip()));
        }
      }
    }
    URLClassLoader loader = new URLClassLoader(urls.toArray(new URL[0]), new PresetLoader(Rules.class.getClassLoader()));
    try {
      return new Rules(loader, RuleRegistry.load(loader));
    } catch (IllegalStateException | ServiceConfigurationError e) {
      closeQuietly(loader);
      throw new UsageException("Cannot load the rules: " + e.getMessage());
    }
  }

  private static void add(List<URL> urls, Path path) throws UsageException {
    try {
      if (Files.isDirectory(path)) {
        try (Stream<Path> children = Files.list(path)) {
          for (Path jar : children.filter(p -> p.getFileName().toString().endsWith(".jar")).sorted().toList()) {
            urls.add(jar.toUri().toURL());
          }
        }
      } else if (Files.isRegularFile(path)) {
        urls.add(path.toUri().toURL());
      } else {
        throw new UsageException("The rules path " + path + " does not exist.");
      }
    } catch (MalformedURLException e) {
      throw new UsageException("Invalid rules path " + path + ": " + e.getMessage());
    } catch (IOException e) {
      throw new UsageException("Cannot read the rules path " + path + ": " + e.getMessage());
    }
  }

  private static void closeQuietly(URLClassLoader loader) {
    try {
      loader.close();
    } catch (IOException e) {
      // Nothing useful can be done about a jar that fails to close.
    }
  }

  @Override
  public void close() {
    closeQuietly(loader);
  }

  /**
   * Returns the class loader that sees the built-in and the third-party rules, and their preset resources.
   *
   * @return the loader
   */
  ClassLoader loader() {
    return loader;
  }

  /**
   * Returns every available rule.
   *
   * @return the registry
   */
  RuleRegistry registry() {
    return registry;
  }

}
