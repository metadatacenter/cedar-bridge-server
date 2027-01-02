# cedar-bridge-server

[![CI](https://github.com/metadatacenter/cedar-bridge-server/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/metadatacenter/cedar-bridge-server/actions/workflows/ci.yml)

CEDAR's integration service for external identifiers and authorities. Its DataCite API transforms CEDAR
metadata into DataCite records, mints DOIs, and retrieves DOI metadata. Its external-authority API
normalizes search and detail lookups across ORCID, ROR, PFAS/CompTox, PubMed, RRID, NIH grants, and
DOI providers.

`POST /ext-auth/{authority}/verify` accepts `{ "iri": "..." }` and returns `status`, `code`,
`message` and the unchanged `iri`. It recognizes the authority's identifier before resolving it
through the existing registry service, and requires the returned record to identify the requested
entry. `passed` and `failed` describe completed checks; unavailable registries or unusable answers
produce `unavailable`. DataCite absence is also `unavailable`, because other DOI registration
agencies were not checked. Malformed requests return 400. These facts do not decide save policy.

The reactor contains `cedar-bridge-server-core` for DataCite model and transformation logic and
`cedar-bridge-server-application` for the deployable Dropwizard service and external-authority adapters.

## Development

Requires Java 21. From a configured CEDAR workspace, build and run the stack with `cedarcli`
(`cedarcli build java`, `cedarcli native start all`), or run this repository's tests directly with
`./mvnw verify`.

Setup, build, test, dependency, and runtime instructions are maintained in the
[CEDAR backend runbook](https://github.com/metadatacenter/cedar-development/blob/develop/ops/BACKEND-RUNBOOK.md).

## Questions

If you have questions about this repository, please subscribe to the [CEDAR Developer Support
mailing list](https://mailman.stanford.edu/mailman/listinfo/cedar-developers).
After subscribing, send messages to cedar-developers at lists.stanford.edu.
