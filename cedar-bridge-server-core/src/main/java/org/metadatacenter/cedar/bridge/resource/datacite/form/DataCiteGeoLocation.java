package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteGeoLocation {
  @JsonProperty("geoLocationPlace")
  private @Nullable String geoLocationPlace;
  @JsonProperty("geoLocationPoint")
  private @Nullable DataCiteGeoLocationPoint geoLocationPoint;
  @JsonProperty("geoLocationBox")
  private @Nullable DataCiteGeoLocationBox geoLocationBox;
  @JsonProperty("geoLocationPolygon")
  private @Nullable List<DataCiteGeoLocationPolygon> geoLocationPolygonList;

  public @Nullable String getGeoLocationPlace() {
    return geoLocationPlace;
  }

  public void setGeoLocationPlace(@Nullable String geoLocationPlace) {
    this.geoLocationPlace = geoLocationPlace;
  }

  public @Nullable DataCiteGeoLocationPoint getGeoLocationPoint() {
    return geoLocationPoint;
  }

  public void setGeoLocationPoint(@Nullable DataCiteGeoLocationPoint geoLocationPoint) {
    this.geoLocationPoint = geoLocationPoint;
  }

  public @Nullable DataCiteGeoLocationBox getGeoLocationBox() {
    return geoLocationBox;
  }

  public void setGeoLocationBox(@Nullable DataCiteGeoLocationBox geoLocationBox) {
    this.geoLocationBox = geoLocationBox;
  }

  public @Nullable List<DataCiteGeoLocationPolygon> getGeoLocationPolygonList() {
    return geoLocationPolygonList;
  }

  public void setGeoLocationPolygonList(@Nullable List<DataCiteGeoLocationPolygon> geoLocationPolygonList) {
    this.geoLocationPolygonList = geoLocationPolygonList;
  }
}
