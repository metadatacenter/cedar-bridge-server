package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteContributor {
  @JsonProperty("name")
  private @Nullable String name;
  @JsonProperty("nameType")
  private @Nullable String nameType;
  @JsonProperty("givenName")
  private @Nullable String givenName;
  @JsonProperty("familyName")
  private @Nullable String familyName;
  @JsonProperty("affiliation")
  private @Nullable List<DataCiteAffiliation> affiliations;
  @JsonProperty("contributorType")
  private @Nullable String contributorType;
  @JsonProperty("nameIdentifiers")
  private @Nullable List<DataCiteNameIdentifier> nameIdentifiers;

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

  public @Nullable List<DataCiteAffiliation> getAffiliations() {
    return affiliations;
  }

  public void setAffiliations(@Nullable List<DataCiteAffiliation> affiliations) {
    this.affiliations = affiliations;
  }

  public @Nullable String getContributorType() {
    return contributorType;
  }

  public void setContributorType(@Nullable String contributorType) {
    this.contributorType = contributorType;
  }

  public @Nullable List<DataCiteNameIdentifier> getNameIdentifiers() {
    return nameIdentifiers;
  }

  public void setNameIdentifiers(@Nullable List<DataCiteNameIdentifier> nameIdentifiers) {
    this.nameIdentifiers = nameIdentifiers;
  }
}
