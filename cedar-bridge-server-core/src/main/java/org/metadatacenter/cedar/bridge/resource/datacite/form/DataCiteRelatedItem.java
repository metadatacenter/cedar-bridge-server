package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteRelatedItem {
  @JsonProperty("relatedItemType")
  private @Nullable String relatedItemType;
  @JsonProperty("relationType")
  private @Nullable String relationType;
  @JsonProperty("volume")
  private @Nullable String volume;
  @JsonProperty("issue")
  private @Nullable String issue;
  @JsonProperty("firstPage")
  private @Nullable String firstPage;
  @JsonProperty("lastPage")
  private @Nullable String lastPage;
  @JsonProperty("publicationYear")
  private @Nullable Integer publicationYear;
  @JsonProperty("publisher")
  private @Nullable String publisher;
  @JsonProperty("edition")
  private @Nullable String edition;
  @JsonProperty("relatedItemIdentifier")
  private @Nullable DataCiteRelatedItemIdentifier relatedItemIdentifier;
  @JsonProperty("creators")
  private @Nullable List<DataCiteCreator> creators;
  @JsonProperty("titles")
  private @Nullable List<DataCiteTitle> titles;
  @JsonProperty("number")
  private @Nullable String number;
  @JsonProperty("numberType")
  private @Nullable String numberType;
  @JsonProperty("contributors")
  private @Nullable List<DataCiteRelatedItemContributor> contributors;

  public @Nullable String getRelatedItemType() {
    return relatedItemType;
  }

  public void setRelatedItemType(@Nullable String relatedItemType) {
    this.relatedItemType = relatedItemType;
  }

  public @Nullable String getRelationType() {
    return relationType;
  }

  public void setRelationType(@Nullable String relationType) {
    this.relationType = relationType;
  }

  public @Nullable String getVolume() {
    return volume;
  }

  public void setVolume(@Nullable String volume) {
    this.volume = volume;
  }

  public @Nullable String getIssue() {
    return issue;
  }

  public void setIssue(@Nullable String issue) {
    this.issue = issue;
  }

  public @Nullable String getFirstPage() {
    return firstPage;
  }

  public void setFirstPage(@Nullable String firstPage) {
    this.firstPage = firstPage;
  }

  public @Nullable String getLastPage() {
    return lastPage;
  }

  public void setLastPage(@Nullable String lastPage) {
    this.lastPage = lastPage;
  }

  public @Nullable Integer getPublicationYear() {
    return publicationYear;
  }

  public void setPublicationYear(@Nullable Integer publicationYear) {
    this.publicationYear = publicationYear;
  }

  public @Nullable String getPublisher() {
    return publisher;
  }

  public void setPublisher(@Nullable String publisher) {
    this.publisher = publisher;
  }

  public @Nullable String getEdition() {
    return edition;
  }

  public void setEdition(@Nullable String edition) {
    this.edition = edition;
  }

  public @Nullable DataCiteRelatedItemIdentifier getRelatedItemIdentifier() {
    return relatedItemIdentifier;
  }

  public void setRelatedItemIdentifier(@Nullable DataCiteRelatedItemIdentifier relatedItemIdentifier) {
    this.relatedItemIdentifier = relatedItemIdentifier;
  }

  public @Nullable List<DataCiteCreator> getCreators() {
    return creators;
  }

  public void setCreators(@Nullable List<DataCiteCreator> creators) {
    this.creators = creators;
  }

  public @Nullable List<DataCiteTitle> getTitles() {
    return titles;
  }

  public void setTitles(@Nullable List<DataCiteTitle> titles) {
    this.titles = titles;
  }

  public @Nullable String getNumber() {
    return number;
  }

  public void setNumber(@Nullable String number) {
    this.number = number;
  }

  public @Nullable String getNumberType() {
    return numberType;
  }

  public void setNumberType(@Nullable String numberType) {
    this.numberType = numberType;
  }

  public @Nullable List<DataCiteRelatedItemContributor> getContributors() {
    return contributors;
  }

  public void setContributors(@Nullable List<DataCiteRelatedItemContributor> contributors) {
    this.contributors = contributors;
  }
}
