package org.metadatacenter.cedar.bridge.resources.doi;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.metadatacenter.bridge.CedarDataServices;
import org.metadatacenter.id.CedarTemplateId;
import org.metadatacenter.model.BiboStatus;
import org.metadatacenter.model.CedarResourceType;
import org.metadatacenter.model.ModelNodeNames;
import org.metadatacenter.model.folderserver.basic.FolderServerArtifact;
import org.metadatacenter.rest.context.CedarRequestContext;
import org.metadatacenter.server.FolderServiceSession;
import org.metadatacenter.server.ResourcePermissionServiceSession;
import org.metadatacenter.server.security.model.permission.resource.ResourceCapability;

import jakarta.ws.rs.core.Response;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DoiEligibilityTest {

  private final CedarRequestContext context = mock(CedarRequestContext.class);
  private final CedarDataServices dataServices = mock(CedarDataServices.class);
  private final ResourcePermissionServiceSession permissionSession = mock(ResourcePermissionServiceSession.class);
  private final FolderServiceSession folderSession = mock(FolderServiceSession.class);
  private final FolderServerArtifact artifact = mock(FolderServerArtifact.class);
  private final CedarTemplateId templateId = CedarTemplateId.build(
      "https://repo.metadatacenter.org/templates/" + UUID.randomUUID());

  private DoiEligibility eligibility;
  private ObjectNode publishedTemplate;

  @BeforeEach
  void setUp() {
    eligibility = new DoiEligibility(dataServices);
    publishedTemplate = JsonNodeFactory.instance.objectNode()
        .put(ModelNodeNames.BIBO_STATUS, BiboStatus.PUBLISHED.getValue());
    when(dataServices.getResourcePermissionServiceSession(context)).thenReturn(permissionSession);
  }

  @Test
  void rejectsAUserWithoutWriteAccessBeforeCheckingArtifactState() throws Exception {
    when(permissionSession.userHasCapability(templateId, ResourceCapability.UPDATE_RESOURCE)).thenReturn(false);

    Response response = eligibility.refusal(
        context, CedarResourceType.TEMPLATE, templateId, publishedTemplate);

    assertEquals(Response.Status.FORBIDDEN.getStatusCode(), response.getStatus());
    verifyNoInteractions(folderSession);
  }

  @Test
  void rejectsAnArtifactThatIsNotOpen() throws Exception {
    allowWriteAndReturnArtifact();
    when(artifact.isOpen()).thenReturn(false);
    when(folderSession.isArtifactOpenImplicitly(templateId)).thenReturn(false);

    Response response = eligibility.refusal(
        context, CedarResourceType.TEMPLATE, templateId, publishedTemplate);

    assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
  }

  @Test
  void rejectsAnUnpublishedTemplate() throws Exception {
    allowWriteAndReturnArtifact();
    when(artifact.isOpen()).thenReturn(true);
    ObjectNode draftTemplate = JsonNodeFactory.instance.objectNode()
        .put(ModelNodeNames.BIBO_STATUS, BiboStatus.DRAFT.getValue());

    Response response = eligibility.refusal(
        context, CedarResourceType.TEMPLATE, templateId, draftTemplate);

    assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
  }

  @Test
  void acceptsAWritableOpenPublishedTemplate() throws Exception {
    allowWriteAndReturnArtifact();
    when(artifact.isOpen()).thenReturn(true);

    Response response = eligibility.refusal(
        context, CedarResourceType.TEMPLATE, templateId, publishedTemplate);

    assertNull(response);
  }

  @Test
  void rejectsResourceTypesThatDoNotSupportDois() throws Exception {
    var vcId = org.metadatacenter.id.CedarValueConstraintId.build(
        "https://repo.metadatacenter.org/value-constraints/" + UUID.randomUUID());

    Response response = eligibility.refusal(
        context, CedarResourceType.VALUE_CONSTRAINT, vcId, publishedTemplate);

    assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
    verifyNoInteractions(permissionSession, folderSession);
  }

  @Test
  void allowsReadWhenCallerHoldsReadCapability() throws Exception {
    when(permissionSession.userHasCapability(templateId, ResourceCapability.READ_RESOURCE)).thenReturn(true);

    Response response = eligibility.readRefusal(context, templateId, "10.5072/read-1");

    assertNull(response);
    verifyNoInteractions(folderSession);
  }

  @Test
  void forbidsReadWhenArtifactExistsAndCallerLacksReadCapability() throws Exception {
    when(permissionSession.userHasCapability(templateId, ResourceCapability.READ_RESOURCE)).thenReturn(false);
    when(dataServices.getFolderServiceSession(context)).thenReturn(folderSession);
    when(folderSession.findArtifactById(templateId)).thenReturn(artifact);

    Response response = eligibility.readRefusal(context, templateId, "10.5072/read-2");

    assertEquals(Response.Status.FORBIDDEN.getStatusCode(), response.getStatus());
    org.metadatacenter.util.http.CedarError error =
        org.junit.jupiter.api.Assertions.assertInstanceOf(org.metadatacenter.util.http.CedarError.class, response.getEntity());
    assertEquals(org.metadatacenter.error.CedarErrorKey.NO_READ_ACCESS_TO_ARTIFACT.getValue(), error.errorKey);
  }

  @Test
  void returnsNotFoundWhenArtifactIsMissingAndCallerLacksReadCapability() throws Exception {
    when(permissionSession.userHasCapability(templateId, ResourceCapability.READ_RESOURCE)).thenReturn(false);
    when(dataServices.getFolderServiceSession(context)).thenReturn(folderSession);
    when(folderSession.findArtifactById(templateId)).thenReturn(null);

    Response response = eligibility.readRefusal(context, templateId, "10.5072/read-3");

    assertEquals(Response.Status.NOT_FOUND.getStatusCode(), response.getStatus());
    org.metadatacenter.util.http.CedarError error =
        org.junit.jupiter.api.Assertions.assertInstanceOf(org.metadatacenter.util.http.CedarError.class, response.getEntity());
    assertEquals(org.metadatacenter.error.CedarErrorKey.RESOURCE_NOT_FOUND.getValue(), error.errorKey);
  }

  private void allowWriteAndReturnArtifact() throws Exception {
    when(permissionSession.userHasCapability(templateId, ResourceCapability.UPDATE_RESOURCE)).thenReturn(true);
    when(dataServices.getFolderServiceSession(context)).thenReturn(folderSession);
    when(folderSession.findArtifactById(templateId)).thenReturn(artifact);
  }
}
