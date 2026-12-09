package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteDate {
  @JsonProperty("date")
  private @Nullable String date;
  @JsonProperty("dateType")
  private @Nullable String dateType;
  @JsonProperty("dateInformation")
  private @Nullable String dateInformation;

  public @Nullable String getDate() {
    return date;
  }

  public void setDate(@Nullable String date) {
    this.date = date;
  }

  public @Nullable String getDateType() {
    return dateType;
  }

  public void setDateType(@Nullable String dateType) {
    this.dateType = dateType;
  }

  public @Nullable String getDateInformation() {
    return dateInformation;
  }

  public void setDateInformation(@Nullable String dateInformation) {
    this.dateInformation = dateInformation;
  }
}
