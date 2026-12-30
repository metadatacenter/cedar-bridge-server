package org.metadatacenter.cedar.bridge.resources;

import com.fasterxml.jackson.core.type.TypeReference;
import org.jspecify.annotations.Nullable;
import org.metadatacenter.util.json.JsonMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.codec.CharEncoding;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ParseException;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.metadatacenter.config.CedarConfig;
import org.metadatacenter.constant.HttpConstants;
import org.metadatacenter.util.http.ProxyUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Loads {@code PFASSTRUCTV6} membership (~21,029 DTXSIDs) and minimal chemical details from the
 * EPA CTX Chemical API into an in-memory map keyed by DTXSID:
 *  1) GET list -> array of DTXSIDs
 *  2) POST batch -> array of detail objects (mapped to Substance)
 *
 * Configure in CedarConfig:
 *   externalAuthorities.epaCompTox.apiPrefix = "https://comptox.epa.gov/ctx-api/"
 *   externalAuthorities.epaCompTox.apiKey    = "<CTX_API_KEY>"
 *
 * <p>Given a cache file, the registry also stores each load and can serve the stored one until the
 * EPA answers. A load must then be complete to be accepted, because it replaces the generation a
 * later outage would fall back to. Without a cache file an incomplete load is served, with a warning.
 */
public class SubstanceRegistry {

  private static final Logger log = LoggerFactory.getLogger(SubstanceRegistry.class);

  /** Pinned versioned EPA CompTox PFAS structure list (never the floating {@code PFASSTRUCT} alias). */
  public static final String PFASSTRUCT_LIST_NAME = "PFASSTRUCTV6";

  /** Returns JSON array of DTXSIDs for the pinned PFAS structure list (V6). */
  private static final String PFASSTRUCT_URL_SUFFIX =
      "chemical/list/chemicals/search/by-listname/" + PFASSTRUCT_LIST_NAME;

  /** Batch details by DTXSID (POST body: ["DTXSID...", ...]) */
  private static final String DTXSID_BATCH_LOOKUP_URL_SUFFIX =
      "chemical/detail/search/by-dtxsid/";

  private static final int BATCH_SIZE = 1000;

  private static final Pattern DTXSID = Pattern.compile("DTXSID\\d+");

  private final String apiKey;
  private final String apiPrefix;
  private final String pfasStructUrl;
  private final String dtxsidBatchLookupUrl;

  private final @Nullable SubstanceRegistryCache cache;

  /** One load, replaced whole so that no reader sees part of the next one. */
  private record Generation(Map<String, Substance> substances, Instant retrievedAt, boolean fromCache) {}

  // Single source of truth. Null until there is something to serve.
  private volatile @Nullable Generation generation = null;

  // Why the cache could not be read or written, or null when it last could.
  private volatile @Nullable String cacheError = null;

  // Why the registry is in the state it is in. Written by SubstanceRegistryLoader,
  // read by the health check (to describe the condition) and by PfasAuthority
  // (to tell a caller when it is worth trying again).
  private volatile int failedAttempts = 0;
  private volatile @Nullable String lastError = null;
  private volatile long backoffMs = 0L;
  private volatile long nextAttemptAtMs = 0L;

  /**
   * A consistent snapshot of what the loader has managed so far.
   *
   * @param loaded          whether PFAS lookups can be served
   * @param substanceCount  how many substances are held
   * @param failedAttempts  consecutive failures; 0 before the first attempt finishes
   * @param lastError       the most recent failure's message, or null if none
   * @param backoffMs       the wait the loader applied after the last failure
   * @param nextAttemptAtMs epoch millis of the next scheduled retry, or 0 if none is scheduled
   * @param fromCache       whether what is held was read from the cache, not yet from the EPA
   * @param retrievedAt     when what is held was retrieved from the EPA, or null when nothing is held
   * @param cacheError      why the cache could not be read or written, or null if there is no such error
   */
  public record LoadStatus(boolean loaded, int substanceCount, int failedAttempts, @Nullable String lastError,
                           long backoffMs, long nextAttemptAtMs, boolean fromCache, @Nullable Instant retrievedAt,
                           @Nullable String cacheError) {

    /** The status of a registry without a cache. */
    public LoadStatus(boolean loaded, int substanceCount, int failedAttempts, @Nullable String lastError,
                      long backoffMs, long nextAttemptAtMs) {
      this(loaded, substanceCount, failedAttempts, lastError, backoffMs, nextAttemptAtMs, false, null, null);
    }

    /** Whether the loader is still waiting, as opposed to having an attempt due or in flight. */
    public boolean waitingToRetry(long nowMs) {
      return nextAttemptAtMs > nowMs;
    }

    /**
     * How long a caller should wait before asking again, in seconds, or empty when no retry is
     * scheduled at all.
     *
     * <p>While the loader is waiting, that is the remaining wait. Once the attempt is due it is the
     * backoff interval instead, because the attempt is running and, if it fails as the last one
     * did, that interval is what follows. Reporting the remaining wait in that state collapses to
     * "1 second" — which is what a failing attempt that takes longer than its own backoff produces,
     * and it would invite a client to hammer an endpoint whose answer cannot change for minutes.
     */
    public java.util.OptionalLong retryAfterSeconds(long nowMs) {
      if (nextAttemptAtMs <= 0L) {
        return java.util.OptionalLong.empty();
      }
      long millis = waitingToRetry(nowMs) ? nextAttemptAtMs - nowMs : backoffMs;
      return java.util.OptionalLong.of(Math.max(1L, (millis + 999L) / 1000L));
    }
  }

