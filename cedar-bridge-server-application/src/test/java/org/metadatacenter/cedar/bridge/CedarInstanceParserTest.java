package org.metadatacenter.cedar.bridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.metadatacenter.artifacts.model.reader.JsonArtifactReader;
import org.metadatacenter.cedar.bridge.resource.datacite.CedarInstanceParser;
import org.metadatacenter.cedar.bridge.resource.datacite.DataCiteInstanceValidationException;
import org.metadatacenter.cedar.bridge.resource.datacite.DataciteConstants;
import org.metadatacenter.cedar.bridge.resource.datacite.GenerateOpenViewUrl;
import org.metadatacenter.cedar.bridge.resource.datacite.form.DataCiteRelatedIdentifier;
import org.metadatacenter.cedar.bridge.resource.datacite.form.DataCiteSchema;
import org.metadatacenter.config.CedarConfig;
import org.metadatacenter.config.LinkedDataConfig;
import org.metadatacenter.server.jsonld.LinkedDataUtil;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The CEDAR instance to DataCite conversion - the step that decides what a DOI actually says.
 * <p>
 * Runs the conversion directly without HTTP or a network, so the mapping and its refusals are
 * checked in isolation.
 * <p>
 * The refusals matter as much as the mapping. DataCite rejects an incomplete payload with an error
 * that surfaces to the user long after the fact, so the parser is meant to stop first, with a
 * message that says which property is missing.
 */
class CedarInstanceParserTest {

  static final String PREFIX = "10.82658";
  private static final String OPENVIEW_BASE = "https://openview.metadatacenter.orgx/";
  private static final String REPOSITORY_BASE = "https://repo.metadatacenter.org/";
  private static final String SOURCE_ARTIFACT =
      "https://repo.metadatacenter.org/template-instances/8bc64ab5-df6b-48c8-8c61-6c016245918e";
  private static final String LANDING_PAGE = OPENVIEW_BASE + "template-instances/8bc64ab5-df6b-48c8-8c61-6c016245918e";
  private static final ObjectMapper MAPPER = new ObjectMapper();

  /** Every property of DataCite's attributes the conversion fills, in the order it writes them. */
  private static final List<String> DATACITE_PROPERTIES = List.of("prefix", "event", "url", "schemaVersion",
      "creators", "titles", "publisher", "publicationYear", "subjects", "contributors", "dates",
      "alternateIdentifiers", "language", "types", "relatedIdentifiers", "sizes", "formats", "version", "rightsList",
      "descriptions", "geoLocations", "fundingReferences", "relatedItems");

  static CedarConfig config(String prefix) {
    CedarConfig config = mock(CedarConfig.class, RETURNS_DEEP_STUBS);
    when(config.getBridgeConfig().getDataCite().getPrefix()).thenReturn(prefix);
    when(config.getServers().getOpenview().getUriBase()).thenReturn(OPENVIEW_BASE);
    LinkedDataConfig linkedData = mock(LinkedDataConfig.class);
    when(linkedData.getBase()).thenReturn(REPOSITORY_BASE);
    LinkedDataUtil linkedDataUtil = new LinkedDataUtil(linkedData);
    when(config.getLinkedDataUtil()).thenReturn(linkedDataUtil);
    return config;
  }

  /** The named fixture under this test's prefix. */
  static ObjectNode fixture(String name) {
    return DataCiteFixtures.instance(name, PREFIX);
  }

  /** Converts an instance document as the DOI registration route does, reading it into the model first. */
  static DataCiteSchema convert(ObjectNode instance, String state) throws DataCiteInstanceValidationException {
    DataCiteSchema schema = new DataCiteSchema();
    CedarInstanceParser.parseCedarInstance(new JsonArtifactReader().readTemplateInstanceArtifact(instance), schema,
        SOURCE_ARTIFACT, state, config(PREFIX));
    return schema;
  }

  /** The DataCite document an instance must become under this test's prefix and source artifact. */
  static ObjectNode expected(String name, String event) {
    return DataCiteFixtures.expected(name, PREFIX, LANDING_PAGE, event);
  }

