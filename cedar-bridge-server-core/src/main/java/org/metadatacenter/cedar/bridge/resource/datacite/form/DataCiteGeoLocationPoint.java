package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteGeoLocationPoint {
  @JsonProperty("pointLatitude")
  private @Nullable Float pointLatitude;
  @JsonProperty("pointLongitude")
  private @Nullable Float pointLongitude;

  public @Nullable Float getPointLatitude() {
    return pointLatitude;
  }

  public void setPointLatitude(@Nullable Float pointLatitude) {
    this.pointLatitude = pointLatitude;
  }

  public @Nullable Float getPointLongitude() {
    return pointLongitude;
  }

  public void setPointLongitude(@Nullable Float pointLongitude) {
    this.pointLongitude = pointLongitude;
  }
}