  public SubstanceRegistry(CedarConfig cedarConfig) {
    this(cedarConfig, null);
  }

  /** @param cacheFile where to keep the last complete load, or null to keep it in memory only */
  public SubstanceRegistry(CedarConfig cedarConfig, @Nullable Path cacheFile) {
    this.cache = cacheFile == null ? null : new SubstanceRegistryCache(cacheFile);
    this.apiKey = cedarConfig.getExternalAuthorities().getEpaCompTox().getApiKey();
    this.apiPrefix = cedarConfig.getExternalAuthorities().getEpaCompTox().getApiPrefix();
    this.pfasStructUrl = this.apiPrefix + PFASSTRUCT_URL_SUFFIX;
    this.dtxsidBatchLookupUrl = this.apiPrefix + DTXSID_BATCH_LOOKUP_URL_SUFFIX;
  }

  public Map<String, Substance> getSubstanceInfoByDtxsid() {
    Generation held = generation;
    return held == null ? Map.of() : held.substances();
  }

  /** Whether PFAS lookups can be served, from the EPA's answer or from the cache. */
  public boolean isLoaded() {
    return generation != null;
  }

  /** Whether the EPA has yet to answer since this server started, whatever the cache supplied. */
  boolean awaitsLiveLoad() {
    Generation held = generation;
    return held == null || held.fromCache();
  }

  public LoadStatus getLoadStatus() {
    Generation held = generation;
    return new LoadStatus(held != null, held == null ? 0 : held.substances().size(), failedAttempts, lastError,
        backoffMs, nextAttemptAtMs, held != null && held.fromCache(), held == null ? null : held.retrievedAt(),
        cacheError);
  }

  /**
   * Serves the stored generation when nothing is held yet. An unusable cache is reported and
   * otherwise treated as an absent one, so it cannot keep the live load from being attempted.
   */
  void restoreFromCache() {
    if (cache == null || generation != null) {
      return;
    }
    try {
      SubstanceRegistryCache.Snapshot stored = cache.read(pfasStructUrl);
      if (stored != null) {
        generation = new Generation(stored.substances(), stored.retrievedAt(), true);
        log.info("CompTox: serving {} cached substances retrieved at {} until the EPA CTX API answers",
            stored.substances().size(), stored.retrievedAt());
      }
      cacheError = null;
    } catch (IOException | RuntimeException e) {
      cacheError = "not read: " + e.getMessage();
      log.warn("CompTox: the cache was not read: {}", e.getMessage(), e);
    }
  }

  /** Called by the loader after a failed attempt, with the backoff it is about to apply. */
  public void recordLoadFailure(int failedAttempts, @Nullable String lastError, long backoffMs, long nextAttemptAtMs) {
    this.failedAttempts = failedAttempts;
    this.lastError = lastError;
    this.backoffMs = backoffMs;
    this.nextAttemptAtMs = nextAttemptAtMs;
  }

  /** Forgets what is held in memory. A stored generation stays for the next start. */
  public void clearSubstances() {
    generation = null;
    cacheError = null;
    failedAttempts = 0;
    lastError = null;
    backoffMs = 0L;
    nextAttemptAtMs = 0L;
  }

