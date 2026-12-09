package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

public class Data {
  // To autogenerate the DOI, remove the "id" field
  @JsonProperty
  private @Nullable String id;

  public @Nullable String getId() {
    return id;
  }

  public void setId(@Nullable String id) {
    this.id = id;
  }

  @JsonProperty("type")
  private String type;

  @JsonProperty("attributes")
  private Attributes attributes;


  @SuppressWarnings("NullAway.Init")
  public Data() {
  }

  public String getType() {
    return type;
  }

  public void setType(String type) {
    this.type = type;
  }

  public Attributes getAttributes() {
    return attributes;
  }

  public void setAttributes(Attributes attributes) {
    this.attributes = attributes;
  }
}
