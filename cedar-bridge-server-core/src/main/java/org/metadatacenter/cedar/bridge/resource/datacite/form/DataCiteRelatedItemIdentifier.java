package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteRelatedItemIdentifier {
  @JsonProperty("relatedItemIdentifier")
  private @Nullable String relatedItemIdentifier;
  @JsonProperty("relatedItemIdentifierType")
  private @Nullable String relatedItemIdentifierType;
  @JsonProperty("relatedMetadataScheme")
  private @Nullable String relatedMetadataScheme;
  @JsonProperty("schemeURI")
  private @Nullable String schemeUri;
  @JsonProperty("schemeType")
  private @Nullable String schemeType;

  public @Nullable String getRelatedItemIdentifier() {
    return relatedItemIdentifier;
  }

  public void setRelatedItemIdentifier(@Nullable String relatedItemIdentifier) {
    this.relatedItemIdentifier = relatedItemIdentifier;
  }

  public @Nullable String getRelatedItemIdentifierType() {
    return relatedItemIdentifierType;
  }

  public void setRelatedItemIdentifierType(@Nullable String relatedItemIdentifierType) {
    this.relatedItemIdentifierType = relatedItemIdentifierType;
  }

  public @Nullable String getRelatedMetadataScheme() {
    return relatedMetadataScheme;
  }

  public void setRelatedMetadataScheme(@Nullable String relatedMetadataScheme) {
    this.relatedMetadataScheme = relatedMetadataScheme;
  }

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
}
