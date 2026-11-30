/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.LineIndex;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;

/**
 * A snapshot of known findings that later runs should ignore, so a project can adopt jlint without fixing
 * everything at once.
 *
 * <p>Think of it as a list of "already known" stickers. Each entry records the file (relative to the base
 * directory, with forward slashes), the rule id, the message and a hash of the text of the offending line. Matching
 * uses the hash, not the line number, so adding or removing lines elsewhere in the file does not revive old
 * findings. The hash ignores leading and trailing white space on the line, so re-indenting is tolerated too.
 * Changing the offending line itself, or the message, makes the finding new again. Equal entries are counted: three
 * identical entries hide three identical findings, not four.
 *
 * <p>The file is YAML with stable ordering, so it diffs well in version control:
 *
 * <pre>
 * version: 1
 * entries:
 *   - file: "src/main/java/A.java"
 *     rule: "line-length"
 *     message: "Line is too long."
 *     hash: "0123456789abcdef"
 * </pre>
 */
public final class Baseline {

  /** The only baseline file format version this class reads and writes. */
  public static final int VERSION = 1;

  /** The conventional name of a baseline file. */
  public static final String FILE_NAME = "jlint-baseline.yml";

  private static final Map<Path, Object> MONITORS = new ConcurrentHashMap<>();

  private final List<Entry> entries;

  private Baseline(List<Entry> entries) {
    List<Entry> sorted = new ArrayList<>(entries);
    sorted.sort(Entry.ORDER);
    this.entries = List.copyOf(sorted);
  }

  /**
   * Creates a baseline from findings, reading the source of each file from disk.
   *
   * @param findings the findings to record
   * @param baseDirectory the directory paths are made relative to
   * @return the baseline
   * @throws IOException if a file cannot be read
   */
  public static Baseline of(List<Finding> findings, Path baseDirectory) throws IOException {
    Map<Path, String> cache = new HashMap<>();
    for (Finding finding : findings) {
      if (!cache.containsKey(finding.file())) {
        cache.put(finding.file(), Files.readString(finding.file(), StandardCharsets.UTF_8));
      }
    }
    return of(findings, baseDirectory, cache::get);
  }

  /**
   * Creates a baseline from findings.
   *
   * @param findings the findings to record
   * @param baseDirectory the directory paths are made relative to
   * @param sources gives the source text of the file of a finding
   * @return the baseline
   */
  public static Baseline of(List<Finding> findings, Path baseDirectory, Function<Path, String> sources) {
    Map<Path, LineIndex> indexes = new HashMap<>();
    List<Entry> list = new ArrayList<>();
    for (Finding finding : findings) {
      String text = sources.apply(finding.file());
      LineIndex lines = indexes.computeIfAbsent(finding.file(), _ -> LineIndex.of(text));
      list.add(entry(finding, baseDirectory, text, lines));
    }
    return new Baseline(list);
  }

  /**
   * Reads a baseline file.
   *
   * @param file the baseline file
   * @return the baseline
   * @throws IOException if the file cannot be read or is not a valid baseline of a supported version
   */
  public static Baseline read(Path file) throws IOException {
    return parse(Files.readString(file, StandardCharsets.UTF_8), file.toString());
  }

  /**
   * Parses baseline text.
   *
   * @param yaml the file contents
   * @param name a name for error messages, usually the file path
   * @return the baseline
   * @throws IOException if the text is not a valid baseline of a supported version
   */
  public static Baseline parse(String yaml, String name) throws IOException {
    Object root;
    try {
      root = new Load(LoadSettings.builder().build()).loadFromString(yaml);
    } catch (YamlEngineException e) {
      throw new IOException("Baseline " + name + " is not valid YAML: " + e.getMessage(), e);
    }
    if (!(root instanceof Map<?, ?> map) || !Integer.valueOf(VERSION).equals(map.get("version"))) {
      throw new IOException("Baseline " + name + " must be a map with 'version: " + VERSION + "'.");
    }
    Object raw = map.get("entries");
    List<Entry> list = new ArrayList<>();
    if (raw instanceof List<?> items) {
      for (Object item : items) {
        if (item instanceof Map<?, ?> fields && fields.get("file") instanceof String file
            && fields.get("rule") instanceof String rule && fields.get("message") instanceof String message
            && fields.get("hash") instanceof String hash) {
          list.add(new Entry(file, rule, message, hash));
        } else {
          throw new IOException("Baseline " + name + " has an entry without file, rule, message and hash.");
        }
      }
    } else if (raw != null) {
      throw new IOException("Baseline " + name + " must have 'entries' as a list.");
    }
    return new Baseline(list);
  }

