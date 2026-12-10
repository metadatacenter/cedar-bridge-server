package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteAffiliation {
  @JsonProperty("name")
  private @Nullable String name;
  @JsonProperty("affiliationIdentifier")
  private @Nullable String affiliationIdentifier;
  @JsonProperty("affiliationIdentifierScheme")
  private @Nullable String affiliationIdentifierScheme;
  @JsonProperty("schemeUri")
  private @Nullable String affiliationSchemeURI;

  public @Nullable String getName() {
    return name;
  }

  public void setName(@Nullable String name) {
    this.name = name;
  }

  public @Nullable String getAffiliationIdentifier() {
    return affiliationIdentifier;
  }

  public void setAffiliationIdentifier(@Nullable String affiliationIdentifier) {
    this.affiliationIdentifier = affiliationIdentifier;
  }

  public @Nullable String getAffiliationIdentifierScheme() {
    return affiliationIdentifierScheme;
  }

  public void setAffiliationIdentifierScheme(@Nullable String affiliationIdentifierScheme) {
    this.affiliationIdentifierScheme = affiliationIdentifierScheme;
  }

  public @Nullable String getAffiliationSchemeURI() {
    return affiliationSchemeURI;
  }

  public void setAffiliationSchemeURI(@Nullable String affiliationSchemeURI) {
    this.affiliationSchemeURI = affiliationSchemeURI;
  }
}
