package org.metadatacenter.cedar.bridge.resources;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.sun.net.httpserver.HttpServer;
import org.apache.hc.core5.http.message.BasicClassicHttpResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.metadatacenter.bridge.CedarDataServices;
import org.metadatacenter.cedar.bridge.DataCiteFixtures;
import org.metadatacenter.cedar.bridge.resources.doi.DataCiteHttpClient;
import org.metadatacenter.cedar.bridge.resources.doi.DoiAnnotationWriter;
import org.metadatacenter.cedar.bridge.resources.doi.DoiRegistration;
import org.metadatacenter.cedar.bridge.resources.doi.DoiRegistrationState;
import org.metadatacenter.cedar.bridge.resources.doi.InMemoryDoiRegistrationStore;
import org.metadatacenter.exception.CedarProcessingException;
import org.metadatacenter.config.CedarConfig;
import org.metadatacenter.config.DataCiteConfig;
import org.metadatacenter.config.ServerConfig;
import org.metadatacenter.constant.LinkedData;
import org.metadatacenter.error.CedarErrorKey;
import org.metadatacenter.model.ModelNodeNames;
import org.metadatacenter.model.folderserver.basic.FolderServerArtifact;
import org.metadatacenter.rest.context.CedarRequestContext;
import org.metadatacenter.server.FolderServiceSession;
import org.metadatacenter.server.ResourcePermissionServiceSession;
import org.metadatacenter.server.security.model.permission.resource.ResourceCapability;
import org.metadatacenter.server.url.ResourceMicroserviceUrlProvider;
import org.metadatacenter.util.http.CedarError;
import org.metadatacenter.exception.CedarBadRequestException;
import org.metadatacenter.util.json.JsonMapper;
import org.mockito.ArgumentCaptor;

import jakarta.ws.rs.core.Response;
import javax.net.ssl.SSLSession;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Year;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Flow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Each case drives one of the three DOI routes in-process against scripted collaborators.
 *
 * <p>A stubbed client answers for DataCite, a local HTTP server answers for the resource server, mocked
 * workspace sessions settle eligibility, and the DOI records are kept in memory, so no case needs a
 * network or a DataCite account. Each DataCite call is scripted with one answer, which pins the exact
 * requests a route makes. DataCiteResourceTest and DoiMintingRecoveryTest drive the same routes against
 * a DataCite fake that keeps what it registers, through sequences of requests.
 */
@Tag("integration")
class DataCiteDoiRoutesTest {

  private static final String PREFIX = "10.5072";
  private static final String ENDPOINT = "https://api.test.datacite.org/dois";
  private static final String REPOSITORY_ID = "CEDAR.TEST";
  private static final String REPOSITORY_PASSWORD = "repository-password";
  private static final String BASIC_AUTH = "Basic " + Base64.getEncoder().encodeToString(
      (REPOSITORY_ID + ":" + REPOSITORY_PASSWORD).getBytes(StandardCharsets.UTF_8));
  private static final String OPENVIEW_BASE = "https://openview.metadatacenter.orgx/";
  private static final String USER_ID = "https://metadatacenter.org/users/6124554b-9c83-443c-8207-241d75b82f44";
  private static final String TEMPLATE_ID =
      "https://repo.metadatacenter.org/templates/f2c2d19d-d94c-420e-80bd-77a9d65e5dc7";
  private static final String SOURCE_UUID = "8bc64ab5-df6b-48c8-8c61-6c016245918e";
  private static final String SOURCE_ID = "https://repo.metadatacenter.org/template-instances/" + SOURCE_UUID;
  private static final String OPENVIEW_URL = OPENVIEW_BASE + "template-instances/" + SOURCE_UUID;
  private static final String FULL_ID_URL = OPENVIEW_BASE + "template-instances/"
      + URLEncoder.encode(SOURCE_ID, StandardCharsets.UTF_8);
  private static final String DRAFT_DOI = PREFIX + "/draft-0001";
  private static final String NEW_SUFFIX = "new-0001";
  private static final String NEW_DOI = PREFIX + "/" + NEW_SUFFIX;

  private static final ObjectNode DATACITE_TEMPLATE = DataCiteFixtures.templateDocument();
  private static final ObjectNode SOURCE_ARTIFACT = JsonMapper.STRICT_MAPPER.createObjectNode()
      .put("@id", SOURCE_ID).put("schema:name", "Source instance").put("schema:isBasedOn", TEMPLATE_ID)
      .set("@context", JsonMapper.STRICT_MAPPER.createObjectNode());

  private enum DataCiteCall { DRAFT_LOOKUP, METADATA_READ, CREATE, UPDATE }

  private record Reply(int status, String body) {}

  /** DataCite accepting the connection and never answering. */
  private static final Reply NO_ANSWER = new Reply(0, null);

  private record SentToDataCite(DataCiteCall call, URI uri, String contentType, String body) {}

  private final Map<DataCiteCall, Reply> dataCiteReplies = new EnumMap<>(DataCiteCall.class);
  private final List<SentToDataCite> sentToDataCite = new CopyOnWriteArrayList<>();
  private final List<String> sentToResource = new CopyOnWriteArrayList<>();
  private String attachmentValidationReply;
  private String validationReply = "{\"validates\":\"true\"}";
  private String templateReply = DATACITE_TEMPLATE.toString();
  private String sourceReply = SOURCE_ARTIFACT.toString();
  private int readStatus = 200;

  private HttpServer resourceServer;
  private CedarConfig config;
  private CedarDataServices dataServices;
  private DataCiteHttpClient dataCiteClient;
  private CedarRequestContext context;
  private ResourcePermissionServiceSession permissionSession;
  private FolderServiceSession folderSession;
  private DoiAnnotationWriter annotationWriter;
  private InMemoryDoiRegistrationStore registrations;
  private DataCiteResource resource;

  @BeforeEach
  void setUp() throws Exception {
    resourceServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    resourceServer.createContext("/", exchange -> {
      // Read the whole request before answering. A validation request carries the DataCite template,
      // and a reply sent while the client is still writing it closes the connection under the client,
      // which fails as a broken pipe wherever the socket buffers are smaller than the template.
      byte[] requestBody = exchange.getRequestBody().readAllBytes();
      String path = exchange.getRequestURI().getPath();
      String reply;
      int status = 200;
      if (path.startsWith("/artifact-validations/")) {
        sentToResource.add("validate");
        JsonNode candidate = JsonMapper.STRICT_MAPPER.readTree(requestBody).path("instance");
        reply = attachmentValidationReply != null && SOURCE_ID.equals(candidate.path("@id").asText())
            && "@nest".equals(candidate.at("/@context/_annotations").asText())
            && candidate.path("_annotations").has(ModelNodeNames.DATACITE_DOI_URI)
            ? attachmentValidationReply : validationReply;
      } else if (path.equals("/templates/" + TEMPLATE_ID)) {
        sentToResource.add("read template");
        reply = templateReply;
        status = readStatus;
      } else if (path.equals("/template-instances/" + SOURCE_ID)) {
        sentToResource.add("read source");
        reply = sourceReply;
        status = readStatus;
      } else {
        sentToResource.add("unexpected " + path);
        status = 404;
        reply = "{}";
      }
      byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "application/json");
      exchange.sendResponseHeaders(status, bytes.length);
      try (var output = exchange.getResponseBody()) {
        output.write(bytes);
      }
      exchange.close();
    });
    resourceServer.start();

    ServerConfig resourceConfig = mock(ServerConfig.class);
    when(resourceConfig.getBase()).thenReturn("http://127.0.0.1:" + resourceServer.getAddress().getPort() + "/");
    ResourceMicroserviceUrlProvider resourceUrls = new ResourceMicroserviceUrlProvider(resourceConfig);
    config = mock(CedarConfig.class, RETURNS_DEEP_STUBS);
    when(config.getMicroserviceUrlUtil().getResource()).thenReturn(resourceUrls);
    when(config.getLinkedDataUtil().resolveResourceId(anyString())).thenAnswer(call -> call.getArgument(0));
    when(config.getServers().getOpenview().getUriBase()).thenReturn(OPENVIEW_BASE);
    DataCiteConfig dataCite = config.getBridgeConfig().getDataCite();
    when(dataCite.isEnabled()).thenReturn(true);
    when(dataCite.getEndpointUrl()).thenReturn(ENDPOINT);
    when(dataCite.getRepositoryId()).thenReturn(REPOSITORY_ID);
    when(dataCite.getPassword()).thenReturn(REPOSITORY_PASSWORD);
    when(dataCite.getPrefix()).thenReturn(PREFIX);
    when(dataCite.getTemplateId()).thenReturn(TEMPLATE_ID);

