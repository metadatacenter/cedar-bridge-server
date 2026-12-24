package org.metadatacenter.cedar.bridge.resources.extauth;

import com.codahale.metrics.MetricRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dropwizard.core.setup.Environment;
import io.dropwizard.testing.DropwizardTestSupport;
import io.dropwizard.testing.ResourceHelpers;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.metadatacenter.cedar.bridge.BridgeServerApplication;
import org.metadatacenter.cedar.bridge.BridgeServerConfiguration;
import org.metadatacenter.cedar.bridge.resources.SubstanceRegistry;
import org.metadatacenter.cedar.util.dw.ratelimit.QuotaStore;
import org.metadatacenter.cedar.util.dw.ratelimit.UserRateLimitFeature;
import org.metadatacenter.cedar.util.dw.ratelimit.UserRateLimits;
import org.metadatacenter.config.RateLimitConfig;
import org.metadatacenter.config.environment.CedarEnvironmentSource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A request that asks a registry on a credential the deployment holds is charged to the allowance all callers of
 * that authority share. One that reaches a registry on no credential, or reaches none, is not.
 */
@Tag("integration")
class AnonymousAllowanceTest {

  /** An authority served under {@code segment}, holding everything it is asked for that has no space in it. */
  private record Registry(String pathSegment, boolean spendsDeploymentCredential, List<String> asked)
      implements ExternalAuthority {
    @Override public String registryName() { return pathSegment; }
    @Override public boolean couldMatch(String query) { return !query.isBlank(); }
    @Override public boolean couldIdentify(String id) { return !id.contains(" "); }
    @Override public AuthoritySearchAnswer search(String query, int offset, int limit) {
      asked.add(pathSegment);
      return AuthoritySearchAnswer.nothing();
    }
    @Override public AuthorityDetailsAnswer details(String id) {
      asked.add(pathSegment);
      return AuthorityDetailsAnswer.notFound(new HashMap<>());
    }
  }

  private static final List<String> ASKED = Collections.synchronizedList(new ArrayList<>());
  private static final List<String> CHARGED = Collections.synchronizedList(new ArrayList<>());
  private static volatile boolean refusing;

  private static final QuotaStore STORE = new QuotaStore() {
    @Override public Decision acquire(String userId, String policy) { return new Decision(true, 0, policy); }
    @Override public Decision acquireAnonymous(String credential) {
      CHARGED.add(credential);
      return new Decision(!refusing, refusing ? 7 : 0, "anonymous");
    }
    @Override public void close() {}
  };

  static {
    redirectEnvironment();
  }

  private static void redirectEnvironment() {
    Map<String, String> environment = new HashMap<>(CedarEnvironmentSource.getAll());
    environment.put("CEDAR_BRIDGE_HTTP_PORT", "0");
    environment.put("CEDAR_BRIDGE_ADMIN_PORT", "0");
    environment.put("CEDAR_COMP_TOX_API_PREFIX", "http://127.0.0.1:1/");
    CedarEnvironmentSource.setOverride(environment);
  }

  public static class LimitedBridgeApplication extends BridgeServerApplication {
    @Override protected List<ExternalAuthority> createExternalAuthorities(SubstanceRegistry substanceRegistry) {
      return List.of(new Registry("orcid", true, ASKED), new Registry("ror", false, ASKED));
    }
    @Override public void runApp(BridgeServerConfiguration configuration, Environment environment) {
      super.runApp(configuration, environment);
      RateLimitConfig limits = new ObjectMapper().convertValue(
          Map.of("mode", "off", "anonymous", Map.of("mode", "enforce")), RateLimitConfig.class);
      environment.jersey().register(new UserRateLimitFeature(new UserRateLimits(limits, STORE, new MetricRegistry())));
    }
  }

  private static final DropwizardTestSupport<BridgeServerConfiguration> SERVER = new DropwizardTestSupport<>(
      LimitedBridgeApplication.class, ResourceHelpers.resourceFilePath("test-config.yml"));
  private static final HttpClient CLIENT = HttpClient.newHttpClient();

  @BeforeAll static void startServer() throws Exception {
    redirectEnvironment();
    SERVER.before();
  }

  @AfterAll static void stopServer() {
    SERVER.after();
  }

  @BeforeEach void reset() {
    ASKED.clear();
    CHARGED.clear();
    refusing = false;
  }

  private static final String ORCID = "{\"iri\":\"https://orcid.org/0000-0001-2345-6789\"}";
  private static final String ROR = "{\"iri\":\"https://ror.org/05a28rw58\"}";

  @Test void onlyARequestThatAsksARegistryOnAHeldCredentialIsCharged() throws Exception {
    assertEquals(200, send("/ext-auth/orcid/search-by-name?q=smith", null).statusCode());
    assertEquals(200, send("/ext-auth/orcid/0000-0001-2345-6789", null).statusCode());
    assertEquals(200, send("/ext-auth/orcid/verify", ORCID).statusCode());
    assertEquals(List.of("orcid", "orcid", "orcid"), CHARGED);

    CHARGED.clear();
    ASKED.clear();
    assertEquals(200, send("/ext-auth/ror/search-by-name?q=stanford", null).statusCode());
    assertEquals(200, send("/ext-auth/ror/verify", ROR).statusCode());
    assertEquals(List.of("ror", "ror"), ASKED);
    send("/ext-auth/orcid/not%20one", null);
    send("/ext-auth/nothing/x", null);
    assertEquals(List.of(), CHARGED, "a registry asked on no credential, or never asked, spends nothing");
  }

  /** Verification reports an outage as an unavailable answer. A refusal here is not one: the caller has to wait. */
  @Test void aUsedUpAllowanceIsRefusedOnEveryRouteWithoutAskingTheRegistry() throws Exception {
    refusing = true;
    for (var response : List.of(send("/ext-auth/orcid/search-by-name?q=smith", null),
        send("/ext-auth/orcid/0000-0001-2345-6789", null), send("/ext-auth/orcid/verify", ORCID))) {
      assertEquals(429, response.statusCode(), response.body());
      assertEquals("7", response.headers().firstValue("Retry-After").orElse(""));
      assertTrue(response.body().contains("rateLimitExceeded"), response.body());
    }
    assertEquals(List.of(), ASKED);
    assertEquals(200, send("/ext-auth/ror/search-by-name?q=stanford", null).statusCode());
  }

  /** Three of the seven registries are reached on a credential of the deployment's, as each authority declares. */
  @Test void theAuthoritiesThatHoldACredentialSaySo() {
    String unreachable = "http://127.0.0.1:1/";
    assertTrue(new OrcidAuthority(unreachable, unreachable, "id", "secret").spendsDeploymentCredential());
    assertTrue(new PubMedAuthority(unreachable, "key").spendsDeploymentCredential());
    assertTrue(new RridAuthority(unreachable, unreachable, "key").spendsDeploymentCredential());
    assertFalse(new DoiAuthority(unreachable).spendsDeploymentCredential());
    assertFalse(new NihGrantAuthority(unreachable).spendsDeploymentCredential());
  }

  private static HttpResponse<String> send(String route, @Nullable String body) throws Exception {
    HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + SERVER.getLocalPort() + route));
    if (body == null) request.GET();
    else request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
    return CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }
}
