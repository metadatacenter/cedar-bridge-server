package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteRelatedIdentifier {
  @JsonProperty("schemeUri")
  private @Nullable String schemeUri;
  @JsonProperty("schemeType")
  private @Nullable String schemeType;
  @JsonProperty("relationType")
  private @Nullable String relationType;
  @JsonProperty("relatedIdentifier")
  private @Nullable String relatedIdentifier;
  @JsonProperty("resourceTypeGeneral")
  private @Nullable String resourceTypeGeneral;
  @JsonProperty("relatedIdentifierType")
  private @Nullable String relatedIdentifierType;
  @JsonProperty("relatedMetadataScheme")
  private @Nullable String relatedMetadataScheme;

  public @Nullable String getSchemeUri() {
    return schemeUri;
  }

  public void setSchemeUri(@Nullable String schemeUri) {
    this.schemeUri = schemeUri;
  }

  public @Nullable String getSchemeType() {
    return schemeType;
  }

  public void setSchemeType(@Nullable String schemeType) {
    this.schemeType = schemeType;
  }

  public @Nullable String getRelationType() {
    return relationType;
  }

  public void setRelationType(@Nullable String relationType) {
    this.relationType = relationType;
  }

  public @Nullable String getRelatedIdentifier() {
    return relatedIdentifier;
  }

  public void setRelatedIdentifier(@Nullable String relatedIdentifier) {
    this.relatedIdentifier = relatedIdentifier;
  }

  public @Nullable String getResourceTypeGeneral() {
    return resourceTypeGeneral;
  }

  public void setResourceTypeGeneral(@Nullable String resourceTypeGeneral) {
    this.resourceTypeGeneral = resourceTypeGeneral;
  }

  public @Nullable String getRelatedIdentifierType() {
    return relatedIdentifierType;
  }

  public void setRelatedIdentifierType(@Nullable String relatedIdentifierType) {
    this.relatedIdentifierType = relatedIdentifierType;
  }

  public @Nullable String getRelatedMetadataScheme() {
    return relatedMetadataScheme;
  }

  public void setRelatedMetadataScheme(@Nullable String relatedMetadataScheme) {
    this.relatedMetadataScheme = relatedMetadataScheme;
  }
}
