package org.metadatacenter.cedar.bridge;

import io.dropwizard.core.setup.Bootstrap;
import io.dropwizard.core.setup.Environment;
import io.dropwizard.lifecycle.AutoCloseableManager;
import org.metadatacenter.cedar.bridge.resources.*;
import org.metadatacenter.cedar.bridge.resources.doi.Neo4jDoiRegistrationStore;
import org.metadatacenter.cedar.bridge.resources.extauth.*;
import org.metadatacenter.cedar.util.dw.CedarMicroserviceIndexResource;
import org.metadatacenter.cedar.util.dw.CedarMicroserviceApplication;
import org.metadatacenter.config.CedarConfig;
import org.metadatacenter.model.ServerName;

import java.nio.file.Path;
import java.util.List;

public class BridgeServerApplication extends CedarMicroserviceApplication<BridgeServerConfiguration> {

  public static void main(String[] args) throws Exception {
    new BridgeServerApplication().run(args);
  }

  @Override
  protected ServerName getServerName() {
    return ServerName.BRIDGE;
  }

  @Override
  protected void initializeWithBootstrap(Bootstrap<BridgeServerConfiguration> bootstrap, CedarConfig cedarConfig) {
  }

  @Override
  public void initializeApp() {
  }

  @Override
  public void runApp(BridgeServerConfiguration configuration, Environment environment) {

    final CedarMicroserviceIndexResource index =
        new CedarMicroserviceIndexResource(cedarConfig, getServerName());
    environment.jersey().register(index);

    // The DOI records live in the graph, beside the outboxes the other servers keep there. The store
    // opens no connection until its first use, so the server starts without the graph as before.
    final Neo4jDoiRegistrationStore doiRegistrations = new Neo4jDoiRegistrationStore(cedarConfig);
    environment.lifecycle().manage(new AutoCloseableManager(doiRegistrations));
    final DataCiteResource dataCite = new DataCiteResource(cedarConfig, doiRegistrations);
    environment.jersey().register(dataCite);

    final String cacheFile = configuration.getCompToxCacheFile();
    if (configuration.getCompToxRefreshHours() > 0 && (cacheFile == null || cacheFile.isBlank())) {
      throw new IllegalArgumentException("Periodic CompTox refresh requires compToxCacheFile");
    }
    final SubstanceRegistry substanceRegistry = new SubstanceRegistry(cedarConfig,
        cacheFile == null || cacheFile.isBlank() ? null : Path.of(cacheFile));

    environment.lifecycle().manage(new SubstanceRegistryLoader(substanceRegistry,
        java.time.Duration.ofHours(configuration.getCompToxRefreshHours())));

    // One route for every external authority, in the order CEE's own descriptors list them. An
    // entry answers for one registry and says nothing about routing, parameters, pagination or
    // the envelope, which the resource owns and writes once — so an eighth authority is one class
    // and one line here.
    final ExternalAuthorityResource extAuth =
        new ExternalAuthorityResource(cedarConfig, createExternalAuthorities(substanceRegistry));
    environment.jersey().register(extAuth);

    environment.healthChecks().register("comp-tox", new CompToxHealthCheck(substanceRegistry));


  }

  /** The authorities the ext-auth route serves. A test replaces them with ones it can script. */
  protected List<ExternalAuthority> createExternalAuthorities(SubstanceRegistry substanceRegistry) {
    return List.of(
        new OrcidAuthority(cedarConfig),
        new RorAuthority(cedarConfig),
        new PfasAuthority(substanceRegistry),
        new PubMedAuthority(cedarConfig),
        new RridAuthority(cedarConfig),
        new NihGrantAuthority(),
        new DoiAuthority());
  }
}