  /**
   * Loads {@code PFASSTRUCTV6} into memory.
   * Step 1: GET list to retrieve all DTXSIDs.
   * Step 2: POST batches of DTXSIDs to fetch details (projection defaults to chemicaldetailstandard).
   *
   * <p>What is held changes only once every batch has arrived, so a load that fails leaves it serving.
   */
  public void loadSubstances() throws Exception {
    final Map<String, String> headers = new HashMap<>();
    headers.put("Accept", MediaType.APPLICATION_JSON);
    if (apiKey != null && !apiKey.isEmpty()) {
      headers.put("x-api-key", apiKey);
    }

    // ---- 1) Fetch PFASSTRUCTV6 DTXSIDs ----
    // The EPA CTX API owns these payloads and adds fields to them, so the reads take the tolerant
    // policy.
    ObjectMapper mapper = JsonMapper.TOLERANT_MAPPER;
    final List<String> dtxsids;
    try (ClassicHttpResponse proxyResponse = ProxyUtil.proxyGet(pfasStructUrl, headers)) {
      int statusCode = proxyResponse.getCode();
      if (statusCode != HttpConstants.OK) {
        throw new RuntimeException("Failed to fetch " + PFASSTRUCT_LIST_NAME + " list from EPA CTX API: HTTP " + statusCode);
      }

      HttpEntity entity = proxyResponse.getEntity();
      if (entity == null) {
        throw new RuntimeException(PFASSTRUCT_LIST_NAME + " response entity from EPA CTX API is null");
      }

      String json = EntityUtils.toString(entity, CharEncoding.UTF_8);
      dtxsids = mapper.readValue(json, new TypeReference<List<String>>() {});
    }
    if (dtxsids == null) {
      throw new RuntimeException(PFASSTRUCT_LIST_NAME + " response from EPA CTX API holds no list");
    }

    Set<String> uniqueDtxsids = LinkedHashSet.newLinkedHashSet(dtxsids.size());
    for (String id : dtxsids) {
      if (cache != null && (id == null || !DTXSID.matcher(id).matches() || !uniqueDtxsids.add(id))) {
        throw new IOException("Malformed CompTox identifier list");
      }
      if (cache == null) {
        uniqueDtxsids.add(id);
      }
    }

    final Map<String, Substance> substances = LinkedHashMap.newLinkedHashMap(dtxsids.size());

    // ---- 2) Batch-lookup details for those DTXSIDs ----
    headers.put(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON);

    for (int i = 0; i < dtxsids.size(); i += BATCH_SIZE) {
      List<String> batch = dtxsids.subList(i, Math.min(i + BATCH_SIZE, dtxsids.size()));
      String payloadJson = mapper.writeValueAsString(batch);

      final List<Substance> subs;
      try (ClassicHttpResponse detailResponse = ProxyUtil.proxyPost(dtxsidBatchLookupUrl, headers, payloadJson)) {
        int detailStatus = detailResponse.getCode();

        // A batch that did not arrive fails the load, which the loader then retries. Skipping it
        // counted a registry with none of its substances as loaded, and nothing asked again.
        if (detailStatus != HttpConstants.OK) {
          throw new RuntimeException("CompTox batch starting at " + i + " failed: HTTP " + detailStatus);
        }
        log.info("CompTox batch starting at {} loaded.", i);

        HttpEntity detailEntity = detailResponse.getEntity();
        if (detailEntity == null) {
          throw new RuntimeException("CompTox batch starting at " + i + " returned an empty response");
        }

        String detailJson = EntityUtils.toString(detailEntity, CharEncoding.UTF_8);

        // Endpoint returns an array of detail objects; unknown fields ignored by the tolerant policy
        subs = mapper.readValue(detailJson, new TypeReference<List<Substance>>() {});
      }
      if (subs == null) {
        throw new RuntimeException("CompTox batch starting at " + i + " holds no list of details");
      }

      if (cache != null && subs.size() != batch.size()) {
        throw new IOException("Incomplete CompTox detail batch");
      }
      Set<String> batchSet = cache != null ? new HashSet<>(batch) : Set.of();
      for (Substance s : subs) {
        if (s == null || s.getDtxsid() == null) {
          if (cache != null) throw new IOException("Missing CompTox detail identifier");
          continue;
        }
        if (cache != null && (substances.containsKey(s.getDtxsid()) || !batchSet.contains(s.getDtxsid()))) {
          throw new IOException("Unexpected or duplicate CompTox detail identifier");
        }
        substances.put(s.getDtxsid(), s);
      }
    }

    String defect = defectIn(uniqueDtxsids, substances);
    if (defect != null) {
      if (cache != null) {
        throw new RuntimeException("The EPA CTX API's answer is incomplete: " + defect);
      }
      log.warn("CompTox: serving an incomplete load: {}", defect);
    }

    Generation loaded = new Generation(Collections.unmodifiableMap(substances), Instant.now(), false);
    failedAttempts = 0;
    lastError = null;
    backoffMs = 0L;
    nextAttemptAtMs = 0L;
    generation = loaded;
    store(loaded);
  }

  /** Stores a load. One that cannot be stored is still served, and the stored one stays. */
  private void store(Generation loaded) {
    if (cache == null) {
      return;
    }
    try {
      cache.write(new SubstanceRegistryCache.Snapshot(pfasStructUrl, loaded.retrievedAt(), loaded.substances()));
      cacheError = null;
    } catch (IOException | RuntimeException e) {
      cacheError = "not updated: " + e.getMessage();
      log.warn("CompTox: the cache was not updated: {}", e.getMessage(), e);
    }
  }

  /**
   * What keeps the substances from being a complete answer for the listed identifiers, or null when
   * nothing does. Every listed identifier needs a named substance, and no other substance may be held.
   */
  static @Nullable String defectIn(Set<String> listed, Map<String, Substance> substances) {
    if (listed.isEmpty()) {
      return "the PFAS list is empty";
    }
    for (String dtxsid : listed) {
      if (dtxsid == null || !DTXSID.matcher(dtxsid).matches()) {
        return "the PFAS list holds a value that is not a DTXSID";
      }
      Substance substance = substances.get(dtxsid);
      if (substance == null) {
        return "no details for " + dtxsid;
      }
      String name = substance.getPreferredName();
      if (name == null || name.isBlank()) {
        return "no preferred name for " + dtxsid;
      }
    }
    if (substances.size() != listed.size()) {
      return "details for a substance the PFAS list does not hold";
    }
    return null;
  }
}
