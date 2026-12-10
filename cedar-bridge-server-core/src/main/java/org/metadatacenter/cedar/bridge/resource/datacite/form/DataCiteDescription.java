package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteDescription {
  @JsonProperty("lang")
  private @Nullable String lang;
  @JsonProperty("description")
  private @Nullable String description;
  @JsonProperty("descriptionType")
  private @Nullable String descriptionType;

  public @Nullable String getLang() {
    return lang;
  }

  public void setLang(@Nullable String lang) {
    this.lang = lang;
  }

  public @Nullable String getDescription() {
    return description;
  }

  public void setDescription(@Nullable String description) {
    this.description = description;
  }

  public @Nullable String getDescriptionType() {
    return descriptionType;
  }

  public void setDescriptionType(@Nullable String descriptionType) {
    this.descriptionType = descriptionType;
  }
}
