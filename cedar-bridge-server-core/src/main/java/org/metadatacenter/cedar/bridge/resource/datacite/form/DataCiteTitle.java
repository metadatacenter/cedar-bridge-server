package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteTitle {
  @JsonProperty("title")
  private @Nullable String title;
  @JsonProperty("titleType")
  private @Nullable String titleType;
  @JsonProperty("lang")
  private @Nullable String lang;

  public @Nullable String getTitle() {
    return title;
  }

  public void setTitle(@Nullable String title) {
    this.title = title;
  }

  public @Nullable String getTitleType() {
    return titleType;
  }

  public void setTitleType(@Nullable String titleType) {
    this.titleType = titleType;
  }

  public @Nullable String getLang() {
    return lang;
  }

  public void setLang(@Nullable String lang) {
    this.lang = lang;
  }
}