  /** The document the conversion produced, as it is sent to DataCite and read there. */
  static JsonNode sent(DataCiteSchema schema) throws Exception {
    return DataCiteFixtures.withoutNulls(MAPPER.readTree(MAPPER.writeValueAsString(schema)).get("data"));
  }

  /**
   * What a DOI says, property by property. Each instance must convert to the DataCite document written
   * for it from DataCite's schema, so a value the conversion drops, moves into another property or
   * alters is a difference here.
   */
  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = {"required-only", "rich-metadata", "all-under-required-elements", "required-and-subject",
      "required-and-contributor", "required-and-date", "required-and-lang", "required-and-alternate-identifier",
      "required-and-related-identifier", "required-and-size-format-version", "required-and-rights",
      "required-and-description", "required-and-funding-ref", "required-and-geo-location", "required-and-related-item",
      "required-and-random-fields", "required-and-empty-string", "required-and-all-empty-fields",
      "rich-metadata-rich-update", "rich-metadata-add-new-instance", "rich-metadata-delete-instance",
      "rich-metadata-delete-and-add-instance", "rich-metadata-blank-strings", "rich-metadata-every-value"})
  void eachInstanceConvertsToTheDocumentWrittenForIt(String name) throws Exception {
    JsonNode expected = expected(name, "publish");
    JsonNode actual = sent(convert(fixture(name), "publish"));

    assertEquals(expected, actual, () -> "expected\n" + expected.toPrettyString() + "\nbut sent\n"
        + actual.toPrettyString());
  }

  /**
   * DataCite leaves a property that an update leaves out as it was, so the request names every
   * property, null where the instance holds no value. A draft whose description the user removed then
   * loses it at DataCite too.
   */
  @Test
  void theRequestNamesEveryPropertyAndNullWhereTheInstanceHoldsNoValue() throws Exception {
    JsonNode attributes = MAPPER.readTree(MAPPER.writeValueAsString(convert(fixture("required-only"), "draft")))
        .at("/data/attributes");
    JsonNode held = expected("required-only", "draft").get("attributes");

    List<String> named = new ArrayList<>();
    attributes.fieldNames().forEachRemaining(named::add);
    assertEquals(DATACITE_PROPERTIES, named);
    for (String property : DATACITE_PROPERTIES) {
      if (!held.has(property)) {
        assertTrue(attributes.get(property).isNull(), property);
      }
    }
  }

  /**
   * A string that is empty or holds only white space says nothing, and DataCite would register it as a
   * value. Below the attributes, a property with no value is left out, and so is an object or a list
   * left with none. These instances hold such strings at every level, as the form posts them.
   */
  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = {"rich-metadata-blank-strings", "required-and-empty-string", "cee-required-and-empty-string",
      "required-and-all-empty-fields", "cee-required-and-all-empty-fields", "rich-metadata",
      "rich-metadata-every-value"})
  void noValueBelowTheAttributesIsEmptyBlankOrNull(String name) throws Exception {
    JsonNode attributes = MAPPER.readTree(MAPPER.writeValueAsString(convert(fixture(name), "draft")))
        .at("/data/attributes");

    List<String> found = new ArrayList<>();
    attributes.properties().forEach(property -> {
      JsonNode value = property.getValue();
      if (value.isTextual() && value.asText().isBlank() || value.isContainerNode() && value.isEmpty()) {
        found.add("/" + property.getKey());
      } else if (value.isContainerNode()) {
        collectNoValue(value, "/" + property.getKey(), found);
      }
    });
    assertEquals(List.of(), found, "properties sent with no value");
  }

  private static void collectNoValue(JsonNode node, String path, List<String> found) {
    if (node.isObject()) {
      node.properties().forEach(property -> collectNoValue(property.getValue(), path + "/" + property.getKey(),
          found));
    } else if (node.isArray()) {
      for (int i = 0; i < node.size(); i++) {
        collectNoValue(node.get(i), path + "/" + i, found);
      }
    }
    if (node.isNull() || node.isTextual() && node.asText().isBlank() || node.isContainerNode() && node.isEmpty()) {
      found.add(path);
    }
  }

  /**
   * A property of the attributes that the user emptied is sent as null rather than left out, because
   * DataCite keeps a property an update leaves out. A string property, a list of strings and a list of
   * objects, each emptied or blanked, then lose their value at DataCite.
   */
  @Test
  void anEmptiedPropertyOfTheAttributesIsSentAsNull() throws Exception {
    JsonNode attributes = MAPPER.readTree(MAPPER.writeValueAsString(
        convert(fixture("rich-metadata-blank-strings"), "draft"))).at("/data/attributes");

    List<String> named = new ArrayList<>();
    attributes.fieldNames().forEachRemaining(named::add);
    assertEquals(DATACITE_PROPERTIES, named);
    for (String property : List.of("language", "version", "formats", "subjects", "alternateIdentifiers")) {
      assertTrue(attributes.get(property).isNull(), property + " should be null, not " + attributes.get(property));
    }
  }

  @Test
  void aRequiredOnlyInstanceConverts() throws Exception {
    DataCiteSchema schema = convert(fixture("required-only"), "publish");

    assertNotNull(schema.getData(), "the conversion should populate the payload");
    assertEquals("dois", schema.getData().getType());
    assertEquals(PREFIX, schema.getData().getAttributes().getPrefix());
    assertEquals(DataciteConstants.PUBLISHER, schema.getData().getAttributes().getPublisher());
  }

  @Test
  void templateLookupIncludesTheFullIriButNewRegistrationsUseTheShortAddress() {
    String uuid = "8bc64ab5-df6b-48c8-8c61-6c016245918e";
    String template = REPOSITORY_BASE + "templates/" + uuid;
    String current = OPENVIEW_BASE + "templates/" + uuid;
    String original = OPENVIEW_BASE + "templates/https%3A%2F%2Frepo.metadatacenter.org%2Ftemplates%2F" + uuid;
    CedarConfig config = config(PREFIX);

    assertEquals(List.of(current, original), GenerateOpenViewUrl.landingPages(template, config));
    assertEquals(current, GenerateOpenViewUrl.getOpenViewUrl(template, config));
    assertEquals(List.of(original.replace(".org%2F", ".net%2F")),
        GenerateOpenViewUrl.landingPages(template.replace(".org/", ".net/"), config));
  }

  /** The landing page DataCite will resolve the DOI to. A wrong one is a dead DOI. */
  @Test
  void theLandingPageUrlPointsAtTheSourceArtifact() throws Exception {
    DataCiteSchema schema = convert(fixture("required-only"), "publish");

    String url = schema.getData().getAttributes().getUrl();
    assertNotNull(url, "a DOI without a landing page is useless");
    assertTrue(url.startsWith(OPENVIEW_BASE), "should resolve through OpenView: " + url);
    assertTrue(url.contains("8bc64ab5-df6b-48c8-8c61-6c016245918e"),
        "should carry the source artifact id: " + url);
  }

  /**
   * Draft and publish are the same conversion with a different event, and the event is what decides
   * whether the DOI becomes public. Swapping them is not recoverable: a registered DOI cannot be
   * withdrawn.
   */
  @Test
  void theStateBecomesTheDataCiteEvent() throws Exception {
    assertEquals("publish",
        convert(fixture("required-only"), "publish")
            .getData().getAttributes().getEvent());
    assertEquals("draft",
        convert(fixture("required-only"), "draft")
            .getData().getAttributes().getEvent());
  }

  @Test
  void theSchemaVersionIsTheDataCiteKernel() throws Exception {
    assertEquals("http://datacite.org/schema/kernel-4",
        convert(fixture("required-only"), "publish")
            .getData().getAttributes().getSchemaVersion());
  }

  /**
   * The instance is a record this service consumes rather than owns, and a later template or CEE can
   * add to it. A child the mapping does not name is read and left alone.
   */
  @Test
  void anInstanceCarryingAFieldTheMappingDoesNotNameStillConverts() throws Exception {
    ObjectNode instance = fixture("required-only");
    instance.putObject("fieldAnotherCedarReleaseAddedLater").put("@value", "and did not tell us");

    DataCiteSchema schema = convert(instance, "publish");

    assertEquals(DataciteConstants.PUBLISHER, schema.getData().getAttributes().getPublisher());
  }

  /**
   * The whole loop: a DOI's metadata opens the form as an instance, CEE loads that instance and
   * emits its own, and the emission must convert to the DataCite document written for the instance
   * the form opened with.
   */
  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = {"rich-metadata", "rich-metadata-add-new-instance", "required-and-empty-string",
      "required-and-all-empty-fields"})
  void whatCeePostsConvertsToTheDocumentTheFormOpenedFrom(String name) throws Exception {
    assertEquals(expected(name, "publish"), sent(convert(fixture("cee-" + name), "publish")));
  }

  /**
   * The form opened with no draft carries the DOI prefix, landing page, publisher, year and resource
   * type, and DataCite accepts all five. What it still needs from the user is a creator and a title.
   */
  @Test
  void whatCeePostsForTheDefaultFormNeedsOnlyACreatorAndATitle() {
    DataCiteInstanceValidationException refused = assertThrows(DataCiteInstanceValidationException.class,
        () -> convert(fixture("cee-default"), "publish"));

    assertEquals("The following fields are required:\nCreator Name under Creators\nTitle under Titles\n",
        refused.getMessage());
  }

  /** The scheme URI of a related identifier is its link's IRI. It once went to DataCite as "". */
  @Test
  void aRelatedIdentifiersSchemeUriReachesDataCite() throws Exception {
    List<DataCiteRelatedIdentifier> sent = convert(fixture("required-and-related-identifier"), "publish")
        .getData().getAttributes().getRelatedIdentifiers();

    assertEquals("https://github.com/citation-style-language/schema/raw/master/csl-data.json",
        sent.get(0).getSchemeUri());
    assertNull(sent.get(1).getSchemeUri(), "an empty link is no scheme URI");
  }

  /** An entry of a repeated element that holds no value says nothing, however many of them there are. */
  @Test
  void aRepeatedElementOfBlankEntriesIsNotSent() throws Exception {
    ObjectNode instance = fixture("required-and-subject");
    ArrayNode subjects = (ArrayNode) instance.get("subject");
    ObjectNode blank = blanked(subjects.get(0).deepCopy());
    subjects.removeAll().add(blank).add(blank.deepCopy());

    assertNull(convert(instance, "publish").getData().getAttributes().getSubjects());
  }

  /**
   * A child the mapping does not name gives a geolocation box a value, but no bound. The box is then
   * refused for want of its bounds, as a box holding only some of them is, rather than sent empty.
   */
  @Test
  void aBoxHoldingOnlyAChildTheMappingDoesNotNameIsRefusedForItsBounds() {
    ObjectNode instance = fixture("rich-metadata");
    ObjectNode box = (ObjectNode) instance.get("geoLocation").get(0).get("geoLocationBox");
    List<String> bounds = List.of("westBoundLongitude", "eastBoundLongitude", "southBoundLatitude",
        "northBoundLatitude");
    for (String bound : bounds) {
      ((ObjectNode) box.get(bound)).putNull("@value");
    }
    box.putObject("fieldAnotherCedarReleaseAddedLater").put("@value", "and did not tell us");

    DataCiteInstanceValidationException refused = assertThrows(DataCiteInstanceValidationException.class,
        () -> convert(instance, "publish"));

    for (String bound : List.of("West Bound Longitude", "East Bound Longitude", "South Bound Latitude",
        "North Bound Latitude")) {
      assertTrue(refused.getMessage().contains(bound + " under Geographic Locations"), refused::getMessage);
    }
  }

  /**
   * A blank entry beside filled ones is not sent, but it still lacks the values its element requires,
   * so a blank contributor is refused for want of a name.
   */
  @Test
  void aBlankEntryBesideFilledOnesStillLacksItsRequiredValues() throws Exception {
    ObjectNode instance = fixture("required-and-contributor");
    ArrayNode contributors = (ArrayNode) instance.get("contributor");
    contributors.add(blanked(contributors.get(0).deepCopy()));

    DataCiteInstanceValidationException refused =
        assertThrows(DataCiteInstanceValidationException.class, () -> convert(instance, "publish"));
    assertTrue(refused.getMessage().contains("Contributor Name under Contributors"), refused.getMessage());
  }

  /** The entry with every value taken out, at every depth, keeping its identifier and its context. */
  private static ObjectNode blanked(ObjectNode entry) {
    entry.properties().forEach(child -> {
      if (child.getKey().startsWith("@")) {
        return;
      }
      JsonNode value = child.getValue();
      if (value.isArray()) {
        ((ArrayNode) value).removeAll();
      } else if (value instanceof ObjectNode node && node.has("@context")) {
        blanked(node);
      } else if (value instanceof ObjectNode node) {
        node.remove(List.of("@id", "rdfs:label"));
        if (node.has("@value")) {
          node.putNull("@value");
        }
      }
    });
    return entry;
  }

  // The refusals

  @Test
  void anInstanceWithNoPrefixIsRefused() {
    DataCiteInstanceValidationException refused = assertThrows(DataCiteInstanceValidationException.class,
        () -> convert(fixture("missing-prefix"), "publish"));
    assertTrue(refused.getMessage().toLowerCase().contains("prefix"),
        "the message should name the property: " + refused.getMessage());
  }

  /**
   * A prefix belonging to someone else must not be accepted: DOIs are minted under CEDAR's own
   * prefix, and registering under another is not ours to do.
   */
  @Test
  void anInstanceWithSomeoneElsesPrefixIsRefused() {
    DataCiteSchema schema = new DataCiteSchema();
    DataCiteInstanceValidationException refused = assertThrows(DataCiteInstanceValidationException.class,
        () -> CedarInstanceParser.parseCedarInstance(
            new JsonArtifactReader().readTemplateInstanceArtifact(fixture("required-only")), schema,
            SOURCE_ARTIFACT, "publish", config("10.99999")));
    assertTrue(refused.getMessage().toLowerCase().contains("prefix"), refused.getMessage());
  }

  @Test
  void anInstanceMissingThePublisherIsRefused() {
    assertThrows(DataCiteInstanceValidationException.class,
        () -> convert(fixture("missing-publisher"), "publish"));
  }

  @Test
  void anInstanceMissingThePublicationYearIsRefused() {
    assertThrows(DataCiteInstanceValidationException.class,
        () -> convert(fixture("missing-publication-year"), "publish"));
  }

  @Test
  void anInstanceMissingSeveralRequiredPropertiesIsRefused() {
    DataCiteInstanceValidationException refused = assertThrows(DataCiteInstanceValidationException.class,
        () -> convert(fixture("missing-multiple-required-fields"), "publish"));
    assertNotNull(refused.getMessage());
  }

  /** Coordinates outside the geographic bounds are stopped here rather than at DataCite. */
  @Test
  void anInstanceWithOutOfRangeCoordinatesIsRefused() {
    assertThrows(DataCiteInstanceValidationException.class,
        () -> convert(fixture("data-out-of-range"), "publish"));
  }

  @Test
  void anInstanceMissingAContributorTypeIsRefused() {
    assertThrows(DataCiteInstanceValidationException.class,
        () -> convert(fixture("missing-contributor-type"), "publish"));
  }

  @Test
  void anInstanceMissingAFunderNameIsRefused() {
    assertThrows(DataCiteInstanceValidationException.class,
        () -> convert(fixture("missing-funder-name"), "publish"));
  }
}
