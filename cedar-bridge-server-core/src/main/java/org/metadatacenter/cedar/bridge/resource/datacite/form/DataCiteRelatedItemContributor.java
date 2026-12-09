package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteRelatedItemContributor {
  @JsonProperty("name")
  private @Nullable String name;
  @JsonProperty("nameType")
  private @Nullable String nameType;
  @JsonProperty("givenName")
  private @Nullable String givenName;
  @JsonProperty("familyName")
  private @Nullable String familyName;
  @JsonProperty("contributorType")
  private @Nullable String contributorType;

  public @Nullable String getName() {
    return name;
  }

  public void setName(@Nullable String name) {
    this.name = name;
  }

  public @Nullable String getNameType() {
    return nameType;
  }

  public void setNameType(@Nullable String nameType) {
    this.nameType = nameType;
  }

  public @Nullable String getGivenName() {
    return givenName;
  }

  public void setGivenName(@Nullable String givenName) {
    this.givenName = givenName;
  }

  public @Nullable String getFamilyName() {
    return familyName;
  }

  public void setFamilyName(@Nullable String familyName) {
    this.familyName = familyName;
  }

  public @Nullable String getContributorType() {
    return contributorType;
  }

  public void setContributorType(@Nullable String contributorType) {
    this.contributorType = contributorType;
  }
}
