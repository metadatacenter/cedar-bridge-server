package org.metadatacenter.cedar.bridge.resources.doi;

import org.junit.jupiter.api.Test;
import org.metadatacenter.config.CedarConfig;
import org.metadatacenter.config.DataCiteConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DataCiteSettingsTest {

  @Test
  void resolvesLocalHttpStandInEndpointAndTrimsTrailingSlashes() {
    CedarConfig config = mock(CedarConfig.class, RETURNS_DEEP_STUBS);
    DataCiteConfig dataCite = config.getBridgeConfig().getDataCite();
    when(dataCite.isEnabled()).thenReturn(true);
    when(dataCite.getEndpointUrl()).thenReturn("http://127.0.0.1:18080/dois/");
    when(dataCite.getRepositoryId()).thenReturn("CEDAR.STANDIN");
    when(dataCite.getPassword()).thenReturn("super-secret-value");
    when(dataCite.getTemplateId()).thenReturn("https://repo.metadatacenter.org/templates/1");
    when(dataCite.getPrefix()).thenReturn("10.5072");

    DataCiteSettings settings = DataCiteSettings.from(config);

    assertTrue(settings.enabled());
    assertEquals("http://127.0.0.1:18080/dois", settings.endpointUrl());
    assertEquals("CEDAR.STANDIN", settings.repositoryId());
    assertEquals("10.5072", settings.prefix());
    assertFalse(settings.toString().contains("super-secret-value"), "toString must never disclose credentials");
  }

  @Test
  void preservesProductionHttpsEndpointUnchanged() {
    DataCiteSettings settings = new DataCiteSettings(true, "https://api.datacite.org/dois",
        "CEDAR.PROD", "pw", "tpl", "10.82658");
    assertEquals("https://api.datacite.org/dois", settings.endpointUrl());
  }
}
