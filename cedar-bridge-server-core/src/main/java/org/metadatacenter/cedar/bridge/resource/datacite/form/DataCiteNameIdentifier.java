package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteNameIdentifier {
  @JsonProperty("nameIdentifier")
  private @Nullable String nameIdentifier;
  @JsonProperty("nameIdentifierScheme")
  private @Nullable String nameIdentifierScheme;
  @JsonProperty("schemeUri")
  private @Nullable String schemeUri;

  public @Nullable String getNameIdentifier() {
    return nameIdentifier;
  }

  public void setNameIdentifier(@Nullable String nameIdentifier) {
    this.nameIdentifier = nameIdentifier;
  }

  public @Nullable String getNameIdentifierScheme() {
    return nameIdentifierScheme;
  }

  public void setNameIdentifierScheme(@Nullable String nameIdentifierScheme) {
    this.nameIdentifierScheme = nameIdentifierScheme;
  }

  public @Nullable String getSchemeUri() {
    return schemeUri;
  }

  public void setSchemeUri(@Nullable String schemeUri) {
    this.schemeUri = schemeUri;
  }
}
