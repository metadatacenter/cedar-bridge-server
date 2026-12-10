package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteGeoLocationPolygon {
  @JsonProperty("polygonPoint")
  private @Nullable List<DataCiteGeoLocationPoint> polygonPointsList;
  @JsonProperty("inPolygonPoint")
  private @Nullable DataCiteGeoLocationPoint inPolygonPoint;

  public @Nullable List<DataCiteGeoLocationPoint> getPolygonPointsList() {
    return polygonPointsList;
  }

  public void setPolygonPointsList(@Nullable List<DataCiteGeoLocationPoint> polygonPointsList) {
    this.polygonPointsList = polygonPointsList;
  }

  public @Nullable DataCiteGeoLocationPoint getInPolygonPoint() {
    return inPolygonPoint;
  }

  public void setInPolygonPoint(@Nullable DataCiteGeoLocationPoint inPolygonPoint) {
    this.inPolygonPoint = inPolygonPoint;
  }
}
