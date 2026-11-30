/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import io.github.stringdotjar.jlint.api.RuleContext;
import io.github.stringdotjar.jlint.api.SourceComment;
import io.github.stringdotjar.jlint.doc.DocComment;
import io.github.stringdotjar.jlint.doc.InlineTag;
import io.github.stringdotjar.jlint.doc.LinkRef;
import io.github.stringdotjar.jlint.doc.Span;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Per-file access to the parsed documentation comments, shared by the rules of one check.
 *
 * <p>Parsing happens once per comment and is cached, so several lookups never parse twice.
 */
final class Docs {

  private static final Set<String> CODE_TAGS = Set.of("code", "literal", "snippet", "value", "systemProperty", "index");

  private final String source;
  private final List<SourceComment> comments;
  private final Map<SourceComment, DocComment> cache = new IdentityHashMap<>();

  Docs(RuleContext context) {
    this.source = context.source();
    this.comments = context.comments();
  }

  List<DocComment> all() {
    List<DocComment> out = new ArrayList<>();
    for (SourceComment comment : comments) {
      if (comment.kind().doc()) {
        out.add(parse(comment));
      }
    }
    return out;
  }

  DocComment parse(SourceComment comment) {
    return cache.computeIfAbsent(comment, c -> DocComment.parse(c, source));
  }

  @Nullable DocComment before(int declarationStart) {
    int i = lastEndingAtOrBefore(declarationStart);
    int limit = declarationStart;
    while (i >= 0) {
      SourceComment comment = comments.get(i);
      if (!source.substring(comment.end(), limit).isBlank()) {
        return null;
      }
      if (comment.kind().doc()) {
        return parse(comment);
      }
      limit = comment.start();
      i--;
    }
    return null;
  }

  @Nullable DocComment containing(int offset) {
    int lo = 0;
    int hi = comments.size() - 1;
    while (lo <= hi) {
      int mid = (lo + hi) >>> 1;
      SourceComment comment = comments.get(mid);
      if (offset < comment.start()) {
        hi = mid - 1;
      } else if (offset >= comment.end()) {
        lo = mid + 1;
      } else {
        return comment.kind().doc() ? parse(comment) : null;
      }
    }
    return null;
  }

  boolean guarded(int start, int end) {
    int lineStart = source.lastIndexOf('\n', Math.max(0, start - 1)) + 1;
    int ticks = 0;
    for (int i = lineStart; i < start; i++) {
      if (source.charAt(i) == '`') {
        ticks++;
      }
    }
    if (ticks % 2 == 1) {
      return true;
    }
    DocComment doc = containing(start);
    if (doc == null) {
      return false;
    }
    for (LinkRef link : doc.links()) {
      if (overlaps(link.span(), start, end)) {
        return true;
      }
    }
    for (Span code : doc.codeRanges()) {
      if (overlaps(code, start, end)) {
        return true;
      }
    }
    for (InlineTag tag : doc.inlineTags()) {
      if (CODE_TAGS.contains(tag.name()) && overlaps(tag.span(), start, end)) {
        return true;
      }
    }
    return false;
  }

  private static boolean overlaps(Span span, int start, int end) {
    return span.start() < end && start < span.end();
  }

  private int lastEndingAtOrBefore(int offset) {
    int lo = 0;
    int hi = comments.size() - 1;
    int found = -1;
    while (lo <= hi) {
      int mid = (lo + hi) >>> 1;
      if (comments.get(mid).end() <= offset) {
        found = mid;
        lo = mid + 1;
      } else {
        hi = mid - 1;
      }
    }
    return found;
  }
}
