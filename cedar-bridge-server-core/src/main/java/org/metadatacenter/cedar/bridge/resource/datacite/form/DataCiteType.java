package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteType {
  @JsonProperty("resourceType")
  private @Nullable String resourceType;
  @JsonProperty("resourceTypeGeneral")
  private @Nullable String resourceTypeGeneral;

  public @Nullable String getResourceType() {
    return resourceType;
  }

  public void setResourceType(@Nullable String resourceType) {
    this.resourceType = resourceType;
  }

  public @Nullable String getResourceTypeGeneral() {
    return resourceTypeGeneral;
  }

  public void setResourceTypeGeneral(@Nullable String resourceTypeGeneral) {
    this.resourceTypeGeneral = resourceTypeGeneral;
  }
}
