package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteRights {
  @JsonProperty("rights")
  private @Nullable String rights;
  @JsonProperty("rightsUri")
  private @Nullable String rightsUri;
  @JsonProperty("schemeUri")
  private @Nullable String schemeUri;
  @JsonProperty("rightsIdentifier")
  private @Nullable String rightsIdentifier;
  @JsonProperty("rightsIdentifierScheme")
  private @Nullable String rightsIdentifierScheme;

  public @Nullable String getRights() {
    return rights;
  }

  public void setRights(@Nullable String rights) {
    this.rights = rights;
  }

  public @Nullable String getRightsUri() {
    return rightsUri;
  }

  public void setRightsUri(@Nullable String rightsUri) {
    this.rightsUri = rightsUri;
  }

  public @Nullable String getSchemeUri() {
    return schemeUri;
  }

  public void setSchemeUri(@Nullable String schemeUri) {
    this.schemeUri = schemeUri;
  }

  public @Nullable String getRightsIdentifier() {
    return rightsIdentifier;
  }

  public void setRightsIdentifier(@Nullable String rightsIdentifier) {
    this.rightsIdentifier = rightsIdentifier;
  }

  public @Nullable String getRightsIdentifierScheme() {
    return rightsIdentifierScheme;
  }

  public void setRightsIdentifierScheme(@Nullable String rightsIdentifierScheme) {
    this.rightsIdentifierScheme = rightsIdentifierScheme;
  }
}
