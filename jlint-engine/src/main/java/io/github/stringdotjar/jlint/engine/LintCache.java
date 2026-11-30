/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.engine;

import io.github.stringdotjar.jlint.api.Finding;
import io.github.stringdotjar.jlint.api.Fix;
import io.github.stringdotjar.jlint.api.Level;
import io.github.stringdotjar.jlint.api.SourceRange;
import io.github.stringdotjar.jlint.api.TextEdit;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;
import org.jspecify.annotations.Nullable;

/**
 * Stores the findings of single files on disk so unchanged files need not be checked again.
 *
 * <p>Each entry is one small binary file named after its key. The key already covers everything that influences the
 * findings (see {@link Linter}), so a lookup is just "does this file exist and parse". Anything unexpected, such as
 * a truncated or garbled file (caught by a CRC-32 checksum at the end), is treated as a miss and overwritten on the next store. Write failures are ignored,
 * because a cache must never break a lint run.
 */
final class LintCache {

  private static final int MAGIC = 0x4A4C4332;

  private final Path directory;

  LintCache(Path directory) {
    this.directory = directory;
  }

  @Nullable Entry load(String key, Path file) {
    Path path = directory.resolve(key + ".bin");
    try {
      byte[] bytes = Files.readAllBytes(path);
      if (bytes.length < 8 || checksum(bytes, bytes.length - 4) != readInt(bytes, bytes.length - 4)) {
        return null;
      }
      DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes, 0, bytes.length - 4));
      if (in.readInt() != MAGIC) {
        return null;
      }
      int suppressed = in.readInt();
      int count = in.readInt();
      if (suppressed < 0 || count < 0 || count > bytes.length) {
        return null;
      }
      List<Finding> findings = new ArrayList<>(count);
      for (int i = 0; i < count; i++) {
        findings.add(readFinding(in, file));
      }
      int noteCount = in.readInt();
      if (noteCount < 0 || noteCount > bytes.length) {
        return null;
      }
      List<String> notes = new ArrayList<>(noteCount);
      for (int i = 0; i < noteCount; i++) {
        notes.add(readString(in));
      }
      if (in.available() != 0) {
        return null;
      }
      return new Entry(findings, suppressed, notes);
    } catch (IOException | RuntimeException e) {
      return null;
    }
  }

  void store(String key, List<Finding> findings, int suppressed, List<String> notes) {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream(256);
    try (DataOutputStream out = new DataOutputStream(bytes)) {
      out.writeInt(MAGIC);
      out.writeInt(suppressed);
      out.writeInt(findings.size());
      for (Finding finding : findings) {
        writeFinding(out, finding);
      }
      out.writeInt(notes.size());
      for (String note : notes) {
        writeString(out, note);
      }
    } catch (IOException e) {
      return;
    }
    byte[] payload = bytes.toByteArray();
    int sum = checksum(payload, payload.length);
    try {
      Files.createDirectories(directory);
      Path temp = Files.createTempFile(directory, "entry", ".tmp");
      try {
        byte[] all = Arrays.copyOf(payload, payload.length + 4);
        for (int i = 0; i < 4; i++) {
          all[payload.length + i] = (byte) (sum >>> (24 - 8 * i));
        }
        Files.write(temp, all);
        Files.move(temp, directory.resolve(key + ".bin"), StandardCopyOption.REPLACE_EXISTING);
      } finally {
        Files.deleteIfExists(temp);
      }
    } catch (IOException | RuntimeException e) {
      return;
    }
  }

  static void clear(Path directory) throws IOException {
    if (!Files.isDirectory(directory)) {
      return;
    }
    try (var stream = Files.newDirectoryStream(directory, "*.bin")) {
      for (Path path : stream) {
        Files.deleteIfExists(path);
      }
    }
  }

  private static int checksum(byte[] bytes, int length) {
    CRC32 crc = new CRC32();
    crc.update(bytes, 0, length);
    return (int) crc.getValue();
  }

  private static int readInt(byte[] bytes, int offset) {
    return ((bytes[offset] & 0xff) << 24) | ((bytes[offset + 1] & 0xff) << 16) | ((bytes[offset + 2] & 0xff) << 8)
        | (bytes[offset + 3] & 0xff);
  }

  private static void writeFinding(DataOutputStream out, Finding finding) throws IOException {
    writeString(out, finding.ruleId());
    out.writeByte(finding.level().ordinal());
    writeString(out, finding.message());
    SourceRange range = finding.range();
    out.writeInt(range.start());
    out.writeInt(range.end());
    out.writeInt(range.startLine());
    out.writeInt(range.startColumn());
    out.writeInt(range.endLine());
    out.writeInt(range.endColumn());
    Fix fix = finding.fix();
    out.writeBoolean(fix != null);
    if (fix != null) {
      writeString(out, fix.description());
      out.writeInt(fix.edits().size());
      for (TextEdit edit : fix.edits()) {
        out.writeInt(edit.start());
        out.writeInt(edit.end());
        writeString(out, edit.replacement());
      }
    }
  }

  private static Finding readFinding(DataInputStream in, Path file) throws IOException {
    String ruleId = readString(in);
    Level level = Level.values()[in.readUnsignedByte()];
    String message = readString(in);
    SourceRange range = new SourceRange(in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readInt(),
        in.readInt());
    Fix fix = null;
    if (in.readBoolean()) {
      String description = readString(in);
      int editCount = in.readInt();
      if (editCount < 0 || editCount > in.available()) {
        throw new IOException("Bad edit count.");
      }
      List<TextEdit> edits = new ArrayList<>(editCount);
      for (int i = 0; i < editCount; i++) {
        edits.add(new TextEdit(in.readInt(), in.readInt(), readString(in)));
      }
      fix = new Fix(description, edits);
    }
    return new Finding(ruleId, level, message, file, range, fix);
  }

  private static void writeString(DataOutputStream out, String text) throws IOException {
    byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    out.writeInt(bytes.length);
    out.write(bytes);
  }

  private static String readString(DataInputStream in) throws IOException {
    int length = in.readInt();
    if (length < 0 || length > in.available()) {
      throw new IOException("Bad string length.");
    }
    byte[] bytes = new byte[length];
    in.readFully(bytes);
    return new String(bytes, StandardCharsets.UTF_8);
  }

  /**
   * A cached answer for one file.
   *
   * @param findings the findings after suppression, attached to the file that was asked about
   * @param suppressed how many findings suppressions hid
   * @param notes the remarks that rules made about the run while checking the file
   */
  record Entry(List<Finding> findings, int suppressed, List<String> notes) {}
}
