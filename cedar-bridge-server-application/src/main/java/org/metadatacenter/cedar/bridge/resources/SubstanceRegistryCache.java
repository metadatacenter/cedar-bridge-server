package org.metadatacenter.cedar.bridge.resources;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonGenerator;
import org.jspecify.annotations.Nullable;
import org.metadatacenter.util.json.JsonMapper;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The last complete CompTox load, kept in one file so a restart during an EPA outage can still serve
 * PFAS lookups.
 *
 * <p>A new generation is written beside the file and renamed over it. A reader therefore sees the
 * previous generation or the new one, and a write that fails leaves the previous one in place.
 *
 * <p>The file records the URL its list came from, and a read under any other URL is refused. The API
 * key travels in a request header and is never part of what is written.
 */
final class SubstanceRegistryCache {

  private static final int FORMAT_VERSION = 1;

  private final Path file;

  /**
   * One complete load.
   *
   * @param source      the URL the PFAS list was read from
   * @param retrievedAt when CEDAR retrieved it, which says nothing about when the EPA published it
   * @param substances  the substances, by DTXSID
   */
  record Snapshot(String source, Instant retrievedAt, Map<String, Substance> substances) {}

  /** The file's content. Everything read from it may be absent. */
  record Document(@JsonProperty("formatVersion") int formatVersion,
                  @JsonProperty("source") @Nullable String source,
                  @JsonProperty("retrievedAt") @Nullable String retrievedAt,
                  @JsonProperty("substanceCount") int substanceCount,
                  @JsonProperty("substances") @Nullable List<@Nullable Substance> substances) {}

  SubstanceRegistryCache(Path file) {
    this.file = file.toAbsolutePath();
  }

  /**
   * The stored generation, or null when none has been stored.
   *
   * @throws IOException if the file cannot be read, came from another source or is incomplete
   */
  @Nullable Snapshot read(String expectedSource) throws IOException {
    Document document;
    try (InputStream input = new BufferedInputStream(Files.newInputStream(file), 64 * 1024)) {
      document = JsonMapper.STRICT_MAPPER.readValue(input, Document.class);
    } catch (NoSuchFileException e) {
      return null;
    }
    if (document == null || document.formatVersion() != FORMAT_VERSION) {
      throw new IOException("the CompTox cache is not in format " + FORMAT_VERSION);
    }
    if (!expectedSource.equals(document.source())) {
      throw new IOException("the CompTox cache came from a source other than the configured one");
    }
    if (document.retrievedAt() == null || document.substances() == null) {
      throw new IOException("the CompTox cache has no retrieval time or no substances");
    }

    Map<String, Substance> substances = LinkedHashMap.newLinkedHashMap(Math.max(0, document.substanceCount()));
    for (Substance substance : document.substances()) {
      String dtxsid = substance == null ? null : substance.getDtxsid();
      if (substance == null || dtxsid == null) {
        throw new IOException("the CompTox cache holds a substance without an identifier");
      }
      if (substances.put(dtxsid, substance) != null) {
        throw new IOException("Duplicate CompTox cache identifier");
      }
    }
    if (substances.size() != document.substanceCount()) {
      throw new IOException("the CompTox cache holds " + substances.size() + " distinct substances and declares "
          + document.substanceCount());
    }
    String defect = SubstanceRegistry.defectIn(substances.keySet(), substances);
    if (defect != null) {
      throw new IOException("the CompTox cache is incomplete: " + defect);
    }

    try {
      return new Snapshot(expectedSource, Instant.parse(document.retrievedAt()),
          Collections.unmodifiableMap(substances));
    } catch (DateTimeException e) {
      throw new IOException("the CompTox cache has an unreadable retrieval time", e);
    }
  }

  /** Replaces the stored generation. On failure the one already stored is left as it was. */
  void write(Snapshot snapshot) throws IOException {
    Document document = new Document(FORMAT_VERSION, snapshot.source(),
        snapshot.retrievedAt().toString(), snapshot.substances().size(),
        new ArrayList<>(snapshot.substances().values()));

    Path directory = file.getParent();
    if (directory == null) {
      throw new IOException("the CompTox cache path names no file: " + file);
    }
    if (!Files.isDirectory(directory)) {
      Files.createDirectories(directory);
    }
    // The same directory keeps the rename within one file system, which an atomic rename requires.
    Path temporary = Files.createTempFile(directory, file.getFileName() + ".", ".tmp");
    try {
      try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
        BufferedOutputStream out = new BufferedOutputStream(Channels.newOutputStream(channel), 64 * 1024);
        JsonMapper.STRICT_MAPPER.writer()
            .without(JsonGenerator.Feature.AUTO_CLOSE_TARGET)
            .writeValue(out, document);
        out.flush();
        // Without this, a crash after the rename could leave the new name on content never stored.
        channel.force(true);
      }
      Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
    } finally {
      Files.deleteIfExists(temporary);
    }
  }
}
