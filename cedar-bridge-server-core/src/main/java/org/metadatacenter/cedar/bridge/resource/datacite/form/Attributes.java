package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * The attributes of a DOI, as DataCite registers them. A request names every property, null where the
 * DOI has no value, because DataCite keeps a property that an update leaves out. The objects below the
 * attributes leave out a property with no value, since DataCite replaces each list of them whole.
 */
public class Attributes {
  @JsonProperty("prefix")
  private @Nullable String prefix;
  @JsonProperty("event")
  private @Nullable String event;
  @JsonProperty("url")
  private @Nullable String url;
  @JsonProperty("schemaVersion")
  private @Nullable String schemaVersion;
  @JsonProperty("creators")
  private @Nullable List<DataCiteCreator> creators;
  @JsonProperty("titles")
  private @Nullable List<DataCiteTitle> titles;
  @JsonProperty("publisher")
  private @Nullable String publisher;
  @JsonProperty("publicationYear")
  private int publicationYear;
  @JsonProperty("subjects")
  private @Nullable List<DataCiteSubject> subjects;
  @JsonProperty("contributors")
  private @Nullable List<DataCiteContributor> contributors;
  @JsonProperty("dates")
  private @Nullable List<DataCiteDate> dates;
  @JsonProperty("alternateIdentifiers")
  private @Nullable List<DataCiteAlternateIdentifier> alternateIdentifiers;
  @JsonProperty("language")
  private @Nullable String language;
  @JsonProperty("types")
  private @Nullable DataCiteType types;
  @JsonProperty("relatedIdentifiers")
  private @Nullable List<DataCiteRelatedIdentifier> relatedIdentifiers;
  @JsonProperty("sizes")
  private @Nullable List<String> sizes;
  @JsonProperty("formats")
  private @Nullable List<String> formats;
  @JsonProperty("version")
  private @Nullable String version;
  @JsonProperty("rightsList")
  private @Nullable List<DataCiteRights> rightsList;
  @JsonProperty("descriptions")
  private @Nullable List<DataCiteDescription> descriptions;
  @JsonProperty("geoLocations")
  private @Nullable List<DataCiteGeoLocation> geoLocations;
  @JsonProperty("fundingReferences")
  private @Nullable List<DataCiteFundingReference> fundingReferences;
  @JsonProperty("relatedItems")
  private @Nullable List<DataCiteRelatedItem> relatedItems;

  public Attributes() {
  }

  public @Nullable String getPrefix() {
    return prefix;
  }

  public void setPrefix(@Nullable String prefix) {
    this.prefix = prefix;
  }

  public @Nullable String getEvent() {
    return event;
  }

  public void setEvent(@Nullable String event) {
    this.event = event;
  }

  public @Nullable String getUrl() {
    return url;
  }

  public void setUrl(@Nullable String url) {
    this.url = url;
  }

  public @Nullable String getSchemaVersion() {
    return schemaVersion;
  }

  public void setSchemaVersion(@Nullable String schemaVersion) {
    this.schemaVersion = schemaVersion;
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


  public @Nullable String getPublisher() {
    return publisher;
  }

  public void setPublisher(@Nullable String publisher) {
    this.publisher = publisher;
  }

  public int getPublicationYear() {
    return publicationYear;
  }

  public void setPublicationYear(int publicationYear) {
    this.publicationYear = publicationYear;
  }

  public @Nullable List<DataCiteSubject> getSubjects() {
    return subjects;
  }

  public void setSubjects(@Nullable List<DataCiteSubject> subjects) {
    this.subjects = subjects;
  }

  public @Nullable List<DataCiteContributor> getContributors() {
    return contributors;
  }

  public void setContributors(@Nullable List<DataCiteContributor> contributors) {
    this.contributors = contributors;
  }

  public @Nullable List<DataCiteDate> getDates() {
    return dates;
  }

  public void setDates(@Nullable List<DataCiteDate> dates) {
    this.dates = dates;
  }

  public @Nullable List<DataCiteAlternateIdentifier> getAlternateIdentifiers() {
    return alternateIdentifiers;
  }

  public void setAlternateIdentifiers(@Nullable List<DataCiteAlternateIdentifier> alternateIdentifiers) {
    this.alternateIdentifiers = alternateIdentifiers;
  }

  public @Nullable String getLanguage() {
    return language;
  }

  public void setLanguage(@Nullable String language) {
    this.language = language;
  }

  public @Nullable DataCiteType getTypes() {
    return types;
  }

  public void setTypes(@Nullable DataCiteType types) {
    this.types = types;
  }

  public @Nullable List<DataCiteRelatedIdentifier> getRelatedIdentifiers() {
    return relatedIdentifiers;
  }

  public void setRelatedIdentifiers(@Nullable List<DataCiteRelatedIdentifier> relatedIdentifiers) {
    this.relatedIdentifiers = relatedIdentifiers;
  }

  public @Nullable List<String> getSizes() {
    return sizes;
  }

  public void setSizes(@Nullable List<String> sizes) {
    this.sizes = sizes;
  }

  public @Nullable List<String> getFormats() {
    return formats;
  }

  public void setFormats(@Nullable List<String> formats) {
    this.formats = formats;
  }

  public @Nullable String getVersion() {
    return version;
  }

  public void setVersion(@Nullable String version) {
    this.version = version;
  }

  public @Nullable List<DataCiteRights> getRightsList() {
    return rightsList;
  }

  public void setRightsList(@Nullable List<DataCiteRights> rightsList) {
    this.rightsList = rightsList;
  }

  public @Nullable List<DataCiteDescription> getDescriptions() {
    return descriptions;
  }

  public void setDescriptions(@Nullable List<DataCiteDescription> descriptions) {
    this.descriptions = descriptions;
  }

  public @Nullable List<DataCiteGeoLocation> getGeoLocations() {
    return geoLocations;
  }

  public void setGeoLocations(@Nullable List<DataCiteGeoLocation> geoLocations) {
    this.geoLocations = geoLocations;
  }

  public @Nullable List<DataCiteFundingReference> getFundingReferences() {
    return fundingReferences;
  }

  public void setFundingReferences(@Nullable List<DataCiteFundingReference> fundingReferences) {
    this.fundingReferences = fundingReferences;
  }

  public @Nullable List<DataCiteRelatedItem> getRelatedItems() {
    return relatedItems;
  }

  public void setRelatedItems(@Nullable List<DataCiteRelatedItem> relatedItems) {
    this.relatedItems = relatedItems;
  }
}
