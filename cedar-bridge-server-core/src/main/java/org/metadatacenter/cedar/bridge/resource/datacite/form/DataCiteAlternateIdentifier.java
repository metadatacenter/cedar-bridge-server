package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteAlternateIdentifier {
  @JsonProperty("alternateIdentifier")
  private @Nullable String alternateIdentifier;
  @JsonProperty("alternateIdentifierType")
  private @Nullable String alternateIdentifierType;

  public @Nullable String getAlternateIdentifier() {
    return alternateIdentifier;
  }

  public void setAlternateIdentifier(@Nullable String alternateIdentifier) {
    this.alternateIdentifier = alternateIdentifier;
  }

  public @Nullable String getAlternateIdentifierType() {
    return alternateIdentifierType;
  }

  public void setAlternateIdentifierType(@Nullable String alternateIdentifierType) {
    this.alternateIdentifierType = alternateIdentifierType;
  }
}
