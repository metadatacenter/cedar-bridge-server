package org.metadatacenter.cedar.bridge.resources.extauth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.ws.rs.core.MediaType;
import org.jspecify.annotations.Nullable;
import org.metadatacenter.constant.HttpConstants;
import org.metadatacenter.exception.CedarException;
import org.metadatacenter.exception.CedarProcessingException;
import org.metadatacenter.rest.exception.CedarAssertionException;
import org.metadatacenter.util.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Awarded grants, from NIH RePORTER. */
public class NihGrantAuthority implements ExternalAuthority {

  static final String PATH_SEGMENT = "nih-grant";

  private static final String NIH_REPORTER_API = "https://api.reporter.nih.gov/v2/projects/search";
  private static final String NIH_REPORTER_IRI_PREFIX = "https://reporter.nih.gov/project-details/";

  /**
   * How much more than a page is asked for, because the results are filtered again here.
   *
   * <p>RePORTER matches a title loosely, so a page of its answers is not a page of answers that
   * contain what was typed. Asking for five times the page and narrowing locally is how this has
   * always worked — approximate, and the alternative is showing matches that do not match.
   */
  private static final int OVER_FETCH = 5;

  /**
   * The most records one request may ask for, as RePORTER documents its {@code limit}: "Maximum
   * allowed value is 500" (https://api.reporter.nih.gov/). Five times a page larger than 100 is more.
   */
  private static final int REPORTER_MAX_LIMIT = 500;

  /**
   * The furthest RePORTER pages, as it documents its {@code offset}: "Maximum allowed value is 14,999"
   * (https://api.reporter.nih.gov/). It refuses a deeper offset with a 400 of its own.
   */
  private static final int REPORTER_MAX_OFFSET = 14_999;

  private final String reporterApi;

  public NihGrantAuthority() {
    this(NIH_REPORTER_API);
  }

  /** An authority reading another RePORTER endpoint, so a test can stand one up locally. */
  NihGrantAuthority(String reporterApi) {
    this.reporterApi = reporterApi;
  }

  @Override
  public String pathSegment() {
    return PATH_SEGMENT;
  }

  @Override
  public String registryName() {
    return "NIH RePORTER";
  }

  @Override
  public boolean couldMatch(String query) {
    return query != null && !query.isBlank();
  }

  @Override
  public AuthoritySearchAnswer search(String query, int offset, int limit) throws CedarException {
    if (offset > REPORTER_MAX_OFFSET) {
      // Refused here rather than relayed, so the caller learns why in words it can show.
      throw new CedarAssertionException("NIH RePORTER cannot page beyond an offset of 14,999. "
          + "Narrow the search to reach later matches.").parameter("offset", offset).badRequest();
    }
    if (!couldMatch(query)) {
      return AuthoritySearchAnswer.nothing();
    }

    // Built as JSON rather than formatted as a string, which a quotation mark in the query ended.
    ObjectNode request = JsonMapper.STRICT_MAPPER.createObjectNode();
    request.putObject("criteria").put("project_title", query);
    request.put("offset", offset);
    request.put("limit", Math.min(limit * OVER_FETCH, REPORTER_MAX_LIMIT));
    String body = request.toString();

    RegistryReply reply = RegistryReply.post(reporterApi, defaultHeaders(), body);
    if (!reply.ok()) {
      return AuthoritySearchAnswer.failed(reply.status(), null);
    }

    List<Map.Entry<String, Map<String, Object>>> matching = new ArrayList<>();
    for (JsonNode hit : reply.json().path("results")) {
      String title = asTextOrNull(hit, "project_title");
      String projectId = asTextOrNull(hit, "project_id");
      if (title != null && projectId != null && title.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) {
        matching.add(Map.entry(NIH_REPORTER_IRI_PREFIX + projectId, term(hit, title)));
      }
    }

    // The offset was already applied upstream, so the page is the first of what survived the
    // narrowing. Applying it again here skipped a page's worth of matches on every page after the
    // first. Narrowing after the fact leaves the total unknowable, so none is reported.
    Map<String, Object> results = new LinkedHashMap<>();
    for (int i = 0; i < Math.min(limit, matching.size()); i++) {
      results.put(matching.get(i).getKey(), matching.get(i).getValue());
    }
    return AuthoritySearchAnswer.ofUnknownTotal(results);
  }

