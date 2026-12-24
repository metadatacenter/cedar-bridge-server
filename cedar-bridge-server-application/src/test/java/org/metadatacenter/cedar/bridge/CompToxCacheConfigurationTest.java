package org.metadatacenter.cedar.bridge;

import com.codahale.metrics.health.HealthCheck;
import com.sun.net.httpserver.HttpServer;
import io.dropwizard.testing.DropwizardTestSupport;
import io.dropwizard.testing.ResourceHelpers;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.metadatacenter.config.environment.CedarEnvironmentSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * The bridge stores its CompTox registry at the path its YAML gives, and stores nothing unless it
 * gives one.
 */
@Tag("integration")
public class CompToxCacheConfigurationTest {

  /** A CompTox registry on a local port, which lists and describes one substance. */
  private static final HttpServer COMP_TOX = startCompTox();

  static {
    // Must run before the test support boots the server, which reads these variables.
    Map<String, String> environment = new HashMap<>(CedarEnvironmentSource.getAll());
    environment.put("CEDAR_BRIDGE_HTTP_PORT", "0");
    environment.put("CEDAR_BRIDGE_ADMIN_PORT", "0");
    environment.put("CEDAR_COMP_TOX_API_PREFIX", "http://127.0.0.1:" + COMP_TOX.getAddress().getPort() + "/");
    CedarEnvironmentSource.setOverride(environment);
  }

  @TempDir
  static Path directory;

  private static Path cacheFile;
  private static DropwizardTestSupport<BridgeServerConfiguration> server;

  @BeforeAll
  public static void startServer() throws Exception {
    cacheFile = directory.resolve("cache").resolve("comp-tox.json");
    Path configuration = directory.resolve("config.yml");
    Files.writeString(configuration, Files.readString(Path.of(ResourceHelpers.resourceFilePath("test-config.yml")))
        + "\ncompToxCacheFile: '" + cacheFile + "'\n");
    server = new DropwizardTestSupport<>(BridgeServerApplicationTest.class, configuration.toString());
    server.before();
  }

  @AfterAll
  public static void stopServer() {
    server.after();
    COMP_TOX.stop(0);
  }

  @Test
  public void theConfiguredFileReceivesTheLoadAndTheServerReportsItselfReady() throws Exception {
    long deadline = System.currentTimeMillis() + 10_000;
    while (!Files.exists(cacheFile) && System.currentTimeMillis() < deadline) {
      Thread.sleep(20);
    }
    Assertions.assertTrue(Files.readString(cacheFile).contains("DTXSID1"));

    HealthCheck.Result result = server.getEnvironment().healthChecks().runHealthCheck("comp-tox");
    Assertions.assertTrue(result.isHealthy());
    Assertions.assertEquals(true, result.getDetails().get("ready"));
  }

  @Test
  public void nothingIsStoredByDefault() {
    Assertions.assertNull(new BridgeServerConfiguration().getCompToxCacheFile());
  }

  private static HttpServer startCompTox() {
    try {
      HttpServer registry = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      registry.createContext("/", exchange -> {
        byte[] payload = (exchange.getRequestMethod().equals("GET") ? "[\"DTXSID1\"]"
            : "[{\"dtxsid\": \"DTXSID1\", \"preferredName\": \"A substance\"}]").getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, payload.length);
        exchange.getResponseBody().write(payload);
        exchange.close();
      });
      registry.start();
      return registry;
    } catch (IOException e) {
      throw new IllegalStateException("Could not bind the stub CompTox registry", e);
    }
  }
}
