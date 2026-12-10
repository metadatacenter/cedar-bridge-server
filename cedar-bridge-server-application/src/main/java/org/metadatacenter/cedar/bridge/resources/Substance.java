package org.metadatacenter.cedar.bridge.resources;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

public class Substance {

  private @Nullable String dtxsid;
  private @Nullable String preferredName;
  private @Nullable String casrn;
  private @Nullable String molecularFormula;
  private @Nullable Double molecularWeight;
  private @Nullable String smiles;
  private @Nullable String inchi;
  private @Nullable String inchiKey;
  private @Nullable Integer synonymCount;
  private @Nullable String dsstoxCompoundId;
  private @Nullable String qcLevel;

  public Substance() {}

  @JsonProperty("dtxsid")
  public @Nullable String getDtxsid() {
    return dtxsid;
  }

  @JsonProperty("dtxsid")
  public void setDtxsid(@Nullable String dtxsid) {
    this.dtxsid = dtxsid;
  }

  @JsonProperty("preferredName")
  public @Nullable String getPreferredName() {
    return preferredName;
  }

  @JsonProperty("preferredName")
  public void setPreferredName(@Nullable String preferredName) {
    this.preferredName = preferredName;
  }

  @JsonProperty("casrn")
  public @Nullable String getCasrn() {
    return casrn;
  }

  @JsonProperty("casrn")
  public void setCasrn(@Nullable String casrn) {
    this.casrn = casrn;
  }

  @JsonProperty("molecularFormula")
  public @Nullable String getMolecularFormula() {
    return molecularFormula;
  }

  @JsonProperty("molecularFormula")
  public void setMolecularFormula(@Nullable String molecularFormula) {
    this.molecularFormula = molecularFormula;
  }

  @JsonProperty("molecularWeight")
  public @Nullable Double getMolecularWeight() {
    return molecularWeight;
  }

  @JsonProperty("molecularWeight")
  public void setMolecularWeight(@Nullable Double molecularWeight) {
    this.molecularWeight = molecularWeight;
  }

  @JsonProperty("smiles")
  public @Nullable String getSmiles() {
    return smiles;
  }

  @JsonProperty("smiles")
  public void setSmiles(@Nullable String smiles) {
    this.smiles = smiles;
  }

  @JsonProperty("inchi")
  public @Nullable String getInchi() {
    return inchi;
  }

  @JsonProperty("inchi")
  public void setInchi(@Nullable String inchi) {
    this.inchi = inchi;
  }

  @JsonProperty("inchikey")
  public @Nullable String getInchiKey() {
    return inchiKey;
  }

  @JsonProperty("inchikey")
  public void setInchiKey(@Nullable String inchiKey) {
    this.inchiKey = inchiKey;
  }

  @JsonProperty("synonymCount")
  public @Nullable Integer getSynonymCount() {
    return synonymCount;
  }

  @JsonProperty("synonymCount")
  public void setSynonymCount(@Nullable Integer synonymCount) {
    this.synonymCount = synonymCount;
  }

  @JsonProperty("dsstoxCompoundId")
  public @Nullable String getDsstoxCompoundId() {
    return dsstoxCompoundId;
  }

  @JsonProperty("dsstoxCompoundId")
  public void setDsstoxCompoundId(@Nullable String dsstoxCompoundId) {
    this.dsstoxCompoundId = dsstoxCompoundId;
  }

  @JsonProperty("qcLevel")
  public @Nullable String getQcLevel() {
    return qcLevel;
  }

  @JsonProperty("qcLevel")
  public void setQcLevel(@Nullable String qcLevel) {
    this.qcLevel = qcLevel;
  }
}
