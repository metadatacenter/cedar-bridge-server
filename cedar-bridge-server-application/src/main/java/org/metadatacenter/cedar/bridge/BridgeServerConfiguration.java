package org.metadatacenter.cedar.bridge;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;
import org.metadatacenter.cedar.util.dw.CedarMicroserviceConfiguration;

public class BridgeServerConfiguration extends CedarMicroserviceConfiguration {

  private @Nullable String compToxCacheFile;
  private int compToxRefreshHours;

  /** Zero keeps the startup-only load. Periodic refresh requires a persistent, validated registry. */
  @JsonProperty("compToxRefreshHours")
  public int getCompToxRefreshHours() {
    return compToxRefreshHours;
  }

  @JsonProperty("compToxRefreshHours")
  public void setCompToxRefreshHours(int hours) {
    if (hours < 0) throw new IllegalArgumentException("compToxRefreshHours must be nonnegative");
    compToxRefreshHours = hours;
  }

  /**
   * Where the bridge keeps the last complete CompTox load, so that a restart during an EPA outage can
   * still serve PFAS lookups. Absent or blank, which is the default, nothing is stored.
   */
  @JsonProperty("compToxCacheFile")
  public @Nullable String getCompToxCacheFile() {
    return compToxCacheFile;
  }

  @JsonProperty("compToxCacheFile")
  public void setCompToxCacheFile(@Nullable String compToxCacheFile) {
    this.compToxCacheFile = compToxCacheFile;
  }
}
