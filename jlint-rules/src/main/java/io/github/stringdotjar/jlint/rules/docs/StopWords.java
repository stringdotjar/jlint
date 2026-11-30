/*
 * Copyright (c) 2026 stringdotjar
 *
 * Licensed under the MIT License. See LICENSE in the project root.
 */
package io.github.stringdotjar.jlint.rules.docs;

import java.util.Locale;
import java.util.Set;

/** Ordinary English words that are never treated as method names in prose. */
final class StopWords {

  private static final Set<String> WORDS = Set.of(
      "a", "an", "the", "and", "or", "but", "nor", "if", "then", "else", "when", "while", "for", "to", "of",
      "in", "on", "at", "by", "with", "from", "as", "is", "are", "was", "were", "be", "been", "being", "do",
      "does", "did", "done", "has", "have", "had", "will", "would", "can", "could", "should", "may", "might",
      "must", "shall", "not", "no", "yes", "this", "that", "these", "those", "it", "its", "they", "them",
      "their", "we", "us", "our", "you", "your", "he", "she", "his", "her", "there", "here", "which", "who",
      "whom", "whose", "what", "where", "why", "how", "all", "any", "each", "every", "some", "such", "only",
      "also", "just", "than", "so", "up", "down", "out", "over", "under", "into", "onto", "off", "again", "once",
      "more", "most", "less", "least", "very", "new", "old", "same", "other", "another", "first", "last", "next",
      "previous", "one", "two", "three", "get", "set", "put", "add", "remove", "make", "take", "use", "used",
      "using", "return", "returns", "call", "calls", "called", "run", "runs", "name", "value", "values", "type",
      "size", "length", "count", "list", "map", "key", "keys", "index", "item", "items", "data", "text", "file",
      "files", "line", "lines", "state", "result", "results", "time", "start", "stop", "end", "begin", "open",
      "close", "read", "write", "check", "update", "create", "delete", "find", "init", "reset", "clear", "copy",
      "build", "load", "save", "handle", "process", "apply", "test", "true", "false", "null", "void", "class",
      "method", "field", "object", "string", "number", "input", "output", "default", "current", "empty", "full",
      "free", "page", "game", "step", "mode", "flag", "event", "events", "node", "tree", "path", "code", "user",
      "error", "fail", "pass", "wait", "send", "receive", "show", "hide", "move", "draw", "scale", "order",
      "range", "group", "parent", "child", "children", "root", "level", "rule", "rules", "option", "options",
      "config", "context", "source", "target", "message", "match", "matches", "report", "reports", "parse",
      "scan", "visit", "enter", "leave", "finish", "peek", "push", "pop", "poll", "offer", "hash", "equals",
      "compare", "sort", "filter", "reduce", "collect", "stream", "format", "print", "log", "warn", "info",
      "debug", "trace", "fix", "fixes", "tick", "frame", "flush", "lock", "unlock", "join", "split", "merge",
      "trim", "strip", "replace", "contains", "starts", "ends");

  private StopWords() {}

  static boolean contains(String word) {
    return WORDS.contains(word.toLowerCase(Locale.ROOT));
  }
}
