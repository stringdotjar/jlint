/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.cli;

import io.github.stringdotjar.jlint.config.ConfigException;
import io.github.stringdotjar.jlint.config.Suggestions;
import io.github.stringdotjar.jlint.engine.LintException;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The entry point of the {@code jlint} command.
 *
 * <p>The command word picks what to do: {@code check}, {@code fix}, {@code baseline}, {@code explain},
 * {@code rules}, {@code schema} or {@code init}. Run {@code jlint --help} for the options of each. The exit status is
 * {@link #EXIT_OK} when the run is clean, {@link #EXIT_FINDINGS} when it found lint errors, and {@link #EXIT_USAGE}
 * for bad arguments, an invalid configuration or an I/O problem.
 *
 * <p>The logic lives in {@link #run(String[], PrintStream, PrintStream, Path)} so that it can be tested without
 * exiting the JVM:
 *
 * <pre>{@code
 * int status = Main.run(new String[] {"check", "--format", "json", "src"}, System.out, System.err);
 * }</pre>
 */
public final class Main {

  /** The exit status for a run without errors. */
  public static final int EXIT_OK = 0;

  /** The exit status for a run that found problems at or above the failure level. */
  public static final int EXIT_FINDINGS = 1;

  /** The exit status for invalid arguments, an invalid configuration or another usage error. */
  public static final int EXIT_USAGE = 2;

  /** The usage text printed when the arguments name no command. */
  public static final String USAGE = Help.USAGE;

  private static final Set<String> GLOBAL_FLAGS = Set.of("quiet", "no-cache", "help", "version");
  private static final Set<String> GLOBAL_VALUED = Set.of("config", "base-dir", "cache-dir", "rules-path");

  private static final Map<String, Set<String>> FLAGS = Map.of(
      "check", CheckCommand.FLAGS,
      "fix", FixCommand.FLAGS,
      "baseline", BaselineCommand.FLAGS,
      "explain", Set.of(),
      "rules", Set.of(),
      "schema", Set.of(),
      "init", Set.of("force"));

  private static final Map<String, Set<String>> VALUED = Map.of(
      "check", CheckCommand.VALUED,
      "fix", FixCommand.VALUED,
      "baseline", BaselineCommand.VALUED,
      "explain", Set.of(),
      "rules", Set.of("format"),
      "schema", Set.of("output"),
      "init", Set.of());

  private Main() {}

  /**
   * Runs the command and exits the JVM with its status.
   *
   * @param args the command-line arguments
   */
  public static void main(String[] args) {
    System.exit(run(args, System.out, System.err));
  }

  /**
   * Runs the command in the current working directory without exiting the JVM.
   *
   * @param args the command-line arguments
   * @param out where normal output goes
   * @param err where notes, status lines and errors go
   * @return the exit status
   */
  public static int run(String[] args, PrintStream out, PrintStream err) {
    return run(args, out, err, Path.of("").toAbsolutePath());
  }

  /**
   * Runs the command without exiting the JVM.
   *
   * @param args the command-line arguments
   * @param out where normal output goes
   * @param err where notes, status lines and errors go
   * @param cwd the working directory, against which a relative {@code --base-dir} is resolved
   * @return the exit status
   */
  public static int run(String[] args, PrintStream out, PrintStream err, Path cwd) {
    try {
      return dispatch(List.of(args), out, err, cwd);
    } catch (UsageException e) {
      err.println("jlint: " + e.getMessage());
      return EXIT_USAGE;
    } catch (ConfigException e) {
      err.println(e.getMessage());
      return EXIT_USAGE;
    } catch (LintException | IOException e) {
      err.println("jlint: " + e.getMessage());
      return EXIT_USAGE;
    } finally {
      out.flush();
      err.flush();
    }
  }

  private static int dispatch(List<String> args, PrintStream out, PrintStream err, Path cwd)
      throws UsageException, ConfigException, IOException {
    int index = commandIndex(args);
    if (index < 0) {
      Args global = Args.parse(args, GLOBAL_FLAGS, GLOBAL_VALUED);
      if (global.has("version")) {
        out.println("jlint " + Version.get());
        return EXIT_OK;
      }
      if (global.has("help")) {
        out.print(Help.USAGE);
        return EXIT_OK;
      }
      if (!global.positionals().isEmpty()) {
        throw new UsageException("Unexpected argument '" + global.positionals().get(0) + "'.");
      }
      err.print(Help.USAGE);
      return EXIT_USAGE;
    }
    String name = args.get(index);
    if (!FLAGS.containsKey(name)) {
      throw new UsageException("Unknown command '" + name + "'." + Suggestions.hint(name, FLAGS.keySet())
          + " Run 'jlint --help' for the list of commands.");
    }
    List<String> rest = new ArrayList<>(args);
    rest.remove(index);
    Set<String> flags = Setup.union(GLOBAL_FLAGS, FLAGS.get(name));
    Set<String> valued = Setup.union(GLOBAL_VALUED, VALUED.get(name));
    Args parsed = Args.parse(rest, flags, valued);
    Env env = new Env(out, err, cwd, parsed);
    if (parsed.has("version")) {
      out.println("jlint " + Version.get());
      return EXIT_OK;
    }
    if (parsed.has("help")) {
      out.print(Help.command(name));
      return EXIT_OK;
    }
    if (name.equals("init")) {
      return InitCommand.run(env);
    }
    try (Rules rules = Rules.open(env)) {
      return switch (name) {
        case "check" -> CheckCommand.run(env, rules);
        case "fix" -> FixCommand.run(env, rules);
        case "baseline" -> BaselineCommand.run(env, rules);
        case "explain" -> ExplainCommand.run(env, rules);
        case "rules" -> RulesCommand.run(env, rules);
        default -> SchemaCommand.run(env, rules);
      };
    }
  }

  private static int commandIndex(List<String> args) {
    for (int i = 0; i < args.size(); i++) {
      String token = args.get(i);
      if (!token.startsWith("-") || token.equals("-")) {
        return i;
      }
      if (token.startsWith("--") && token.indexOf('=') < 0 && GLOBAL_VALUED.contains(token.substring(2))) {
        i++;
      }
    }
    return -1;
  }
}
