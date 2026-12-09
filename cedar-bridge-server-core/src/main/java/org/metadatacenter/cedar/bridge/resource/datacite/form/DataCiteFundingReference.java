package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteFundingReference {
  @JsonProperty("awardUri")
  private @Nullable String awardUri;
  @JsonProperty("awardTitle")
  private @Nullable String awardTitle;
  @JsonProperty("funderName")
  private @Nullable String funderName;
  @JsonProperty("awardNumber")
  private @Nullable String awardNumber;
  @JsonProperty("funderIdentifier")
  private @Nullable String funderIdentifier;
  @JsonProperty("funderIdentifierType")
  private @Nullable String funderIdentifierType;
  @JsonProperty("schemeUri")
  private @Nullable String schemeUri;

  public @Nullable String getAwardUri() {
    return awardUri;
  }

  public void setAwardUri(@Nullable String awardUri) {
    this.awardUri = awardUri;
  }

  public @Nullable String getAwardTitle() {
    return awardTitle;
  }

  public void setAwardTitle(@Nullable String awardTitle) {
    this.awardTitle = awardTitle;
  }

  public @Nullable String getFunderName() {
    return funderName;
  }

  public void setFunderName(@Nullable String funderName) {
    this.funderName = funderName;
  }

  public @Nullable String getAwardNumber() {
    return awardNumber;
  }

  public void setAwardNumber(@Nullable String awardNumber) {
    this.awardNumber = awardNumber;
  }

  public @Nullable String getFunderIdentifier() {
    return funderIdentifier;
  }

  public void setFunderIdentifier(@Nullable String funderIdentifier) {
    this.funderIdentifier = funderIdentifier;
  }

  public @Nullable String getFunderIdentifierType() {
    return funderIdentifierType;
  }

  public void setFunderIdentifierType(@Nullable String funderIdentifierType) {
    this.funderIdentifierType = funderIdentifierType;
  }

  public @Nullable String getSchemeUri() {
    return schemeUri;
  }

  public void setSchemeUri(@Nullable String schemeUri) {
    this.schemeUri = schemeUri;
  }
}