    context = mock(CedarRequestContext.class, RETURNS_DEEP_STUBS);
    when(context.getAuthorizationHeader()).thenReturn("Bearer incoming-token");
    when(context.getGlobalRequestIdHeader()).thenReturn("doi-request-identity");
    when(context.getCedarUser().getId()).thenReturn(USER_ID);
    when(context.requireCedarUser()).thenCallRealMethod();

    dataServices = mock(CedarDataServices.class);
    permissionSession = mock(ResourcePermissionServiceSession.class);
    folderSession = mock(FolderServiceSession.class);
    FolderServerArtifact folderArtifact = mock(FolderServerArtifact.class);
    when(dataServices.getResourcePermissionServiceSession(context)).thenReturn(permissionSession);
    when(dataServices.getFolderServiceSession(context)).thenReturn(folderSession);
    when(permissionSession.userHasCapability(any(), eq(ResourceCapability.READ_RESOURCE))).thenReturn(true);
    when(permissionSession.userHasCapability(any(), eq(ResourceCapability.UPDATE_RESOURCE))).thenReturn(true);
    when(folderSession.findArtifactById(any())).thenReturn(folderArtifact);
    when(folderArtifact.isOpen()).thenReturn(true);

    dataCiteClient = mock(DataCiteHttpClient.class);
    when(dataCiteClient.send(any())).thenAnswer(call -> answerAsDataCite(call.getArgument(0)));

    annotationWriter = mock(DoiAnnotationWriter.class);
    when(annotationWriter.patch(anyString(), any(), anyString(), anyString())).thenReturn(new BasicClassicHttpResponse(200));
    registrations = new InMemoryDoiRegistrationStore();

