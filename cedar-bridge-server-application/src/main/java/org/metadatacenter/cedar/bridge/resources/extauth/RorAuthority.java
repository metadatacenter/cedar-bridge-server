package org.metadatacenter.cedar.bridge.resources.extauth;

import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;
import org.metadatacenter.config.CedarConfig;
import org.metadatacenter.exception.CedarException;
import org.metadatacenter.util.http.UrlUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Organisations, from ROR.
 *
 * <p>One of the two authorities whose details answer carries the registry's whole record, which
 * the field that shows an organisation panel reads.
 */
public class RorAuthority implements ExternalAuthority {

  static final String PATH_SEGMENT = "ror";

  private static final String ROR_API_V2_ORGANIZATIONS_PREFIX = "organizations/";
  private static final String ROR_API_V2_ORGANIZATION_SEARCH_PREFIX = "organizations?query=";

  private final String rorApiPrefix;

  public RorAuthority(CedarConfig cedarConfig) {
    this.rorApiPrefix = cedarConfig.getExternalAuthorities().getRor().getApiPrefix();
  }

  @Override
  public String pathSegment() {
    return PATH_SEGMENT;
  }

  @Override
  public String registryName() {
    return "ROR";
  }

  @Override
  public AuthoritySearchAnswer search(String query, int offset, int limit) throws CedarException {
    // ROR matches a whole word unless asked otherwise, and a field is searched as it is typed.
    String fragment = query;
    if (fragment != null && !fragment.isEmpty() && !fragment.endsWith("*")) {
      fragment = fragment + "*";
    }

    String url = rorApiPrefix + ROR_API_V2_ORGANIZATION_SEARCH_PREFIX + UrlUtil.urlEncode(fragment);
    RegistryReply reply = RegistryReply.get(url, new HashMap<>());
    if (!reply.ok()) {
      return AuthoritySearchAnswer.failed(reply.status(), null);
    }
    JsonNode root = reply.json();

    // ROR pages its own results; this pages them again over the first page it returned, which is
    // what this route has always done. The total is therefore of what can be reached, and is capped
    // when ROR reports more matches than that page holds.
    List<Map.Entry<String, Map<String, String>>> found = new ArrayList<>(searchNames(root).entrySet());
    Map<String, Map<String, String>> results = new LinkedHashMap<>();
    int toIndex = Math.min(offset + limit, found.size());
    if (offset < found.size()) {
      for (Map.Entry<String, Map<String, String>> entry : found.subList(offset, toIndex)) {
        results.put(entry.getKey(), entry.getValue());
      }
    }

    long reported = root.path("number_of_results").asLong(found.size());
    return AuthoritySearchAnswer.of(results, found.size(), reported > found.size());
  }

  @Override
  public AuthorityDetailsAnswer details(String id) throws CedarException {
    String url = rorApiPrefix + ROR_API_V2_ORGANIZATIONS_PREFIX + UrlUtil.urlEncode(id);
    RegistryReply reply = RegistryReply.get(url, new HashMap<>());

    Map<String, Object> body = new HashMap<>();
    if (!reply.ok()) {
      // What ROR said is passed on when it said it in JSON; its status is passed on regardless.
      JsonNode refusal = reply.refusal();
      body.put("rawResponse", refusal);
      body.put("name", null);
      body.put("errors", refusal == null ? List.of() : errors(refusal));
      return AuthorityDetailsAnswer.failed(reply.status(), body);
    }

    JsonNode root = reply.json();
    body.put("rawResponse", root);
    body.put("id", textOrNull(root, "id"));
    body.put("name", bestName(root));
    return AuthorityDetailsAnswer.found(body);
  }

  /**
   * The name ROR displays an organisation under.
   *
   * <p>An organisation carries several names — its acronym, its name in other languages — and the
   * one to show is the one typed {@code ror_display}. The first name of any type is the fallback,
   * so a record without the type is still named rather than dropped.
   */
  private static @Nullable String bestName(JsonNode node) {
    JsonNode namesNode = node.get("names");
    if (namesNode == null || !namesNode.isArray()) {
      return null;
    }

    String fallbackName = null;
    for (JsonNode name : namesNode) {
      JsonNode typesNode = name.get("types");
      JsonNode valueNode = name.get("value");
      if (typesNode != null && typesNode.isArray()) {
        for (JsonNode type : typesNode) {
          if ("ror_display".equals(type.textValue()) && valueNode != null) {
            return valueNode.textValue();
          }
        }
      }
      if (valueNode != null && fallbackName == null) {
        fallbackName = valueNode.textValue();
      }
    }
    return fallbackName;
  }

  private static Map<String, Map<String, String>> searchNames(JsonNode root) {
    Map<String, Map<String, String>> idToName = new LinkedHashMap<>();
    JsonNode itemsNode = root.get("items");
    if (itemsNode == null || !itemsNode.isArray()) {
      return idToName;
    }

    for (JsonNode item : itemsNode) {
      String rorId = textOrNull(item, "id");
      if (rorId == null) {
        continue;
      }
      String bestName = bestName(item);
      if (bestName != null) {
        Map<String, String> term = new HashMap<>();
        term.put("name", bestName);
        term.put("details", buildDetails(item));
        idToName.put(rorId, term);
      }
    }
    return idToName;
  }

  private static List<String> errors(JsonNode root) {
    List<String> errors = new ArrayList<>();
    JsonNode errorsNode = root.get("errors");
    if (errorsNode != null && errorsNode.isArray()) {
      for (JsonNode error : errorsNode) {
        if (error != null) {
          errors.add(error.textValue());
        }
      }
    }
    return errors;
  }

  private static @Nullable String buildDetails(JsonNode item) {
    StringBuilder sb = new StringBuilder();

    JsonNode typesNode = item.get("types");
    if (typesNode != null && typesNode.isArray() && typesNode.size() > 0) {
      List<String> types = new ArrayList<>();
      for (JsonNode type : typesNode) {
        if (type != null && type.isTextual()) {
          types.add(type.textValue());
        }
      }
      if (!types.isEmpty()) {
        sb.append("Resource is of type ").append(String.join(", ", types));
      }
    }

    // The configured API answers in ROR's version 2 shape: the country belongs to a location, and a
    // link carries its type beside its URL. This read version 1's top-level country and plain-string
    // links, so it found neither.
    JsonNode countryNameNode = item.path("locations").path(0).path("geonames_details").path("country_name");
    if (countryNameNode.isTextual()) {
      if (sb.length() > 0) {
        sb.append(", ");
      }
      sb.append("located in ").append(countryNameNode.textValue());
    }

    for (JsonNode link : item.path("links")) {
      if ("website".equals(link.path("type").textValue()) && link.path("value").isTextual()) {
        if (sb.length() > 0) {
          sb.append(", ");
        }
        sb.append("with URL ").append(link.path("value").textValue());
        break;
      }
    }
    return sb.length() > 0 ? sb.toString() : null;
  }

  private static @Nullable String textOrNull(JsonNode node, String field) {
    JsonNode value = node.get(field);
    return (value != null && value.isTextual()) ? value.textValue() : null;
  }
}
