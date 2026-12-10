package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteGeoLocationBox {
  @JsonProperty("eastBoundLongitude")
  private @Nullable Float eastBoundLongitude;
  @JsonProperty("northBoundLatitude")
  private @Nullable Float northBoundLatitude;
  @JsonProperty("southBoundLatitude")
  private @Nullable Float southBoundLatitude;
  @JsonProperty("westBoundLongitude")
  private @Nullable Float westBoundLongitude;

  public @Nullable Float getEastBoundLongitude() {
    return eastBoundLongitude;
  }

  public void setEastBoundLongitude(@Nullable Float eastBoundLongitude) {
    this.eastBoundLongitude = eastBoundLongitude;
  }

  public @Nullable Float getNorthBoundLatitude() {
    return northBoundLatitude;
  }

  public void setNorthBoundLatitude(@Nullable Float northBoundLatitude) {
    this.northBoundLatitude = northBoundLatitude;
  }

  public @Nullable Float getSouthBoundLatitude() {
    return southBoundLatitude;
  }

  public void setSouthBoundLatitude(@Nullable Float southBoundLatitude) {
    this.southBoundLatitude = southBoundLatitude;
  }

  public @Nullable Float getWestBoundLongitude() {
    return westBoundLongitude;
  }

  public void setWestBoundLongitude(@Nullable Float westBoundLongitude) {
    this.westBoundLongitude = westBoundLongitude;
  }
}
