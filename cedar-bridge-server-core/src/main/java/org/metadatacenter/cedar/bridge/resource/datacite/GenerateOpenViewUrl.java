package org.metadatacenter.cedar.bridge.resource.datacite;

import org.jspecify.annotations.Nullable;
import org.metadatacenter.config.CedarConfig;
import org.metadatacenter.id.CedarFQResourceId;
import org.metadatacenter.id.CedarResourceAddress;
import org.metadatacenter.model.CedarResourceType;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class GenerateOpenViewUrl {

  /** New registrations always use the current OpenView address. */
  public static @Nullable String getOpenViewUrl(String sourceArtifactId, CedarConfig cedarConfig) {
    List<String> pages = landingPages(sourceArtifactId, cedarConfig);
    return pages.isEmpty() ? null : pages.getFirst();
  }

  /**
   * Earlier registrations encoded the entire artifact IRI in the final path segment.
   * Build both addresses from the source so a match also checks the OpenView host,
   * collection and, for the full IRI, the repository. Some IDs still use the full form only.
   */
  public static List<String> landingPages(String sourceArtifactId, CedarConfig cedarConfig) {
    CedarResourceType type = resourceIdOf(sourceArtifactId).getType();
    if (type == null || !type.supportsDOI()) {
      return List.of();
    }
    String base = cedarConfig.getServers().getOpenview().getUriBase() + type.getPrefix() + "/";
    String pathId = CedarResourceAddress.pathId(sourceArtifactId);
    String current = base + URLEncoder.encode(pathId, StandardCharsets.UTF_8);
    if (pathId.equals(sourceArtifactId)) {
      return List.of(current);
    }
    return List.of(current, base + URLEncoder.encode(sourceArtifactId, StandardCharsets.UTF_8));
  }

  /** The parts of an artifact identifier that the bridge has already read the artifact by. */
  static CedarFQResourceId resourceIdOf(String sourceArtifactId) {
    CedarFQResourceId resourceId = CedarFQResourceId.build(sourceArtifactId);
    if (resourceId == null) {
      throw new IllegalArgumentException("The identifier " + sourceArtifactId + " is not a CEDAR resource identifier");
    }
    return resourceId;
  }
}
