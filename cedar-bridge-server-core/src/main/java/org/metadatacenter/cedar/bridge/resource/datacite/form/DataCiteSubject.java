package org.metadatacenter.cedar.bridge.resource.datacite.form;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class DataCiteSubject {
  @JsonProperty("subject")
  private @Nullable String subject;
  @JsonProperty("schemeUri")
  private @Nullable String schemeUri;
  @JsonProperty("subjectScheme")
  private @Nullable String subjectScheme;
  @JsonProperty("classificationCode")
  private @Nullable String classificationCode;
  @JsonProperty("valueUri")
  private @Nullable String valueUri;

  public @Nullable String getValueUri() {
    return valueUri;
  }

  public void setValueUri(@Nullable String valueUri) {
    this.valueUri = valueUri;
  }

  public @Nullable String getSubject() {
    return subject;
  }

  public void setSubject(@Nullable String subject) {
    this.subject = subject;
  }

  public @Nullable String getSchemeUri() {
    return schemeUri;
  }

  public void setSchemeUri(@Nullable String schemeUri) {
    this.schemeUri = schemeUri;
  }

  public @Nullable String getSubjectScheme() {
    return subjectScheme;
  }

  public void setSubjectScheme(@Nullable String subjectScheme) {
    this.subjectScheme = subjectScheme;
  }

  public @Nullable String getClassificationCode() {
    return classificationCode;
  }

  public void setClassificationCode(@Nullable String classificationCode) {
    this.classificationCode = classificationCode;
  }
}
