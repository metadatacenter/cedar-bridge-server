package org.metadatacenter.cedar.bridge.resource.datacite;

import org.jspecify.annotations.Nullable;
import org.metadatacenter.config.CedarConfig;
import org.metadatacenter.id.CedarFQResourceId;
import org.metadatacenter.model.CedarResourceType;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class GenerateOpenViewUrl {
  public static @Nullable String getOpenViewUrl(String sourceArtifactId, CedarConfig cedarConfig) {
    CedarResourceType cedarResourceType = resourceIdOf(sourceArtifactId).getType();
    String encodedSourceArtifactId = URLEncoder.encode(org.metadatacenter.id.CedarResourceAddress.pathId(sourceArtifactId), StandardCharsets.UTF_8);
    String uriBase = cedarConfig.getServers().getOpenview().getUriBase();
    if (cedarResourceType != null && cedarResourceType.supportsDOI()) {
      return uriBase + cedarResourceType.getPrefix() + "/" + encodedSourceArtifactId;
    } else {
      return null;
    }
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