  @Override
  public boolean couldIdentify(String id) {
    return id != null && !id.isBlank();
  }

  @Override
  public AuthorityDetailsAnswer details(String id) throws CedarProcessingException {
    if (!couldIdentify(id)) {
      return AuthorityDetailsAnswer.notFound(new HashMap<>());
    }

    // The stored IRI uses an application ID, while an interactive search can supply a grant
    // number. NIH documents appl_ids for the former and project_nums for the latter:
    // https://api.reporter.nih.gov/?urls.primaryName=V2.0
    String projectIdRequested = null;
    java.util.regex.Matcher projectIri = java.util.regex.Pattern.compile(
        "https?://reporter\\.nih\\.gov/project-details/([1-9][0-9]*)/?", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(id);
    if (projectIri.matches()) projectIdRequested = projectIri.group(1);
    com.fasterxml.jackson.databind.node.ObjectNode query = org.metadatacenter.util.json.JsonMapper.STRICT_MAPPER.createObjectNode();
    com.fasterxml.jackson.databind.node.ObjectNode criteria = query.putObject("criteria");
    if (projectIdRequested != null) criteria.putArray("appl_ids").add(new java.math.BigInteger(projectIdRequested));
    else criteria.putArray("project_nums").add(id.trim().toUpperCase(Locale.ROOT));
    String body = query.toString();

    RegistryReply reply = RegistryReply.post(reporterApi, defaultHeaders(), body);
    if (reply.status() == HttpConstants.NOT_FOUND) {
      return AuthorityDetailsAnswer.notFound(new HashMap<>());
    }
    if (!reply.ok()) {
      // A grant RePORTER failed to look up is not one it does not hold.
      return AuthorityDetailsAnswer.failed(reply.status(), new HashMap<>());
    }

    JsonNode results = reply.json().path("results");
    if (!results.isArray()) return AuthorityDetailsAnswer.incomplete(new HashMap<>());
    if (results.isEmpty()) return AuthorityDetailsAnswer.notFound(new HashMap<>());

    JsonNode first = results.get(0);
    String projectId = asTextOrNull(first, "project_id");
    String title = asTextOrNull(first, "project_title");
    if (projectIdRequested != null && !projectIdRequested.equals(projectId)) {
      // A mismatched record is an unusable answer, not proof that the requested project is absent.
      return AuthorityDetailsAnswer.failed(502, new HashMap<>());
    }
    if (projectId == null || title == null) {
      return AuthorityDetailsAnswer.incomplete(new HashMap<>());
    }

    Map<String, Object> found = new HashMap<>(term(first, title));
    found.put("id", NIH_REPORTER_IRI_PREFIX + projectId);
    return AuthorityDetailsAnswer.found(found);
  }

  /** One project as a term: what it is called, and a line describing it. */
  private static Map<String, Object> term(JsonNode project, String title) {
    JsonNode investigators = project.path("principal_investigators");
    String pi = investigators.isArray() && !investigators.isEmpty()
        ? asTextOrNull(investigators.get(0), "full_name")
        : null;

    Map<String, Object> term = new HashMap<>();
    term.put("name", title);
    term.put("details",
        buildDetails(title, asTextOrNull(project, "org_name"), pi, asTextOrNull(project, "project_num")));
    return term;
  }

  private static String buildDetails(String title, @Nullable String org, @Nullable String pi,
                                     @Nullable String grantNum) {
    StringBuilder sb = new StringBuilder();
    sb.append(title);
    if (org != null && !org.isBlank()) {
      sb.append(" at ").append(org);
    }
    if (pi != null && !pi.isBlank()) {
      sb.append(" (PI: ").append(pi).append(")");
    }
    if (grantNum != null && !grantNum.isBlank()) {
      sb.append("; Grant ").append(grantNum);
    }
    return sb.toString();
  }

  private static Map<String, String> defaultHeaders() {
    Map<String, String> headers = new HashMap<>();
    headers.put("Accept", MediaType.APPLICATION_JSON);
    headers.put("Content-Type", MediaType.APPLICATION_JSON);
    return headers;
  }

  private static @Nullable String asTextOrNull(JsonNode node, String field) {
    JsonNode value = node.path(field);
    return (value.isMissingNode() || value.isNull()) ? null : value.asText(null);
  }
}