    resource = newResource();
  }

  /** The resource over the scripted collaborators, reading the configuration as it stands. */
  private DataCiteResource newResource() {
    return new DataCiteResource(config, dataServices, dataCiteClient, annotationWriter, registrations,
        () -> NEW_SUFFIX) {
      @Override
      protected CedarRequestContext buildRequestContext() {
        return context;
      }
    };
  }

  @AfterEach
  void stopResourceServer() {
    resourceServer.stop(0);
  }

  // Registering a DOI

  @Test
  void createsADoiWhenDataCiteHoldsNoDraftForTheArtifact() throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, "{\"data\": [], \"meta\": {\"total\": 0}}"));
    String created = registered(NEW_DOI, "draft");
    dataCiteReplies.put(DataCiteCall.CREATE, new Reply(201, created));

    Response response = resource.createDoiRegistration(registration("draft"));

    assertEquals(201, response.getStatus());
    assertEquals(URI.create("https://doi.org/" + NEW_DOI), response.getLocation());
    Map<String, Object> entity = entity(response);
    assertEquals(NEW_DOI, entity.get("doiId"));
    assertEquals("https://doi.org/" + NEW_DOI, entity.get("doiName"));
    assertEquals(created, entity.get("dataCiteResponse"));

    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP, DataCiteCall.CREATE), calls());
    SentToDataCite post = sentToDataCite.get(1);
    assertEquals(URI.create(ENDPOINT), post.uri());
    assertEquals("application/vnd.api+json", post.contentType());
    JsonNode attributes = JsonMapper.STRICT_MAPPER.readTree(post.body()).path("data").path("attributes");
    assertEquals(PREFIX, attributes.path("prefix").asText());
    assertEquals(NEW_DOI, attributes.path("doi").asText(), "CEDAR names the DOI it reserved");
    assertEquals("draft", attributes.path("event").asText());
    assertEquals(OPENVIEW_URL, attributes.path("url").asText());
    assertEquals("John Doe", attributes.path("creators").path(0).path("name").asText());
    assertEquals("Required properties only", attributes.path("titles").path(0).path("title").asText());

    assertEquals(List.of("read source", "read template", "validate"), sentToResource);
    // Only a published DOI is recorded on the artifact, because a draft can still change.
    verifyNoInteractions(annotationWriter);
    assertRecorded(NEW_DOI, DoiRegistrationState.DRAFT);
  }

  /**
   * A draft begun before CEDAR recorded its DOIs is found by the draft lookup, updated rather than
   * duplicated, and recorded, so the artifact keeps it from then on.
   */
  @Test
  void updatesTheDraftDataCiteAlreadyHoldsAndRecordsThePublishedDoi() throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, draftLookup()));
    String updated = registered(DRAFT_DOI, "findable");
    dataCiteReplies.put(DataCiteCall.UPDATE, new Reply(200, updated));

    Response response = resource.createDoiRegistration(registration("publish"));

    assertEquals(201, response.getStatus());
    assertEquals(URI.create("https://doi.org/" + DRAFT_DOI), response.getLocation());
    Map<String, Object> entity = entity(response);
    assertEquals(DRAFT_DOI, entity.get("doiId"));
    assertEquals("https://doi.org/" + DRAFT_DOI, entity.get("doiName"));
    assertEquals(updated, entity.get("dataCiteResponse"));

    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP, DataCiteCall.UPDATE), calls());
    SentToDataCite put = sentToDataCite.get(1);
    assertEquals(URI.create(ENDPOINT + "/" + DRAFT_DOI), put.uri());
    assertEquals("application/vnd.api+json", put.contentType());
    JsonNode attributes = JsonMapper.STRICT_MAPPER.readTree(put.body()).path("data").path("attributes");
    assertEquals("publish", attributes.path("event").asText());
    assertEquals(OPENVIEW_URL, attributes.path("url").asText());

    ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
    ArgumentCaptor<String> command = ArgumentCaptor.forClass(String.class);
    verify(annotationWriter).patch(url.capture(), eq(context), command.capture(), anyString());
    assertEquals("http://127.0.0.1:" + resourceServer.getAddress().getPort() + "/template-instances/" + SOURCE_UUID + "/annotations",
        url.getValue());
    JsonNode recorded = JsonMapper.STRICT_MAPPER.readTree(command.getValue());
    assertEquals(false, recorded.has("@id"));
    assertEquals("https://doi.org/" + DRAFT_DOI, recorded.path("doi").asText());
    assertRecorded(DRAFT_DOI, DoiRegistrationState.ATTACHED);
  }

  /**
   * DataCite refuses a payload with a list of errors, most of which name the property at fault. The
   * user can act on all of them only if every one reaches the message.
   */
  @Test
  void relaysEveryErrorDataCiteGivesForARefusedPayload() throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, "{\"data\": []}"));
    // Whether DataCite refused the metadata or the DOI, which it holds already, a read of the DOI settles.
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(404, "{\"errors\": [{\"status\": \"404\"}]}"));
    dataCiteReplies.put(DataCiteCall.CREATE, new Reply(422, """
        {"errors": [
          {"status": "422", "source": "titles", "title": "Title can't be blank"},
          {"status": "422", "source": "creators", "title": "Creator can't be blank"},
          {"status": "422", "title": "This DOI has already been taken"}
        ]}
        """));

    Response response = resource.createDoiRegistration(registration("publish"));

    assertEquals(400, response.getStatus());
    CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
    assertEquals(CedarErrorKey.INVALID_INPUT.getValue(), error.errorKey);
    assertEquals("titles: Title can't be blank\n"
        + "creators: Creator can't be blank\n"
        + "This DOI has already been taken", error.message);
    assertEquals(3, ((JsonNode) error.objects.get("dataCiteErrors")).size());
    assertEquals("titles", ((JsonNode) error.objects.get("dataCiteErrors")).path(0).path("source").asText());
    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP, DataCiteCall.CREATE, DataCiteCall.METADATA_READ), calls());
    assertEquals(URI.create(ENDPOINT + "/" + NEW_DOI + "?affiliation=true"), sentToDataCite.get(2).uri());
    verifyNoInteractions(annotationWriter);
    assertRecorded(NEW_DOI, DoiRegistrationState.RESERVED);
  }

  /**
   * DataCite refusing the registration itself keeps its status, so the caller can act on it, and its
   * errors reach the caller in the shared error body rather than as a body of DataCite's own.
   */
  @Test
  void relaysARefusedRegistrationInTheSharedErrorBody() throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, "{\"data\": []}"));
    String conflict = """
        {"errors": [{"status": "409", "title": "The request conflicts with the DOI's state."}]}
        """;
    dataCiteReplies.put(DataCiteCall.CREATE, new Reply(409, conflict));

    Response response = resource.createDoiRegistration(registration("publish"));

    assertDataCiteRefusal(response, 409, 409, "DataCite refused the request with HTTP 409.\n"
        + "The request conflicts with the DOI's state.", conflict);
    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP, DataCiteCall.CREATE), calls());
    verifyNoInteractions(annotationWriter);
  }

  /**
   * A draft DataCite no longer holds was never findable, so its DOI is free to register again. The
   * artifact keeps the DOI its record holds rather than starting another.
   */
  @Test
  void registersADraftDataCiteNoLongerHoldsUnderTheSameDoi() throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, DRAFT_DOI, DoiRegistrationState.DRAFT, null, List.of()));
    dataCiteReplies.put(DataCiteCall.UPDATE, new Reply(404,
        "{\"errors\": [{\"status\": \"404\", \"title\": \"The resource you are looking for doesn't exist.\"}]}"));
    dataCiteReplies.put(DataCiteCall.CREATE, new Reply(201, registered(DRAFT_DOI, "draft")));

    Response response = resource.createDoiRegistration(registration("draft"));

    assertEquals(201, response.getStatus());
    assertEquals(DRAFT_DOI, entity(response).get("doiId"));
    assertEquals(List.of(DataCiteCall.UPDATE, DataCiteCall.CREATE), calls(), "the record replaces the draft lookup");
    assertEquals(DRAFT_DOI, JsonMapper.STRICT_MAPPER.readTree(sentToDataCite.get(1).body())
        .at("/data/attributes/doi").asText());
    assertRecorded(DRAFT_DOI, DoiRegistrationState.DRAFT);
  }

  /**
   * A refused repository credential, a rate limit on the deployment's account and DataCite's own
   * failures are nothing the caller can act on, so each is a bad gateway that still names DataCite's
   * status and carries its errors.
   */
  @ParameterizedTest
  @ValueSource(ints = {401, 403, 429, 500, 503})
  void reportsDataCitesOwnFailureToRegisterAsABadGateway(int status) throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, "{\"data\": []}"));
    String failed = "{\"errors\": [{\"status\": \"" + status + "\", \"title\": \"Refused\"}]}";
    dataCiteReplies.put(DataCiteCall.CREATE, new Reply(status, failed));

    Response response = resource.createDoiRegistration(registration("publish"));

    assertDataCiteRefusal(response, 502, status, failureExplanation(status) + "\nRefused", failed);
    verifyNoInteractions(annotationWriter);
  }

  /**
   * DataCite may register a DOI other than the one asked for. The record then holds the DOI DataCite
   * holds, so the next request updates that DOI rather than registering the reserved one a second time.
   */
  @Test
  void recordsTheDoiDataCiteRegisteredWhenItIsNotTheOneAskedFor() throws Exception {
    String chosen = PREFIX + "/chosen-by-datacite";
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, "{\"data\": []}"));
    dataCiteReplies.put(DataCiteCall.CREATE, new Reply(201, registered(chosen, "draft")));

    Response response = resource.createDoiRegistration(registration("draft"));

    assertEquals(201, response.getStatus());
    assertEquals(chosen, entity(response).get("doiId"));
    assertEquals(NEW_DOI, JsonMapper.STRICT_MAPPER.readTree(sentToDataCite.get(1).body())
        .at("/data/attributes/doi").asText(), "CEDAR asked for the DOI it reserved");
    assertRecorded(chosen, DoiRegistrationState.DRAFT);

    dataCiteReplies.put(DataCiteCall.UPDATE, new Reply(200, registered(chosen, "draft")));
    Response again = resource.createDoiRegistration(registration("draft"));

    assertEquals(201, again.getStatus());
    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP, DataCiteCall.CREATE, DataCiteCall.UPDATE), calls());
    assertEquals(URI.create(ENDPOINT + "/" + chosen), sentToDataCite.get(2).uri());
  }

  /**
   * DataCite refusing a draft's new metadata is the caller's to correct, as a refused registration is,
   * and the draft stays as DataCite held it, recorded and on nothing else.
   */
  @Test
  void relaysDataCitesRefusalOfADraftUpdate() throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, DRAFT_DOI, DoiRegistrationState.DRAFT, null, List.of()));
    dataCiteReplies.put(DataCiteCall.UPDATE, new Reply(422, """
        {"errors": [{"status": "422", "source": "titles", "title": "Title can't be blank"}]}
        """));

    Response response = resource.createDoiRegistration(registration("publish"));

    assertEquals(400, response.getStatus());
    CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
    assertEquals(CedarErrorKey.INVALID_INPUT.getValue(), error.errorKey);
    assertEquals("titles: Title can't be blank", error.message);
    assertEquals(List.of(DataCiteCall.UPDATE), calls());
    verifyNoInteractions(annotationWriter);
    assertRecorded(DRAFT_DOI, DoiRegistrationState.DRAFT);
  }

  /**
   * A reserved DOI is read before it is registered, in case an earlier attempt registered it. DataCite
   * failing that read, or limiting the deployment's account, is a bad gateway, and nothing is registered
   * on a guess.
   */
  @ParameterizedTest
  @ValueSource(ints = {429, 500, 503})
  void aFailedReadOfTheReservedDoiRegistersNothing(int status) throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, NEW_DOI, DoiRegistrationState.RESERVED, null, List.of()));
    String failed = "{\"errors\": [{\"status\": \"" + status + "\", \"title\": \"Refused\"}]}";
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(status, failed));

    Response response = resource.createDoiRegistration(registration("publish"));

    assertDataCiteRefusal(response, 502, status, failureExplanation(status) + "\nRefused", failed);
    assertEquals(List.of(DataCiteCall.METADATA_READ), calls());
    verifyNoInteractions(annotationWriter);
    assertRecorded(NEW_DOI, DoiRegistrationState.RESERVED);
  }

  @Test
  void reportsAnUnreadableDataCiteFailureAsABadGatewayWithoutErrors() throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, "{\"data\": []}"));
    dataCiteReplies.put(DataCiteCall.CREATE, new Reply(503, "<html>Service Unavailable</html>"));

    Response response = resource.createDoiRegistration(registration("publish"));

    assertDataCiteRefusal(response, 502, 503, "DataCite failed with HTTP 503.", null);
  }

  /**
   * The draft lookup is the bridge's own question rather than the caller's, so DataCite refusing it is a
   * bad gateway whatever DataCite answered. The message is the one the form has always shown, and the
   * body carries DataCite's status and errors.
   */
  @Test
  void reportsARefusedDraftLookupWithDataCitesErrors() throws Exception {
    String refused = "{\"errors\": [{\"status\": \"401\", \"title\": \"Bad credentials\"}]}";
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(401, refused));

    Response response = resource.createDOIStart(SOURCE_ID);

    assertEquals(502, response.getStatus());
    CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
    assertEquals(502, error.statusCode);
    assertNull(error.errorKey);
    assertEquals("The DataCite draft lookup failed", error.message);
    assertEquals(401, error.parameters.get("upstreamStatusCode"));
    assertEquals("DataCite", error.parameters.get("upstreamService"));
    assertEquals(JsonMapper.STRICT_MAPPER.readTree(refused).path("errors"), error.objects.get("dataCiteErrors"));
    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP), calls());
  }

  @Test
  void refusesPublicationWhenALegacyTemplateForbidsTheDoiAnnotation() throws Exception {
    attachmentValidationReply = "{\"validates\":false}";
    Response response = resource.createDoiRegistration(registration("publish"));
    assertEquals(400, response.getStatus());
    assertEquals(List.of("read source", "read template", "validate", "read template", "validate"), sentToResource);
    assertTrue(calls().isEmpty());
    assertTrue(registrations.find(SOURCE_ID).isEmpty());
  }

  @Test
  void sendsNothingToDataCiteWhenTheMetadataFailsValidation() throws Exception {
    validationReply = "{\"validates\":\"false\",\"errors\":[{\"message\":\"title is required\"}]}";

    Response response = resource.createDoiRegistration(registration("publish"));

    assertEquals(400, response.getStatus());
    assertEquals(List.of("read source", "read template", "validate"), sentToResource);
    assertTrue(sentToDataCite.isEmpty(), "invalid metadata must not reach DataCite: " + sentToDataCite);
    verifyNoInteractions(annotationWriter);
  }

  @Test
  void sendsNothingToDataCiteWhenTheCallerCannotEditTheArtifact() throws Exception {
    when(permissionSession.userHasCapability(any(), eq(ResourceCapability.UPDATE_RESOURCE))).thenReturn(false);

    Response response = resource.createDoiRegistration(registration("publish"));

    assertEquals(403, response.getStatus());
    CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
    assertEquals(CedarErrorKey.NO_WRITE_ACCESS_TO_ARTIFACT.getValue(), error.errorKey);
    assertEquals(List.of("read source"), sentToResource);
    assertTrue(sentToDataCite.isEmpty(), "an ineligible request must not reach DataCite: " + sentToDataCite);
    verifyNoInteractions(annotationWriter);
  }

  /**
   * An artifact that records a findable DOI gets no second one, since a DOI is permanent. Neither
   * route sends DataCite anything, and the refusal names the DOI the artifact has.
   */
  @Test
  void refusesASecondDoiForAnArtifactThatAlreadyHasOne() throws Exception {
    String held = "https://doi.org/" + PREFIX + "/held-0001";
    ObjectNode annotated = SOURCE_ARTIFACT.deepCopy();
    annotated.putObject(ModelNodeNames.ANNOTATIONS).putObject(ModelNodeNames.DATACITE_DOI_URI).put(LinkedData.ID, held);
    sourceReply = annotated.toString();

    List<Response> responses =
        List.of(resource.createDOIStart(SOURCE_ID), resource.createDoiRegistration(registration("publish")));

    for (Response response : responses) {
      assertEquals(409, response.getStatus());
      CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
      assertEquals(CedarErrorKey.DOI_ALREADY_EXISTS.getValue(), error.errorKey);
      assertEquals(held, error.parameters.get("doi"));
    }
    assertTrue(sentToDataCite.isEmpty(), "an artifact with a DOI must not reach DataCite: " + sentToDataCite);
    assertEquals(List.of("read template", "read source", "read source"), sentToResource,
        "the metadata of a refused registration is not validated");
    verifyNoInteractions(annotationWriter);
  }

  /**
   * DataCite not answering is a bad gateway. A registration it did not answer may still have been
   * made, so the message says the publication state is unknown, and nothing is recorded on the
   * artifact.
   */
  @Test
  void aDataCiteThatDoesNotAnswerLeavesARegistrationsStateUnknown() throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, "{\"data\": []}"));
    dataCiteReplies.put(DataCiteCall.CREATE, NO_ANSWER);
    dataCiteReplies.put(DataCiteCall.METADATA_READ, NO_ANSWER);

    Response registration = resource.createDoiRegistration(registration("publish"));
    Response read = resource.getDOIMetadata("https://doi.org/" + NEW_DOI);

    assertEquals(502, registration.getStatus());
    assertEquals("The DataCite DOI request failed; publication state is unknown",
        assertInstanceOf(CedarError.class, registration.getEntity()).message);
    assertEquals(502, read.getStatus());
    assertEquals("The DataCite metadata request failed", assertInstanceOf(CedarError.class, read.getEntity()).message);
    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP, DataCiteCall.CREATE, DataCiteCall.METADATA_READ), calls());
    verifyNoInteractions(annotationWriter);
    assertRecorded(NEW_DOI, DoiRegistrationState.RESERVED);
  }

  /**
   * The DOI is recorded before DataCite is asked, so a request repeated after a timeout reads it there.
   * DataCite holding it published means the first attempt registered it, and the retry records that DOI
   * on the artifact without asking DataCite to register anything.
   */
  @Test
  void aRetryAfterATimeoutFindsThePublishedDoiAndRecordsIt() throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, "{\"data\": []}"));
    dataCiteReplies.put(DataCiteCall.CREATE, NO_ANSWER);
    assertEquals(502, resource.createDoiRegistration(registration("publish")).getStatus());

    String published = registered(NEW_DOI, "findable");
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(200, published));
    Response retry = resource.createDoiRegistration(registration("publish"));

    assertEquals(201, retry.getStatus());
    assertEquals(NEW_DOI, entity(retry).get("doiId"));
    assertEquals(published, entity(retry).get("dataCiteResponse"));
    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP, DataCiteCall.CREATE, DataCiteCall.METADATA_READ), calls(),
        "the retry neither looks for a draft nor registers another DOI");
    assertAnnotated("https://doi.org/" + NEW_DOI);
    assertRecorded(NEW_DOI, DoiRegistrationState.ATTACHED);
  }

  /** DataCite not holding the reserved DOI means the first attempt never reached it, so the retry registers it. */
  @Test
  void aRetryAfterATimeoutRegistersTheReservedDoiDataCiteNeverReceived() throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, "{\"data\": []}"));
    dataCiteReplies.put(DataCiteCall.CREATE, NO_ANSWER);
    assertEquals(502, resource.createDoiRegistration(registration("draft")).getStatus());

    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(404, "{\"errors\": []}"));
    dataCiteReplies.put(DataCiteCall.CREATE, new Reply(201, registered(NEW_DOI, "draft")));
    Response retry = resource.createDoiRegistration(registration("draft"));

    assertEquals(201, retry.getStatus());
    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP, DataCiteCall.CREATE, DataCiteCall.METADATA_READ,
        DataCiteCall.CREATE), calls());
    for (int create : List.of(1, 3)) {
      assertEquals(NEW_DOI, JsonMapper.STRICT_MAPPER.readTree(sentToDataCite.get(create).body())
          .at("/data/attributes/doi").asText(), "both attempts register the one reserved DOI");
    }
    assertRecorded(NEW_DOI, DoiRegistrationState.DRAFT);
  }

  /**
   * A published DOI the resource server failed to record is recorded as published first, so the
   * reconciliationRequired answer names it, and repeating the publish request records it. The retry
   * validates nothing and asks DataCite nothing.
   */
  @Test
  void aRetryAfterAFailedRecordingRecordsTheSameDoiWithoutDataCite() throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, "{\"data\": []}"));
    String published = registered(NEW_DOI, "findable");
    dataCiteReplies.put(DataCiteCall.CREATE, new Reply(201, published));
    when(annotationWriter.patch(anyString(), any(), anyString(), anyString()))
        .thenReturn(new BasicClassicHttpResponse(500), new BasicClassicHttpResponse(200));

    Response failed = resource.createDoiRegistration(registration("publish"));

    assertEquals(502, failed.getStatus());
    CedarError error = assertInstanceOf(CedarError.class, failed.getEntity());
    assertEquals(true, error.parameters.get("reconciliationRequired"));
    assertEquals("https://doi.org/" + NEW_DOI, error.parameters.get("doi"));
    assertEquals(500, error.parameters.get("annotationStatus"));
    assertRecorded(NEW_DOI, DoiRegistrationState.PUBLISHED);

    sentToResource.clear();
    Response retry = resource.createDoiRegistration(registration("publish"));

    assertEquals(201, retry.getStatus());
    assertEquals(NEW_DOI, entity(retry).get("doiId"));
    assertEquals(published, entity(retry).get("dataCiteResponse"), "the answer DataCite gave the publication");
    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP, DataCiteCall.CREATE), calls());
    assertEquals(List.of("read source"), sentToResource);
    assertRecorded(NEW_DOI, DoiRegistrationState.ATTACHED);
  }

  /**
   * A draft request never writes the artifact. For a published DOI the artifact does not yet carry, it
   * names the DOI and says that a publish request records it.
   */
  @Test
  void aDraftRequestForAPublishedDoiRecordsNothing() throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, NEW_DOI, DoiRegistrationState.PUBLISHED, "{}", List.of()));

    List<Response> responses = List.of(resource.createDoiRegistration(registration("draft")),
        resource.createDOIStart(SOURCE_ID));

    for (Response response : responses) {
      assertEquals(409, response.getStatus());
      CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
      assertEquals(CedarErrorKey.DOI_ALREADY_EXISTS.getValue(), error.errorKey);
      assertEquals("https://doi.org/" + NEW_DOI, error.parameters.get("doi"));
      assertEquals(true, error.parameters.get("reconciliationRequired"));
    }
    assertTrue(sentToDataCite.isEmpty(), sentToDataCite.toString());
    verifyNoInteractions(annotationWriter);
    assertRecorded(NEW_DOI, DoiRegistrationState.PUBLISHED);
  }

  /** A source that identifies a folder rather than an artifact is refused as a bad request by both entry points. */
  @Test
  void bothEntryPointsRefuseASourceThatIsNotAnArtifact() throws Exception {
    String folder = "https://repo.metadatacenter.org/folders/7b1f7c58-3f8e-4bd4-9d43-0cbb54e3f3a1";

    CedarBadRequestException start = assertThrows(CedarBadRequestException.class,
        () -> resource.createDOIStart(folder));
    CedarBadRequestException register = assertThrows(CedarBadRequestException.class,
        () -> resource.createDOI(folder, "publish", JsonMapper.STRICT_MAPPER.createObjectNode()));

    for (CedarBadRequestException refusal : List.of(start, register)) {
      CedarError error = CedarError.from(refusal.getErrorPack(), null);
      assertEquals(400, error.statusCode);
      assertEquals(CedarErrorKey.INVALID_INPUT.getValue(), error.errorKey);
      assertEquals("A DOI can be minted only for a CEDAR artifact", error.message);
    }
    verifyNoInteractions(dataCiteClient, annotationWriter);
  }

  /** A resource server that refuses a read stops both entry points before eligibility, the record or DataCite. */
  @Test
  void bothEntryPointsStopAtAResourceDenialBeforeEligibilityOrMinting() throws Exception {
    readStatus = 403;
    templateReply = "{\"error\":\"forbidden\"}";
    sourceReply = "{\"error\":\"forbidden\"}";

    CedarProcessingException start = assertThrows(CedarProcessingException.class,
        () -> resource.createDOIStart(SOURCE_ID));
    CedarProcessingException register = assertThrows(CedarProcessingException.class,
        () -> resource.createDoiRegistration(registration("publish")));

    assertEquals("The resource server answered HTTP 403 when asked for the template " + TEMPLATE_ID + ".",
        CedarError.from(start.getErrorPack(), null).message);
    assertEquals("The resource server answered HTTP 403 when asked for the instance " + SOURCE_ID + ".",
        CedarError.from(register.getErrorPack(), null).message);
    assertEquals(403, CedarError.from(register.getErrorPack(), null).statusCode);
    verifyNoInteractions(dataServices, dataCiteClient, annotationWriter);
    assertTrue(registrations.find(SOURCE_ID).isEmpty());
  }

  /**
   * With DataCite switched off, every DOI route refuses the request and asks nothing of DataCite or
   * the resource server.
   */
  @Test
  void everyRouteRefusesWhileDataCiteIsSwitchedOff() throws Exception {
    when(config.getBridgeConfig().getDataCite().isEnabled()).thenReturn(false);
    DataCiteResource switchedOff = newResource();

    List<Response> responses = List.of(switchedOff.getDOIMetadata("https://doi.org/" + NEW_DOI),
        switchedOff.createDOIStart(SOURCE_ID), switchedOff.createDOI(SOURCE_ID, "publish", dataCiteInstance()));

    for (Response response : responses) {
      assertEquals(400, response.getStatus());
      CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
      assertEquals(CedarErrorKey.DATACITE_DOI_DISABLED.getValue(), error.errorKey);
    }
    assertTrue(sentToDataCite.isEmpty(), sentToDataCite.toString());
    assertTrue(sentToResource.isEmpty(), sentToResource.toString());
    verifyNoInteractions(annotationWriter);
  }

  // Reading a DOI's metadata

  @Test
  void readsBackWhatDataCiteHoldsForADoi() throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, NEW_DOI, DoiRegistrationState.ATTACHED, null, List.of()));
    // Read access alone is sufficient; write access is not required.
    when(permissionSession.userHasCapability(any(), eq(ResourceCapability.UPDATE_RESOURCE))).thenReturn(false);
    String held = registered(NEW_DOI, "findable");
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(200, held));

    Response response = resource.getDOIMetadata("https://doi.org/" + NEW_DOI);

    assertEquals(200, response.getStatus());
    assertEquals(JsonMapper.STRICT_MAPPER.readTree(held), response.getEntity());
    assertEquals(List.of(DataCiteCall.METADATA_READ), calls());
    assertEquals(URI.create(ENDPOINT + "/" + NEW_DOI + "?affiliation=true"), sentToDataCite.get(0).uri());
  }

  /**
   * A signed-in caller without read permission on the owning artifact is refused with 403 and
   * DataCite is never contacted with the deployment's credentials.
   */
  @Test
  void refusesMetadataReadWith403WhenCallerLacksReadAccessWithoutCallingDataCite() throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, NEW_DOI, DoiRegistrationState.DRAFT, null, List.of()));
    when(permissionSession.userHasCapability(any(), eq(ResourceCapability.READ_RESOURCE))).thenReturn(false);

    Response response = resource.getDOIMetadata("https://doi.org/" + NEW_DOI);

    assertEquals(403, response.getStatus());
    CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
    assertEquals(CedarErrorKey.NO_READ_ACCESS_TO_ARTIFACT.getValue(), error.errorKey);
    assertEquals(SOURCE_ID, String.valueOf(error.parameters.get("resourceId")));
    assertTrue(sentToDataCite.isEmpty(), "DataCite must never be contacted for an unauthorized caller");
  }

  /**
   * A DOI that does not belong to any CEDAR artifact is refused with 404 before DataCite is asked,
   * so no signed-in caller can spend the deployment's DataCite credential on arbitrary DOIs.
   */
  @Test
  void refusesMetadataReadWith404ForUnownedDoiWithoutCallingDataCite() throws Exception {
    Response response = resource.getDOIMetadata("https://doi.org/" + PREFIX + "/not-owned-by-cedar");

    assertEquals(404, response.getStatus());
    CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
    assertEquals(CedarErrorKey.RESOURCE_NOT_FOUND.getValue(), error.errorKey);
    assertEquals(PREFIX + "/not-owned-by-cedar", error.parameters.get("doi"));
    assertTrue(sentToDataCite.isEmpty(), "DataCite must never be contacted for an unowned DOI");
  }

  /**
   * If a registration exists but the owning artifact has been deleted from the graph, the read is
   * refused as 404 without contacting DataCite.
   */
  @Test
  void refusesMetadataReadWith404WhenOwningArtifactNoLongerExists() throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, NEW_DOI, DoiRegistrationState.DRAFT, null, List.of()));
    when(permissionSession.userHasCapability(any(), eq(ResourceCapability.READ_RESOURCE))).thenReturn(false);
    when(folderSession.findArtifactById(any())).thenReturn(null);

    Response response = resource.getDOIMetadata("https://doi.org/" + NEW_DOI);

    assertEquals(404, response.getStatus());
    CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
    assertEquals(CedarErrorKey.RESOURCE_NOT_FOUND.getValue(), error.errorKey);
    assertTrue(sentToDataCite.isEmpty(), "DataCite must never be contacted when owning artifact is gone");
  }

  /**
   * The route takes a DOI as its resolver URL, whose path is decoded once as a URL's is, or as the DOI
   * itself, and asks DataCite for exactly that DOI. A character a path cannot carry as itself is
   * encoded, so a question mark in a DOI is part of the DOI rather than the start of a query.
   */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "https://doi.org/10.5072/abcd-1234 | 10.5072/abcd-1234 | /10.5072/abcd-1234",
      "http://doi.org/10.5072/abcd-1234  | 10.5072/abcd-1234 | /10.5072/abcd-1234",
      "10.5072/abcd-1234                 | 10.5072/abcd-1234 | /10.5072/abcd-1234",
      "doi:10.5072/abcd-1234             | 10.5072/abcd-1234 | /10.5072/abcd-1234",
      "https://doi.org/10.5072/a%3Fb     | 10.5072/a?b       | /10.5072/a%3Fb",
      "10.5072/a?b=c                     | 10.5072/a?b=c     | /10.5072/a%3Fb=c",
      "10.5072/a#b                       | 10.5072/a#b       | /10.5072/a%23b"})
  void readsTheDoiTheCallerNamesInEitherForm(String named, String normalizedDoi, String path) throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, normalizedDoi, DoiRegistrationState.ATTACHED, null, List.of()));
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(200, registered(NEW_DOI, "findable")));

    Response response = resource.getDOIMetadata(named);

    assertEquals(200, response.getStatus());
    assertEquals(List.of(DataCiteCall.METADATA_READ), calls());
    assertEquals(URI.create(ENDPOINT + path + "?affiliation=true"), sentToDataCite.get(0).uri());
  }

  /**
   * The route spends the repository's DataCite credential on the path it builds, so a value that names
   * no DOI is refused before DataCite is asked. A dot segment would let a server resolve the path into
   * another DataCite resource, such as the repository's own record, and a query or fragment in a
   * resolver URL is no part of a DOI.
   */
  @ParameterizedTest
  @ValueSource(strings = {
      "https://doi.org/10.5072/..%2F..%2Fclients%2Fcedar.test",
      "10.5072/../../clients/cedar.test",
      "https://doi.org/10.5072/abcd-1234/..",
      "10.5072/./abcd-1234",
      "https://doi.org/10.5072/abcd-1234?query=prefix:10.5072",
      "https://doi.org/10.5072/abcd-1234#fragment",
      "https://example.org/10.5072/abcd-1234",
      "10.5072",
      "10.5072/",
      "11.5072/abcd-1234",
      "10.5072/abcd 1234",
      ""})
  void refusesAValueThatNamesNoDoiWithoutAskingDataCite(String named) throws Exception {
    Response response = resource.getDOIMetadata(named);

    assertEquals(400, response.getStatus());
    assertEquals(CedarErrorKey.INVALID_INPUT.getValue(),
        assertInstanceOf(CedarError.class, response.getEntity()).errorKey);
    assertTrue(sentToDataCite.isEmpty(), sentToDataCite.toString());
  }

  /**
   * What DataCite holds for a DOI fills the DOI form, so an answer the DataCite model cannot map, such as
   * one holding a field the model knows in a shape it does not, is a bad gateway rather than metadata
   * relayed into a form that cannot read it.
   */
  @Test
  void refusesADataCiteAnswerTheModelCannotMapAsABadGateway() throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, NEW_DOI, DoiRegistrationState.ATTACHED, null, List.of()));
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(200, """
        {"data": {"id": "%1$s", "type": "dois", "attributes": {"doi": "%1$s", "publicationYear": "not a year"}}}
        """.formatted(NEW_DOI)));

    Response response = resource.getDOIMetadata("https://doi.org/" + NEW_DOI);

    assertEquals(502, response.getStatus());
    CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
    assertEquals(502, error.statusCode);
    assertEquals("The DataCite metadata request failed", error.message);
    assertEquals(List.of(DataCiteCall.METADATA_READ), calls());
  }

  /**
   * A registered DOI that DataCite no longer holds is a 404 the caller can act on. The answer is the
   * shared error body, which carries DataCite's errors in objects.dataCiteErrors rather than relaying
   * DataCite's own body.
   */
  @Test
  void answersADoiDataCiteDoesNotKnowInTheSharedErrorBody() throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, PREFIX + "/unknown", DoiRegistrationState.RESERVED, null, List.of()));
    String unknown = """
        {"errors": [{"status": "404", "title": "The resource you are looking for doesn't exist."}]}
        """;
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(404, unknown));

    Response response = resource.getDOIMetadata("https://doi.org/" + PREFIX + "/unknown");

    assertDataCiteRefusal(response, 404, 404, "DataCite refused the request with HTTP 404.\n"
        + "The resource you are looking for doesn't exist.", unknown);
  }

  @ParameterizedTest
  @ValueSource(ints = {401, 403, 429, 500, 502})
  void reportsDataCitesOwnFailureToReadADoiAsABadGateway(int status) throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, NEW_DOI, DoiRegistrationState.ATTACHED, null, List.of()));
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(status, "{\"errors\": []}"));

    Response response = resource.getDOIMetadata("https://doi.org/" + NEW_DOI);

    assertDataCiteRefusal(response, 502, status, failureExplanation(status), "{\"errors\": []}");
  }

  /** What the message says first about a DataCite status the caller cannot act on. */
  private static String failureExplanation(int status) {
    return switch (status) {
      case 401, 403 -> "DataCite refused the repository credentials this server holds (HTTP " + status
          + "). This is a CEDAR configuration problem rather than one the caller can resolve.";
      case 429 -> "DataCite is limiting the requests of this deployment's repository account (HTTP 429).";
      default -> "DataCite failed with HTTP " + status + ".";
    };
  }

  /**
   * Asserts a DataCite refusal in the shared error body: the status the caller receives, DataCite's own
   * status and name, the message, and DataCite's errors, or their absence when its answer held none.
   */
  private static void assertDataCiteRefusal(Response response, int status, int upstreamStatus, String message,
                                            String upstreamBody) throws Exception {
    assertEquals(status, response.getStatus());
    CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
    assertEquals(status, error.statusCode);
    assertEquals(CedarErrorKey.UPSTREAM_SERVER_ERROR.getValue(), error.errorKey);
    assertEquals(message, error.message);
    assertEquals(upstreamStatus, error.parameters.get("upstreamStatusCode"));
    assertEquals("DataCite", error.parameters.get("upstreamService"));
    if (upstreamBody == null) {
      assertTrue(error.objects.isEmpty(), error.objects.toString());
    } else {
      assertEquals(JsonMapper.STRICT_MAPPER.readTree(upstreamBody).path("errors"), error.objects.get("dataCiteErrors"));
    }
  }

  // Opening the DOI form

  @Test
  void opensTheFormOnTheDraftDataCiteAlreadyHolds() throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, draftLookup()));

    Response response = resource.createDOIStart(SOURCE_ID);

    assertEquals(200, response.getStatus());
    Map<String, Object> entity = entity(response);
    assertEquals(TextNode.valueOf(DRAFT_DOI), entity.get("draftDoi"));
    JsonNode resumed = assertInstanceOf(JsonNode.class, entity.get("existingDataCiteMetadata"));
    assertEquals(PREFIX, resumed.at("/prefix/@value").asText());
    assertEquals(OPENVIEW_URL, resumed.at("/url/@id").asText());
    assertEquals("Doe, Jane", resumed.at("/creator/0/creatorName/@value").asText());
    assertEquals("Doe", resumed.at("/creator/0/familyName/@value").asText());
    assertEquals("Personal", resumed.at("/creator/0/nameType/rdfs:label").asText());
    assertEquals("A draft resumed from DataCite", resumed.at("/title/0/title/@value").asText());
    assertEquals(Year.now().getValue() + "-01-01", resumed.at("/publicationYear/@value").asText());
    assertEquals("Instance", resumed.at("/resourceType/@value").asText());
    assertEquals(TEMPLATE_ID, resumed.path("schema:isBasedOn").asText());
    assertEquals(USER_ID, resumed.path("pav:createdBy").asText());
    // CEE posts the instance back, and the reader refuses an @id that is not an absolute IRI.
    assertTrue(resumed.path("@id").isNull(), resumed.path("@id").toString());
    assertFormContext(entity);

    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP), calls());
    assertDraftLookupIdentifiesTheArtifact(sentToDataCite.get(0));
  }

  @Test
  void opensTheFormOnADefaultInstanceWhenThereIsNoDraft() throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, "{\"data\": [], \"meta\": {\"total\": 0}}"));

    Response response = resource.createDOIStart(SOURCE_ID);

    assertEquals(200, response.getStatus());
    Map<String, Object> entity = entity(response);
    assertTrue(entity.containsKey("draftDoi"));
    assertNull(entity.get("draftDoi"));
    JsonNode prefilled = assertInstanceOf(JsonNode.class, entity.get("existingDataCiteMetadata"));
    assertEquals(PREFIX, prefilled.at("/prefix/@value").asText());
    assertEquals(OPENVIEW_URL, prefilled.at("/url/@id").asText());
    assertEquals("CEDAR", prefilled.at("/publisher/@value").asText());
    assertEquals("Instance", prefilled.at("/resourceType/@value").asText());
    assertEquals(Year.now().getValue() + "-01-01", prefilled.at("/publicationYear/@value").asText());
    assertEquals(TEMPLATE_ID, prefilled.path("schema:isBasedOn").asText());
    assertEquals(USER_ID, prefilled.path("pav:createdBy").asText());
    // The template asks for one creator and one title, and the form opens on one of each, empty.
    assertEquals(1, prefilled.path("creator").size());
    assertTrue(prefilled.at("/creator/0/creatorName/@value").isNull());
    assertEquals(1, prefilled.path("title").size());
    assertTrue(prefilled.at("/title/0/title/@value").isNull());
    assertTrue(prefilled.path("subject").isArray() && prefilled.path("subject").isEmpty());
    assertFormContext(entity);

    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP), calls());
    assertDraftLookupIdentifiesTheArtifact(sentToDataCite.get(0));
  }

  /** A recorded draft is read from DataCite by its identifier, which no search index delays. */
  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void opensTheFormOnTheRecordedDraftByItsIdentifier(boolean fullId) throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, DRAFT_DOI, DoiRegistrationState.DRAFT, null, List.of()));
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(200,
        heldDraft().replace(OPENVIEW_URL, fullId ? FULL_ID_URL : OPENVIEW_URL)));

    Response response = resource.createDOIStart(SOURCE_ID);

    assertEquals(200, response.getStatus());
    Map<String, Object> entity = entity(response);
    assertEquals(TextNode.valueOf(DRAFT_DOI), entity.get("draftDoi"));
    JsonNode resumed = assertInstanceOf(JsonNode.class, entity.get("existingDataCiteMetadata"));
    assertEquals("A draft resumed from DataCite", resumed.at("/title/0/title/@value").asText());
    assertFormContext(entity);
    assertEquals(List.of(DataCiteCall.METADATA_READ), calls());
    assertEquals(URI.create(ENDPOINT + "/" + DRAFT_DOI + "?affiliation=true"), sentToDataCite.get(0).uri());
  }

  /**
   * DataCite owns its answer and adds properties to it. Both reads that map DataCite's answer into the
   * model, the metadata route and the form opening on a draft, read past a property the model does not
   * name, at the top of the attributes and inside a creator, rather than refuse the answer.
   */
  @Test
  void bothReadsOfDataCitesAnswerReadPastAPropertyTheModelDoesNotName() throws Exception {
    ObjectNode held = (ObjectNode) JsonMapper.STRICT_MAPPER.readTree(heldDraft());
    ObjectNode attributes = (ObjectNode) held.at("/data/attributes");
    attributes.put("fieldDataCiteAddedLater", "and did not tell us");
    ((ObjectNode) attributes.at("/creators/0")).put("anotherFieldDataCiteAddedLater", true);
    registrations.put(new DoiRegistration(SOURCE_ID, DRAFT_DOI, DoiRegistrationState.DRAFT, null, List.of()));
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(200, held.toString()));

    Response read = resource.getDOIMetadata("https://doi.org/" + DRAFT_DOI);
    Response start = resource.createDOIStart(SOURCE_ID);

    assertEquals(200, read.getStatus(), String.valueOf(read.getEntity()));
    assertEquals(held, read.getEntity());
    assertEquals(200, start.getStatus(), String.valueOf(start.getEntity()));
    JsonNode resumed = assertInstanceOf(JsonNode.class, entity(start).get("existingDataCiteMetadata"));
    assertEquals("A draft resumed from DataCite", resumed.at("/title/0/title/@value").asText());
    assertEquals("Doe, Jane", resumed.at("/creator/0/creatorName/@value").asText());
  }

  /**
   * DataCite failing the read of the recorded draft, or limiting the deployment's account, leaves the
   * form unopened with a bad gateway that carries DataCite's status, rather than opening it on a blank
   * instance that would replace the draft when saved.
   */
  @ParameterizedTest
  @ValueSource(ints = {429, 500, 503})
  void aFailedReadOfTheRecordedDraftLeavesTheFormUnopened(int status) throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, DRAFT_DOI, DoiRegistrationState.DRAFT, null, List.of()));
    String failed = "{\"errors\": [{\"status\": \"" + status + "\", \"title\": \"Refused\"}]}";
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(status, failed));

    Response response = resource.createDOIStart(SOURCE_ID);

    assertEquals(502, response.getStatus());
    CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
    assertEquals("The DataCite draft lookup failed", error.message);
    assertEquals(status, error.parameters.get("upstreamStatusCode"));
    assertEquals(JsonMapper.STRICT_MAPPER.readTree(failed).path("errors"), error.objects.get("dataCiteErrors"));
    assertEquals(List.of(DataCiteCall.METADATA_READ), calls());
    assertRecorded(DRAFT_DOI, DoiRegistrationState.DRAFT);
  }

  /** A reservation DataCite does not hold yet is no draft, and the form opens on the pre-filled instance. */
  @Test
  void opensTheFormOnADefaultInstanceForAReservationDataCiteDoesNotHold() throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, NEW_DOI, DoiRegistrationState.RESERVED, null, List.of()));
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(404, "{\"errors\": []}"));

    Response response = resource.createDOIStart(SOURCE_ID);

    assertEquals(200, response.getStatus());
    assertNull(entity(response).get("draftDoi"));
    assertEquals(List.of(DataCiteCall.METADATA_READ), calls());
  }

  @Test
  void aRecordedDoiForADifferentFullIdIsNotResumed() throws Exception {
    registrations.put(new DoiRegistration(SOURCE_ID, DRAFT_DOI, DoiRegistrationState.DRAFT, null, List.of()));
    String other = FULL_ID_URL.replace(SOURCE_UUID, "f2c2d19d-d94c-420e-80bd-77a9d65e5dc7");
    dataCiteReplies.put(DataCiteCall.METADATA_READ, new Reply(200, heldDraft().replace(OPENVIEW_URL, other)));

    Response response = resource.createDOIStart(SOURCE_ID);

    assertEquals(200, response.getStatus());
    assertNull(entity(response).get("draftDoi"));
    assertEquals(List.of(DataCiteCall.METADATA_READ), calls());
    verifyNoInteractions(annotationWriter);
  }

  @Test
  void aDraftSearchSkipsOtherArtifactsAndMalformedLandingPages() throws Exception {
    ObjectNode listing = (ObjectNode) JsonMapper.STRICT_MAPPER.readTree(draftLookup());
    var entries = listing.withArray("data");
    ObjectNode match = (ObjectNode) entries.remove(0);
    for (String url : List.of(
        FULL_ID_URL.replace("openview.", "other."),
        FULL_ID_URL.replace("repo.metadatacenter.org", "repo.metadatacenter.net"),
        FULL_ID_URL.replace("/template-instances/", "/templates/"),
        FULL_ID_URL.replace("%2Ftemplate-instances%2F", "%2Ftemplates%2F"),
        FULL_ID_URL.replace(SOURCE_UUID, "f2c2d19d-d94c-420e-80bd-77a9d65e5dc7"),
        FULL_ID_URL.replace("%", "%25"),
        FULL_ID_URL + "/other", FULL_ID_URL + "?id=other", FULL_ID_URL + "#other", OPENVIEW_URL + "/")) {
      entries.addObject().putObject("attributes").put("state", "draft").put("doi", NEW_DOI).put("url", url);
    }
    entries.addObject().putObject("attributes").put("state", "draft").put("doi", NEW_DOI);
    match.withObject("/attributes").put("url", FULL_ID_URL);
    entries.add(match);
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP, new Reply(200, listing.toString()));

    Response response = resource.createDOIStart(SOURCE_ID);

    assertEquals(200, response.getStatus());
    assertEquals(TextNode.valueOf(DRAFT_DOI), entity(response).get("draftDoi"));
    assertEquals(List.of(DataCiteCall.DRAFT_LOOKUP), calls());
  }

  /** A findable DOI cannot go back to draft, so one DataCite lists for the landing page is not resumed. */
  @Test
  void aFindableDoiForTheLandingPageIsNotTakenForADraft() throws Exception {
    dataCiteReplies.put(DataCiteCall.DRAFT_LOOKUP,
        new Reply(200, draftLookup().replace("\"state\": \"draft\"", "\"state\": \"findable\"")));

    Response response = resource.createDOIStart(SOURCE_ID);

    assertEquals(200, response.getStatus());
    Map<String, Object> entity = entity(response);
    assertNull(entity.get("draftDoi"));
    JsonNode prefilled = assertInstanceOf(JsonNode.class, entity.get("existingDataCiteMetadata"));
    assertEquals("Default DataCite Instance", prefilled.path("schema:name").asText());
  }

  /** The form is built from the template, so a template the model cannot read opens no form. */
  @Test
  void refusesToOpenTheFormOnATemplateTheModelCannotRead() throws Exception {
    templateReply = "{\"@id\": \"" + TEMPLATE_ID + "\", \"schema:name\": \"Not a template\"}";

    Response response = resource.createDOIStart(SOURCE_ID);

    assertEquals(500, response.getStatus());
    CedarError error = assertInstanceOf(CedarError.class, response.getEntity());
    assertTrue(error.message.startsWith("The DataCite metadata template cannot be read"), error.message);
    assertEquals(List.of(), calls(), "nothing is asked of DataCite");
  }

  private void assertFormContext(Map<String, Object> entity) {
    assertEquals("instance", entity.get("sourceArtifactType"));
    assertEquals(SOURCE_ARTIFACT, entity.get("sourceArtifact"));
    assertEquals(DATACITE_TEMPLATE, entity.get("dataCiteTemplate"));
    assertEquals(List.of("read template", "read source"), sentToResource);
    verifyNoInteractions(annotationWriter);
  }

  /**
   * For an artifact with no record, the lookup asks DataCite for a draft by publisher and landing page,
   * which finds a draft begun before CEDAR recorded its DOIs. DataCite lists a draft only to a request
   * that names the repository and asks for drafts.
   */
  private static void assertDraftLookupIdentifiesTheArtifact(SentToDataCite lookup) {
    String query = lookup.uri().getRawQuery();
    assertTrue(lookup.uri().toString().startsWith(ENDPOINT + "?"), lookup.uri().toString());
    assertTrue(query.contains("client-id=cedar.test"), query);
    assertTrue(query.contains("state=draft"), query);
    assertTrue(query.contains("query=publisher:CEDAR"), query);
    String decoded = URLDecoder.decode(query, StandardCharsets.UTF_8);
    assertTrue(decoded.contains("publisher:CEDAR AND (url:\"%s\" OR url:\"%s\")".formatted(OPENVIEW_URL, FULL_ID_URL)),
        decoded);
  }

  // Fixtures

  /** Returns the shared required-only fixture under this test's prefix. */
  private static ObjectNode dataCiteInstance() {
    return DataCiteFixtures.instance("required-only", PREFIX);
  }

  /** Returns DataCite's answer to a registration, an update or a read of one DOI. */
  private static String registered(String doi, String state) {
    return """
        {"data": {"id": "%1$s", "type": "dois",
                  "attributes": {"doi": "%1$s", "prefix": "%2$s", "state": "%3$s", "url": "%4$s"}}}
        """.formatted(doi, PREFIX, state, OPENVIEW_URL);
  }

  /** Returns DataCite's answer to a read of the draft {@link #draftLookup()} lists. */
  private static String heldDraft() throws Exception {
    JsonNode draft = JsonMapper.STRICT_MAPPER.readTree(draftLookup()).path("data").path(0);
    return JsonMapper.STRICT_MAPPER.createObjectNode().set("data", draft).toString();
  }

  /** Asserts what the artifact's DOI record holds. */
  private void assertRecorded(String doi, DoiRegistrationState state) {
    DoiRegistration recorded = registrations.find(SOURCE_ID).orElseThrow();
    assertEquals(doi, recorded.doi());
    assertEquals(state, recorded.state());
  }

  /** Asserts the DOI the last write-back recorded on the artifact. */
  private void assertAnnotated(String doiName) throws Exception {
    ArgumentCaptor<String> command = ArgumentCaptor.forClass(String.class);
    verify(annotationWriter).patch(anyString(), eq(context), command.capture(), anyString());
    assertEquals(doiName, JsonMapper.STRICT_MAPPER.readTree(command.getValue()).path("doi").asText());
  }

  /** Returns a draft lookup that finds one draft, in the shape DataCite returns. */
  private static String draftLookup() {
    return """
        {"data": [{"id": "%1$s", "type": "dois", "attributes": {
           "doi": "%1$s", "prefix": "%2$s", "suffix": "draft-0001", "state": "draft", "url": "%3$s",
           "creators": [{"name": "Doe, Jane", "nameType": "Personal", "givenName": "Jane",
                         "familyName": "Doe", "affiliation": [], "nameIdentifiers": []}],
           "titles": [{"title": "A draft resumed from DataCite"}],
           "publisher": "CEDAR", "publicationYear": %4$d,
           "types": {"resourceTypeGeneral": "Other", "resourceType": "Instance"},
           "subjects": [], "contributors": [], "dates": [], "sizes": [], "formats": [],
           "rightsList": [], "descriptions": [], "geoLocations": [], "fundingReferences": [],
           "relatedIdentifiers": [], "relatedItems": [], "alternateIdentifiers": []}}],
         "meta": {"total": 1}}
        """.formatted(DRAFT_DOI, PREFIX, OPENVIEW_URL, Year.now().getValue());
  }

  // The DataCite stub

  private HttpResponse<String> answerAsDataCite(HttpRequest.Builder builder) throws HttpTimeoutException {
    HttpRequest request = builder.build();
    // A read sent with any method but GET could be DataCite's DELETE of a draft, so it is no read.
    DataCiteCall call = switch (request.method()) {
      case "POST" -> DataCiteCall.CREATE;
      case "PUT" -> DataCiteCall.UPDATE;
      case "GET" -> request.uri().getRawQuery().contains("query=")
          ? DataCiteCall.DRAFT_LOOKUP : DataCiteCall.METADATA_READ;
      default -> throw new AssertionError("DataCite takes no " + request.method() + " on " + request.uri());
    };
    sentToDataCite.add(new SentToDataCite(call, request.uri(),
        request.headers().firstValue("Content-Type").orElse(null), body(request)));
    assertEquals(BASIC_AUTH, request.headers().firstValue("Authorization").orElse(null),
        "every DataCite request carries the repository credential");
    Reply reply = dataCiteReplies.get(call);
    if (reply == null) {
      throw new AssertionError("DataCite received an unscripted " + call + " " + request.uri());
    }
    if (reply == NO_ANSWER) {
      throw new HttpTimeoutException("request timed out");
    }
    return new ScriptedResponse(reply.status(), reply.body(), request);
  }

  private List<DataCiteCall> calls() {
    return sentToDataCite.stream().map(SentToDataCite::call).toList();
  }

  private static String body(HttpRequest request) {
    return request.bodyPublisher().map(publisher -> {
      HttpResponse.BodySubscriber<String> text = HttpResponse.BodySubscribers.ofString(StandardCharsets.UTF_8);
      publisher.subscribe(new Flow.Subscriber<ByteBuffer>() {
        @Override
        public void onSubscribe(Flow.Subscription subscription) {
          text.onSubscribe(subscription);
        }

        @Override
        public void onNext(ByteBuffer item) {
          text.onNext(List.of(item));
        }

        @Override
        public void onError(Throwable throwable) {
          text.onError(throwable);
        }

        @Override
        public void onComplete() {
          text.onComplete();
        }
      });
      return text.getBody().toCompletableFuture().join();
    }).orElse("");
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> entity(Response response) {
    return (Map<String, Object>) response.getEntity();
  }

  private record ScriptedResponse(int statusCode, String body, HttpRequest request)
      implements HttpResponse<String> {

    @Override
    public Optional<HttpResponse<String>> previousResponse() {
      return Optional.empty();
    }

    @Override
    public HttpHeaders headers() {
      return HttpHeaders.of(Map.of(), (name, value) -> true);
    }

    @Override
    public Optional<SSLSession> sslSession() {
      return Optional.empty();
    }

    @Override
    public URI uri() {
      return request.uri();
    }

    @Override
    public HttpClient.Version version() {
      return HttpClient.Version.HTTP_1_1;
    }
  }
  private JsonNode registration(String state) {
    ObjectNode request = JsonMapper.STRICT_MAPPER.createObjectNode();
    request.put("sourceArtifactId", SOURCE_ID);
    request.put("state", state);
    request.set("metadata", dataCiteInstance());
    return request;
  }

}
