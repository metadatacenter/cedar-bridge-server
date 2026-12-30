package org.metadatacenter.cedar.bridge.resources.doi;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.metadatacenter.cedar.bridge.ScratchNeo4j;
import org.neo4j.driver.Session;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The graph store meets the contract, and keeps each record on a node of its own under a constraint. */
@Tag("integration")
class Neo4jDoiRegistrationStoreTest extends DoiRegistrationStoreContract {

  private Neo4jDoiRegistrationStore store;

  @BeforeEach
  void emptyGraph() {
    ScratchNeo4j.clear();
    store = open();
  }

  private static Neo4jDoiRegistrationStore open() {
    return new Neo4jDoiRegistrationStore(ScratchNeo4j.driver());
  }

  @Override
  DoiRegistrationStore store() {
    return store;
  }

  @Override
  DoiRegistrationStore restarted() {
    return open();
  }

  @Test
  void eachRecordIsANodeOfItsOwnUnderAUniquenessConstraint() {
    store.claim(ARTIFACT, DOI, DoiRegistrationState.RESERVED, USER);

    try (Session session = ScratchNeo4j.driver().session()) {
      assertEquals(1, session.run("MATCH (r:CedarDoiRegistration) RETURN count(r) AS n").single().get("n").asInt());
      assertEquals(USER, session.run("MATCH (r:CedarDoiRegistration) RETURN r.createdBy AS user")
          .single().get("user").asString());
      List<String> constraints = session.run("SHOW CONSTRAINTS YIELD name RETURN name").list(
          row -> row.get("name").asString());
      assertTrue(constraints.contains("cedar_doi_registration_source"), constraints.toString());
    }
  }

  @Test
  void resolvesHistoricalDoiAttachedDirectlyToAnArtifactNode() {
    String historicalArtifact = "https://repo.metadatacenter.org/templates/11111111-2222-3333-4444-555555555555";
    String historicalDoi = "10.5072/hist-0001";
    try (Session session = ScratchNeo4j.driver().session()) {
      session.run("CREATE (:Artifact:Template {`@id`: $id, doi: $doi})",
          java.util.Map.of("id", historicalArtifact, "doi", "https://doi.org/" + historicalDoi)).consume();
    }

    assertEquals(historicalArtifact, store.findSourceArtifactIdByDoi(historicalDoi).orElseThrow());
    assertEquals(historicalArtifact, store.findSourceArtifactIdByDoi("10.5072/HIST-0001").orElseThrow());
    assertTrue(store.findSourceArtifactIdByDoi("10.5072/unowned-0001").isEmpty());
  }
}