  /**
   * Updates a shared baseline file with the findings of some files, keeping the entries of all other files.
   *
   * <p>Think of a baseline shared by several subprojects as a notice board: each project replaces only its own
   * notes and leaves the rest alone. Every entry that belongs to one of the {@code covered} files is dropped and
   * replaced by the entries of {@code fresh}, so findings that were fixed disappear. Entries of other files stay, but
   * an entry whose file no longer exists below {@code baseDirectory} is dropped, so deleted files do not linger.
   * Files are named as in {@link Entry#file()}, which is why the entries of different projects never collide when
   * they share one base directory.
   *
   * <p>The file is created when it is missing, and an empty file counts as an empty baseline. The whole
   * read-merge-write step holds an exclusive lock on the file, so tasks of several processes (or threads) that update
   * the same file at once, as parallel subprojects do, take turns and never lose each other's entries. The lock is
   * advisory: a process that only reads the file may see it while it is being rewritten.
   *
   * @param file the baseline file to update
   * @param fresh the entries of the covered files, as found now
   * @param covered the relative names of every file that was checked, with or without findings
   * @param baseDirectory the directory the entry paths are relative to
   * @return the baseline that was written
   * @throws IOException if the file cannot be read, is not a valid baseline, or cannot be written
   */
  public static Baseline update(Path file, Baseline fresh, Set<String> covered, Path baseDirectory)
      throws IOException {
    Path target = file.toAbsolutePath().normalize();
    Path parent = target.getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }
    Object monitor = MONITORS.computeIfAbsent(target, _ -> new Object());
    synchronized (monitor) {
      try (FileChannel channel = FileChannel.open(target, StandardOpenOption.CREATE, StandardOpenOption.READ,
          StandardOpenOption.WRITE)) {
        // Closing the channel at the end of the block releases the lock.
        channel.lock();
        String text = new String(channel.size() == 0 ? new byte[0] : slurp(channel), StandardCharsets.UTF_8);
        Baseline existing = text.isBlank() ? new Baseline(List.of()) : parse(text, target.toString());
        Baseline merged = existing.replace(covered, fresh, baseDirectory);
        channel.truncate(0);
        channel.position(0);
        ByteBuffer out = ByteBuffer.wrap(merged.toYaml().getBytes(StandardCharsets.UTF_8));
        while (out.hasRemaining()) {
          channel.write(out);
        }
        channel.force(true);
        return merged;
      }
    }
  }

  /**
   * Computes the hash that identifies the text of a line in a baseline.
   *
   * @param source the complete source text
   * @param lines the line index of {@code source}
   * @param offset any offset inside the line
   * @return a short lower-case hex hash of the stripped line text
   */
  public static String lineHash(String source, LineIndex lines, int offset) {
    int line = lines.line(offset);
    int start = lines.lineStart(line);
    int end = line < lines.lineCount() ? lines.lineStart(line + 1) : source.length();
    return Hashing.sha256(source.substring(start, end).strip()).substring(0, 16);
  }

  /**
   * Renders the baseline as YAML with stable ordering.
   *
   * @return the file contents, ending with a newline
   */
  public String toYaml() {
    StringBuilder out = new StringBuilder("version: ").append(VERSION).append('\n');
    if (entries.isEmpty()) {
      return out.append("entries: []\n").toString();
    }
    out.append("entries:\n");
    for (Entry entry : entries) {
      out.append("  - file: ").append(quote(entry.file)).append('\n');
      out.append("    rule: ").append(quote(entry.rule)).append('\n');
      out.append("    message: ").append(quote(entry.message)).append('\n');
      out.append("    hash: ").append(quote(entry.hash)).append('\n');
    }
    return out.toString();
  }

  /**
   * Writes the baseline to a file, creating parent directories.
   *
   * @param file the target file
   * @throws IOException if writing fails
   */
  public void write(Path file) throws IOException {
    Path parent = file.toAbsolutePath().getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }
    Files.writeString(file, toYaml(), StandardCharsets.UTF_8);
  }

  /**
   * Starts a matcher that hides findings this baseline knows about.
   *
   * <p>A matcher is single use: it consumes entries as it matches, so create one per lint run.
   *
   * @param baseDirectory the directory paths are made relative to
   * @return a new matcher
   */
  public Matcher matcher(Path baseDirectory) {
    Map<Entry, Integer> remaining = new HashMap<>();
    for (Entry entry : entries) {
      remaining.merge(entry, 1, Integer::sum);
    }
    return new Matcher(remaining, baseDirectory);
  }

  private static byte[] slurp(FileChannel channel) throws IOException {
    ByteBuffer buffer = ByteBuffer.allocate((int) channel.size());
    channel.position(0);
    while (buffer.hasRemaining() && channel.read(buffer) >= 0) {
      // Keep reading until the buffer is full or the file ends.
    }
    return buffer.array();
  }

  private Baseline replace(Collection<String> covered, Baseline fresh, Path baseDirectory) {
    List<Entry> kept = new ArrayList<>(fresh.entries);
    for (Entry entry : entries) {
      if (!covered.contains(entry.file()) && Files.exists(baseDirectory.resolve(entry.file()))) {
        kept.add(entry);
      }
    }
    return new Baseline(kept);
  }

  static String relative(Path file, Path baseDirectory) {
    Path absolute = file.toAbsolutePath().normalize();
    Path base = baseDirectory.toAbsolutePath().normalize();
    Path shown = absolute.startsWith(base) ? base.relativize(absolute) : absolute;
    return shown.toString().replace('\\', '/');
  }

  private static Entry entry(Finding finding, Path baseDirectory, String source, LineIndex lines) {
    return new Entry(relative(finding.file(), baseDirectory), finding.ruleId(), finding.message(),
        lineHash(source, lines, finding.range().start()));
  }

  private static String quote(String text) {
    StringBuilder out = new StringBuilder(text.length() + 2).append('"');
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        default -> {
          if (c < 0x20 || c == 0x7f || c == 0x85 || c == 0x2028 || c == 0x2029) {
            out.append(String.format("\\u%04x", (int) c));
          } else {
            out.append(c);
          }
        }
      }
    }
    return out.append('"').toString();
  }

  /**
   * Returns the entries in their stable order.
   *
   * @return the entries sorted by file, rule, message and hash
   */
  public List<Entry> entries() {
    return entries;
  }

  /** Consumes baseline entries while matching the findings of one run. */
  public static final class Matcher {

    private final Map<Entry, Integer> remaining;
    private final Path baseDirectory;

    private Matcher(Map<Entry, Integer> remaining, Path baseDirectory) {
      this.remaining = remaining;
      this.baseDirectory = baseDirectory;
    }

    /**
     * Checks a finding against the baseline and consumes the matching entry.
     *
     * @param finding the finding
     * @param source the source text of the finding's file
     * @param lines the line index of {@code source}
     * @return {@code true} if the baseline knows the finding and it should be hidden
     */
    public boolean matches(Finding finding, String source, LineIndex lines) {
      Entry key = entry(finding, baseDirectory, source, lines);
      @Nullable Integer count = remaining.get(key);
      if (count == null) {
        return false;
      }
      if (count == 1) {
        remaining.remove(key);
      } else {
        remaining.put(key, count - 1);
      }
      return true;
    }
  }

  /**
   * One known finding.
   *
   * @param file the file path relative to the base directory, using forward slashes
   * @param rule the rule id
   * @param message the finding message
   * @param hash the hash of the offending line, see {@link Baseline#lineHash(String, LineIndex, int)}
   */
  public record Entry(String file, String rule, String message, String hash) {

    private static final Comparator<Entry> ORDER = Comparator.comparing(Entry::file)
        .thenComparing(Entry::rule)
        .thenComparing(Entry::message)
        .thenComparing(Entry::hash);
  }
}
