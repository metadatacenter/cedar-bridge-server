package org.metadatacenter.cedar.bridge.resources.doi;

import com.fasterxml.jackson.databind.JsonNode;
import org.jspecify.annotations.Nullable;
import org.metadatacenter.bridge.CedarDataServices;
import org.metadatacenter.cedar.bridge.resource.datacite.DataciteConstants;
import org.metadatacenter.error.CedarErrorKey;
import org.metadatacenter.exception.CedarException;
import org.metadatacenter.id.CedarArtifactId;
import org.metadatacenter.model.BiboStatus;
import org.metadatacenter.model.CedarResourceType;
import org.metadatacenter.model.ModelNodeNames;
import org.metadatacenter.model.folderserver.basic.FolderServerArtifact;
import org.metadatacenter.rest.context.CedarRequestContext;
import org.metadatacenter.server.FolderServiceSession;
import org.metadatacenter.server.ResourcePermissionServiceSession;
import org.metadatacenter.server.security.model.permission.resource.ResourceCapability;
import org.metadatacenter.util.http.CedarResponse;

import jakarta.ws.rs.core.Response;
import java.util.Locale;
import java.util.Objects;

/**
 * Whether the caller may give an artifact a DOI: the caller can edit it, it is open, and a template is
 * published. The write permission is checked first, so a caller who cannot edit the artifact learns
 * nothing about its state.
 */
public final class DoiEligibility {

  private final CedarDataServices dataServices;

  public DoiEligibility(CedarDataServices dataServices) {
    this.dataServices = dataServices;
  }

  /** The refusal for an artifact that cannot have a DOI, or null for one that can. */
  public @Nullable Response refusal(CedarRequestContext context, CedarResourceType sourceArtifactType,
                          CedarArtifactId sourceArtifactId, JsonNode sourceArtifactJson) throws CedarException {
    if (!sourceArtifactType.supportsDOI()) {
      return CedarResponse
          .badRequest()
          .errorKey(CedarErrorKey.DOI_NOT_SUPPORTED_BY_RESOURCE_TYPE)
          .message("A " + sourceArtifactType.getValue().toLowerCase(Locale.ROOT) + " does not support DOIs")
          .parameter(DataciteConstants.RESOURCE_ID, sourceArtifactId)
          .build();
    }
    ResourcePermissionServiceSession permissionSession = dataServices.getResourcePermissionServiceSession(context);
    if (!permissionSession.userHasCapability(sourceArtifactId, ResourceCapability.UPDATE_RESOURCE)) {
      return CedarResponse
          .forbidden()
          .errorKey(CedarErrorKey.NO_WRITE_ACCESS_TO_ARTIFACT)
          .message("You do not have permission to edit the artifact")
          .parameter(DataciteConstants.RESOURCE_ID, sourceArtifactId)
          .build();
    }

    FolderServiceSession folderSession = dataServices.getFolderServiceSession(context);
    FolderServerArtifact folderServerResource = folderSession.findArtifactById(sourceArtifactId);
    if (folderServerResource == null) {
      return CedarResponse
          .notFound()
          .message("The source artifact is not found")
          .id(sourceArtifactId)
          .build();
    }
    if (!(folderServerResource.isOpen() || folderSession.isArtifactOpenImplicitly(sourceArtifactId))) {
      return CedarResponse
          .badRequest()
          .message("Please make the " + sourceArtifactType.getValue().toLowerCase(Locale.ROOT) + " open to create a DOI")
          .build();
    }

    JsonNode publicationStatus = sourceArtifactJson.get(ModelNodeNames.BIBO_STATUS);
    if (sourceArtifactType == CedarResourceType.TEMPLATE
        && (publicationStatus == null
        || !Objects.equals(publicationStatus.asText(), BiboStatus.PUBLISHED.getValue()))) {
      return CedarResponse
          .badRequest()
          .message("Please publish the template to create a DOI")
          .build();
    }
    return null;
  }

  /**
   * The refusal when the caller cannot read the CEDAR artifact associated with a DOI, or null when
   * they can. Mirrors the resource server's existence-after-denial order: a missing artifact is a
   * 404, while a present artifact the caller cannot read is a 403.
   */
  public @Nullable Response readRefusal(CedarRequestContext context, CedarArtifactId sourceArtifactId, String doi)
      throws CedarException {
    ResourcePermissionServiceSession permissionSession = dataServices.getResourcePermissionServiceSession(context);
    if (permissionSession.userHasCapability(sourceArtifactId, ResourceCapability.READ_RESOURCE)) {
      return null;
    }
    FolderServiceSession folderSession = dataServices.getFolderServiceSession(context);
    if (folderSession.findArtifactById(sourceArtifactId) == null) {
      return DoiResponses.doiNotOwned(doi);
    }
    return CedarResponse
        .forbidden()
        .errorKey(CedarErrorKey.NO_READ_ACCESS_TO_ARTIFACT)
        .message("You do not have permission to read the artifact associated with this DOI")
        .parameter(DataciteConstants.RESOURCE_ID, sourceArtifactId)
        .build();
  }
}
