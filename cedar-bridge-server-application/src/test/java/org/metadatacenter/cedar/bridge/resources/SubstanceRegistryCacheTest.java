package org.metadatacenter.cedar.bridge.resources;

import com.codahale.metrics.health.HealthCheck;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.metadatacenter.config.CedarConfig;
import org.metadatacenter.util.json.JsonMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The registry's last complete load outlives an EPA outage and a restart, and nothing incomplete or
 * foreign takes its place. The EPA is a stub on a local port.
 */
@Tag("integration")
public class SubstanceRegistryCacheTest {

  private static final HttpServer EPA = startEpa();
  private static final String PREFIX = "http://127.0.0.1:" + EPA.getAddress().getPort() + "/ctx/";
  private static final String API_KEY = "a-key-that-must-not-be-stored";

  private record Reply(int status, String body) {}

  private static final Reply UNAVAILABLE = new Reply(503, "{}");
  private static final Reply TWO_LISTED = new Reply(200, "[\"DTXSID1\", \"DTXSID2\"]");

  private static volatile Reply list = TWO_LISTED;

  /** The answer to a batch of details, or null to describe every substance asked for. */
  private static volatile Reply details = null;

  @TempDir
  Path directory;

  @BeforeEach
  public void theEpaAnswers() {
    list = TWO_LISTED;
    details = null;
  }

  @AfterAll
  public static void stopEpa() {
    EPA.stop(0);
  }

  // ---- surviving an outage --------------------------------------------------------------------

  @Test
  public void aRestartDuringAnOutageServesTheLastCompleteLoad() throws Exception {
    Instant retrievedAt = loadAndStore().getLoadStatus().retrievedAt();
    list = UNAVAILABLE;

    SubstanceRegistry restarted = registry(cacheFile());
    SubstanceRegistryLoader loader = new SubstanceRegistryLoader(restarted);
    loader.start();
    try {
      await(() -> restarted.getLoadStatus().failedAttempts() > 0);

      SubstanceRegistry.LoadStatus status = restarted.getLoadStatus();
      assertTrue(status.loaded());
      assertTrue(status.fromCache());
      assertEquals(retrievedAt, status.retrievedAt());
      assertEquals(Set.of("DTXSID1", "DTXSID2"), restarted.getSubstanceInfoByDtxsid().keySet());
      Substance substance = restarted.getSubstanceInfoByDtxsid().get("DTXSID2");
      assertEquals("Substance DTXSID2", substance.getPreferredName());
      assertEquals("KEY-DTXSID2", substance.getInchiKey());
      assertEquals(414.07, substance.getMolecularWeight());

      // The cache serves meanwhile, and the loader still brings in the EPA's own answer.
      list = new Reply(200, "[\"DTXSID1\", \"DTXSID2\", \"DTXSID3\"]");
      await(() -> Files.readString(cacheFile()).contains("DTXSID3"));
      assertFalse(restarted.awaitsLiveLoad());
      assertEquals(3, restarted.getSubstanceInfoByDtxsid().size());
      assertEquals(0, restarted.getLoadStatus().failedAttempts());
    } finally {
      loader.stop();
    }
    assertFalse(restarted.isLoaded());
    assertTrue(Files.exists(cacheFile()), "stopping forgets what is in memory and keeps the file");
  }

  @Test
  public void periodicRefreshKeepsServingThePreviousCompleteGenerationUntilRecovery() throws Exception {
    SubstanceRegistry current = registry(cacheFile());
    SubstanceRegistryLoader loader = new SubstanceRegistryLoader(current, java.time.Duration.ofMillis(80));
    loader.start();
    try {
      await(() -> Files.exists(cacheFile()));
      list = UNAVAILABLE;
      await(() -> current.getLoadStatus().failedAttempts() > 0);
      assertTrue(current.isLoaded());
      assertEquals(2, current.getSubstanceInfoByDtxsid().size());
      list = ok("[\"DTXSID3\"]");
      await(() -> Files.readString(cacheFile()).contains("DTXSID3"));
      assertEquals(Set.of("DTXSID3"), current.getSubstanceInfoByDtxsid().keySet());
      assertEquals(0, current.getLoadStatus().failedAttempts());
    } finally {
      loader.stop();
    }
  }

