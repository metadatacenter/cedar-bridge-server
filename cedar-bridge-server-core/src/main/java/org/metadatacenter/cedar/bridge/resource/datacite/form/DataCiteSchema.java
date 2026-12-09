package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonProperty;

public class DataCiteSchema {
  @JsonProperty("data")
  private Data data;

  @SuppressWarnings("NullAway.Init")
  public DataCiteSchema() {
  }

  public Data getData() {
    return data;
  }

  public void setData(Data data) {
    this.data = data;
  }
}