  static Stream<Arguments> unusableAnswers() {
    return Stream.of(
        arguments("duplicate list entry", ok("[\"DTXSID1\",\"DTXSID1\"]"), null),
        arguments("duplicate detail row", TWO_LISTED, ok("""
            [{"dtxsid":"DTXSID1","preferredName":"One"},{"dtxsid":"DTXSID2","preferredName":"Two"},
             {"dtxsid":"DTXSID1","preferredName":"Another"}]""")),
        arguments("list refused", UNAVAILABLE, null),
        arguments("list is not JSON", ok("<html>maintenance</html>"), null),
        arguments("list is an object", ok("{\"error\": \"later\"}"), null),
        arguments("list is null", ok("null"), null),
        arguments("list is empty", ok("[]"), null),
        arguments("list holds null", ok("[\"DTXSID1\", null]"), ok(described("DTXSID1"))),
        arguments("list holds another identifier", ok("[\"DTXSID1\", \"50-00-0\"]"), null),
        arguments("details refused", TWO_LISTED, UNAVAILABLE),
        arguments("details truncated", TWO_LISTED, ok("[{\"dtxsid\": \"DTXSID1\"")),
        arguments("details are null", TWO_LISTED, ok("null")),
        arguments("details omit a substance", TWO_LISTED, ok(described("DTXSID1"))),
        arguments("details omit a name", TWO_LISTED, ok("""
            [{"dtxsid": "DTXSID1", "preferredName": "One"}, {"dtxsid": "DTXSID2", "preferredName": " "}]""")),
        arguments("details add a substance", TWO_LISTED, ok(described("DTXSID1", "DTXSID2", "DTXSID3"))));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("unusableAnswers")
  public void anUnusableAnswerReplacesNeitherWhatIsServedNorWhatIsStored(String answer, Reply listed, Reply described)
      throws Exception {
    SubstanceRegistry registry = loadAndStore();
    Map<String, Substance> served = registry.getSubstanceInfoByDtxsid();
    byte[] stored = Files.readAllBytes(cacheFile());

    list = listed;
    details = described;
    assertThrows(Exception.class, registry::loadSubstances);

    assertTrue(registry.isLoaded());
    assertEquals(served, registry.getSubstanceInfoByDtxsid());
    assertArrayEquals(stored, Files.readAllBytes(cacheFile()));
  }

  // ---- what is stored -------------------------------------------------------------------------

  @Test
  public void aLaterLoadReplacesTheStoredOneAndLeavesNoOtherFile() throws Exception {
    SubstanceRegistry registry = loadAndStore();
    list = ok("[\"DTXSID3\"]");
    registry.loadSubstances();

    SubstanceRegistry restarted = registry(cacheFile());
    restarted.restoreFromCache();

    assertEquals(Set.of("DTXSID3"), restarted.getSubstanceInfoByDtxsid().keySet());
    assertEquals(List.of(cacheFile()), files());
  }

  @Test
  public void theApiKeyIsNotStored() throws Exception {
    loadAndStore();
    assertFalse(Files.readString(cacheFile()).contains(API_KEY));
  }

  @Test
  public void aLoadThatCannotBeStoredIsStillServed() throws Exception {
    // A directory that is not empty stands where the file belongs, so the rename over it fails.
    Files.createDirectories(cacheFile().resolve("occupied"));

    SubstanceRegistry registry = loadAndStore();

    assertTrue(registry.isLoaded());
    assertNotNull(registry.getLoadStatus().cacheError());
    assertTrue(CompToxHealthCheck.describe(registry.getLoadStatus(), 0L).contains("Cache not updated"));
    assertEquals(List.of(cacheFile()), files(), "the temporary file is removed");
  }

  // ---- what is read back ----------------------------------------------------------------------

  static Stream<Arguments> unusableDocuments() {
    return Stream.of(
        arguments("another source", edit(document -> document.put("source", "http://127.0.0.1:1/other"))),
        arguments("no source", edit(document -> document.remove("source"))),
        arguments("another format", edit(document -> document.put("formatVersion", 2))),
        arguments("no retrieval time", edit(document -> document.remove("retrievedAt"))),
        arguments("an unreadable retrieval time", edit(document -> document.put("retrievedAt", "yesterday"))),
        arguments("no substances", edit(document -> document.remove("substances"))),
        arguments("fewer substances than declared", edit(document -> document.withArray("substances").remove(0))),
        arguments("an unidentified substance", edit(document -> document.withArray("substances").addObject())),
        arguments("an unnamed substance",
            edit(document -> ((ObjectNode) document.withArray("substances").get(0)).remove("preferredName"))));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("unusableDocuments")
  public void anUnusableDocumentIsNotServedAndTheNextLoadReplacesIt(String defect, Consumer<ObjectNode> edit)
      throws Exception {
    loadAndStore();
    ObjectNode document = (ObjectNode) JsonMapper.STRICT_MAPPER.readTree(Files.readAllBytes(cacheFile()));
    edit.accept(document);
    Files.write(cacheFile(), JsonMapper.STRICT_MAPPER.writeValueAsBytes(document));

    assertIsNotServedAndTheNextLoadReplacesIt();
  }

  @Test
  public void aTruncatedFileIsNotServedAndTheNextLoadReplacesIt() throws Exception {
    loadAndStore();
    String stored = Files.readString(cacheFile());
    Files.writeString(cacheFile(), stored.substring(0, stored.length() / 2));

    assertIsNotServedAndTheNextLoadReplacesIt();
  }

  private void assertIsNotServedAndTheNextLoadReplacesIt() throws Exception {
    SubstanceRegistry registry = registry(cacheFile());
    registry.restoreFromCache();
    assertFalse(registry.isLoaded());
    assertNotNull(registry.getLoadStatus().cacheError());

    registry.loadSubstances();
    assertNull(registry.getLoadStatus().cacheError());

    SubstanceRegistry restarted = registry(cacheFile());
    restarted.restoreFromCache();
    assertTrue(restarted.isLoaded());
  }

  @Test
  public void anAbsentFileIsNoError() {
    SubstanceRegistry registry = registry(cacheFile());
    registry.restoreFromCache();
    assertFalse(registry.isLoaded());
    assertNull(registry.getLoadStatus().cacheError());
  }

  // ---- without a cache ------------------------------------------------------------------------

  /** An incomplete answer was served before there was a cache, and still is where none is configured. */
  @Test
  public void withoutACacheAnIncompleteLoadIsServedAndNothingIsStored() throws Exception {
    details = ok(described("DTXSID1"));
    SubstanceRegistry registry = registry(null);
    registry.restoreFromCache();
    registry.loadSubstances();

    assertEquals(Set.of("DTXSID1"), registry.getSubstanceInfoByDtxsid().keySet());
    assertFalse(registry.awaitsLiveLoad());
    assertEquals(List.of(), files());
  }

  // ---- readiness ------------------------------------------------------------------------------

  @Test
  public void readinessIsReportedApartFromTheHealthOfTheProcess() throws Exception {
    SubstanceRegistry registry = registry(cacheFile());
    HealthCheck.Result empty = new CompToxHealthCheck(registry).check();
    assertTrue(empty.isHealthy());
    assertEquals(Map.of("ready", false, "servedFrom", "none"), empty.getDetails());

    registry.loadSubstances();
    String retrievedAt = registry.getLoadStatus().retrievedAt().toString();
    HealthCheck.Result live = new CompToxHealthCheck(registry).check();
    assertTrue(live.isHealthy());
    assertEquals(Map.of("ready", true, "servedFrom", "live", "retrievedAt", retrievedAt), live.getDetails());

    SubstanceRegistry restarted = registry(cacheFile());
    restarted.restoreFromCache();
    restarted.recordLoadFailure(2, "HTTP 503", 2_000L, 10_000L);
    HealthCheck.Result cached = CompToxHealthCheck.resultFor(restarted.getLoadStatus(), 8_000L);
    assertTrue(cached.isHealthy());
    assertEquals(Map.of("ready", true, "servedFrom", "cache", "retrievedAt", retrievedAt), cached.getDetails());
    assertEquals("CompTox registry loaded: 2 substances from the cache, retrieved at " + retrievedAt
        + "; 2 consecutive failed attempts, last error: HTTP 503. Retrying in 2s", cached.getMessage());
  }

  @Test
  public void loadsCachesRestoresAndSearchesOverTwentyOneThousandPfasStructV6Substances() throws Exception {
    int count = 21_500;
    StringBuilder idList = new StringBuilder("[");
    for (int i = 1; i <= count; i++) {
      if (i > 1) {
        idList.append(',');
      }
      idList.append("\"DTXSID").append(i).append('"');
    }
    idList.append(']');
    list = ok(idList.toString());

    SubstanceRegistry registry = loadAndStore();
    assertEquals(count, registry.getSubstanceInfoByDtxsid().size());
    assertEquals("Substance DTXSID21500", registry.getSubstanceInfoByDtxsid().get("DTXSID21500").getPreferredName());

    SubstanceRegistry restarted = registry(cacheFile());
    restarted.restoreFromCache();
    assertTrue(restarted.isLoaded());
    assertEquals(count, restarted.getSubstanceInfoByDtxsid().size());

    var pfas = new org.metadatacenter.cedar.bridge.resources.extauth.PfasAuthority(restarted);
    var search = pfas.search("DTXSID21500", 0, 10);
    assertEquals(1L, search.totalCount());
    assertTrue(search.results().containsKey("https://comptox.epa.gov/dashboard/chemical/details/DTXSID21500"));
  }

  @Test
  public void rejectsRetiredPfasStructV5CacheAndReplacesWithPfasStructV6() throws Exception {
    loadAndStore();
    ObjectNode document = (ObjectNode) JsonMapper.STRICT_MAPPER.readTree(Files.readAllBytes(cacheFile()));
    document.put("source", PREFIX + "chemical/list/chemicals/search/by-listname/PFASSTRUCTV5");
    Files.write(cacheFile(), JsonMapper.STRICT_MAPPER.writeValueAsBytes(document));

    assertIsNotServedAndTheNextLoadReplacesIt();
    assertTrue(Files.readString(cacheFile()).contains("PFASSTRUCTV6"));
  }

  // ---- helpers --------------------------------------------------------------------------------

  private Path cacheFile() {
    return directory.resolve("comp-tox.json");
  }

  private List<Path> files() throws IOException {
    try (Stream<Path> files = Files.list(directory)) {
      return files.toList();
    }
  }

  private static SubstanceRegistry registry(Path cacheFile) {
    CedarConfig config = mock(CedarConfig.class, RETURNS_DEEP_STUBS);
    when(config.getExternalAuthorities().getEpaCompTox().getApiPrefix()).thenReturn(PREFIX);
    when(config.getExternalAuthorities().getEpaCompTox().getApiKey()).thenReturn(API_KEY);
    return new SubstanceRegistry(config, cacheFile);
  }

  private SubstanceRegistry loadAndStore() throws Exception {
    SubstanceRegistry registry = registry(cacheFile());
    registry.loadSubstances();
    return registry;
  }

  private static void await(Callable<Boolean> condition) throws Exception {
    long deadline = System.currentTimeMillis() + 10_000;
    while (!condition.call() && System.currentTimeMillis() < deadline) {
      Thread.sleep(20);
    }
    assertTrue(condition.call(), "the condition was not met in time");
  }

  private static Consumer<ObjectNode> edit(Consumer<ObjectNode> edit) {
    return edit;
  }

  private static Reply ok(String body) {
    return new Reply(200, body);
  }

  /** Details for each identifier, as the EPA sends them. */
  private static String described(String... dtxsids) {
    List<String> described = new ArrayList<>();
    for (String dtxsid : dtxsids) {
      described.add("{\"dtxsid\": \"" + dtxsid + "\", \"preferredName\": \"Substance " + dtxsid + "\", \"inchikey\": \"KEY-"
          + dtxsid + "\", \"molecularWeight\": 414.07, \"addedByTheEpaLater\": true}");
    }
    return "[" + String.join(", ", described) + "]";
  }

  private static HttpServer startEpa() {
    try {
      HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      server.createContext("/", SubstanceRegistryCacheTest::answer);
      server.start();
      return server;
    } catch (IOException e) {
      throw new IllegalStateException("Could not bind the stub EPA", e);
    }
  }

  private static void answer(HttpExchange exchange) throws IOException {
    String asked = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    Reply reply = list;
    if (exchange.getRequestMethod().equals("POST")) {
      reply = details;
      if (reply == null) {
        reply = ok(described(JsonMapper.STRICT_MAPPER.readValue(asked, new TypeReference<List<String>>() {})
            .toArray(String[]::new)));
      }
    }
    byte[] payload = reply.body().getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(reply.status(), payload.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(payload);
    }
  }
}
