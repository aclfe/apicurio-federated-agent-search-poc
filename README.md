# Apicurio Registry: Federated AI Agent Search (Feasibility POC)

<div align="center">

[![Java 17](https://img.shields.io/badge/Java-17-orange?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Quarkus 3.33](https://img.shields.io/badge/Quarkus-3.33-4695EB?style=flat-square&logo=quarkus&logoColor=white)](https://quarkus.io/)
[![A2A 1.0](https://img.shields.io/badge/A2A-1.0-346EEB?style=flat-square)](https://a2a-protocol.org/)
[![Tests](https://img.shields.io/badge/tests-34%20passing-3fb950?style=flat-square)](#what-the-tests-prove)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue?style=flat-square)](https://www.apache.org/licenses/LICENSE-2.0)
[![Status](https://img.shields.io/badge/status-feasibility%20POC-d29922?style=flat-square)](#status)

**One A2A agent search, fanned out across registry instances.**
A runnable proof of concept for [Apicurio Registry issue #8424](https://github.com/Apicurio/apicurio-registry/issues/8424).

</div>

---

## Demo

<div align="center">

![Animated terminal: one federated search discovers agents across two real Apicurio Registry instances](assets/demo.svg)

</div>

The animation above is a **real run against the real product, not a mockup**.
[`demo/run-live-demo.sh`](demo/run-live-demo.sh) starts two actual Apicurio Registry instances
(`quay.io/apicurio/apicurio-registry:latest-snapshot`, in-memory H2, A2A enabled), seeds Agent Cards
into each, then runs one `POST /apis/registry/v3/search/federated` on the coordinator. It discovers
the translation agent living on `registry-eu` **and** the one living on `registry-apac`, merges them,
and marks both `DEGRADED`, because a real H2-backed registry cannot apply the structured skill filter
server-side (exactly the #8058 / #8538 gap), so the coordinator post-filters locally. A private EU
agent and the off-skill agents are excluded, and a down registry is reported `UNREACHABLE` without
failing the request. Every value shown is captured from one execution against the product image;
`mvn test` reproduces the `34 passing` count.

## Status

This is a **feasibility POC, not a finished feature.** It implements a vertical slice end to end to
de-risk the design and settle the open questions the maintainer thread on #8424 raised. It is
intentionally scoped (see [Out of scope](#out-of-scope)); it is not a drop-in implementation of the
mentorship project.

The POC is deliberately **faithful to Apicurio's actual internals** rather than a generic search
aggregator. Every mirrored class cites the real file it stands in for, so the design can be validated
against the codebase and not against an abstraction of it.

## Architecture

<div align="center">

![Architecture: coordinator queries local search and peers in parallel, negotiates capability, merges and de-duplicates](assets/architecture.svg)

</div>

Peers are managed via [`PeersResource`](src/main/java/io/apicurio/registry/federation/poc/rest/PeersResource.java)
(`/apis/registry/v3/admin/peers`) and persisted in PostgreSQL
([`db/peers.ddl`](src/main/resources/db/peers.ddl)). The fan-out is coordinated by
[`FederatedSearchService`](src/main/java/io/apicurio/registry/federation/poc/fanout/FederatedSearchService.java).

## The design forks this POC settles

The maintainer breakdown of #8424 and the discussion beneath it surfaced three design forks that
could not be resolved from the code alone. Each maps to a component here.

### 1. Reconciling structured search across heterogeneous peers

The agent filters (`skill`, `capability`, `inputMode`, `outputMode`) become
`SearchFilter.ofStructure("agent_card:skill:...")` entries in
[`WellKnownResourceImpl`](https://github.com/Apicurio/apicurio-registry/blob/main/app/src/main/java/io/apicurio/registry/rest/wellknown/WellKnownResourceImpl.java).
Those are serviced only by the Elasticsearch index (#7481); a SQL-backed `SqlSearchRepository` does
not honour them yet (#8058 / #8538), and peers may run different registry versions. A fan-out that
assumed every peer could filter server-side would silently drop matches.

**Resolution: capability negotiation with graceful degradation.** The coordinator discovers each
peer's capability the A2A-native way, by reading the agent-search extension on the peer's Agent Card
([`PeerHealthProbe`](src/main/java/io/apicurio/registry/federation/poc/fanout/PeerHealthProbe.java)),
and either delegates the structured search server-side or fetches the peer's public list and applies
the same filters locally
([`LocalPostFilter`](src/main/java/io/apicurio/registry/federation/poc/fanout/LocalPostFilter.java)).
The final result set is identical; only where the filtering happens differs. Locally-filtered sources
are marked `DEGRADED` so the caller knows.

### 2. Fan-out client and partial-result semantics

The registry already has an outbound HTTP path,
[`HttpClientService`](https://github.com/Apicurio/apicurio-registry/blob/main/app/src/main/java/io/apicurio/registry/http/HttpClientService.java)
(Vert.x `WebClient` with `@Retry` + `@ExponentialBackoff` + `@Timeout`), but it is **blocking** and
its fault tolerance is method-scoped. Querying N peers needs non-blocking fan-out, a per-peer timeout,
per-peer isolation, and partial results.

**Resolution.** [`PeerSearchClient`](src/main/java/io/apicurio/registry/federation/poc/fanout/PeerSearchClient.java)
reuses the same Vert.x `WebClient` but is non-blocking (no `.get()` on the caller), sets
`followRedirects(false)`, and applies a per-peer transport timeout; the coordinator composes all peer
calls under one global deadline and returns whatever answered. Every peer call resolves to a
`PeerQueryResult` (never throws), so partial results are first-class. Failures are isolated by a
breaker keyed by peer id
([`PeerCircuitBreaker`](src/main/java/io/apicurio/registry/federation/poc/fanout/PeerCircuitBreaker.java)):
MicroProfile's `@CircuitBreaker` is method-scoped and cannot trip per peer, so the design needs a
keyed guard (the POC uses a minimal one and documents that production should build per-peer guards via
SmallRye's programmatic `FaultTolerance` API rather than hand-rolling). Each source reports its own
status, so "peer unreachable" is distinct from "no matches":

| Outcome | Meaning |
|---|---|
| `OK` | source answered; filtering happened at the source |
| `DEGRADED` | source answered its public list; filters applied locally afterwards |
| `TIMEOUT` | source did not answer before the deadline |
| `UNREACHABLE` | connection refused / DNS / TLS failure |
| `CIRCUIT_OPEN` | source skipped because its breaker is open |
| `ERROR` | non-2xx status or unparseable body |

### 3. Entitlement across a trust boundary

`filterDtosByVisibility` in `WellKnownResourceImpl` evaluates the caller's identity and group access
against the **local** RBAC. A peer cannot make that evaluation: the caller's group claims come from
the calling instance's IdP, not the peer's.

**Resolution: a trust model, defaulting to public-only.**
[`FederationVisibilityPolicy`](src/main/java/io/apicurio/registry/federation/poc/entitlement/FederationVisibilityPolicy.java)
defaults to `PUBLIC_ONLY`: the coordinator only ever touches a peer's public surface
(`/.well-known/agents/public`), so entitled and private agents can never cross the boundary with zero
shared trust. `TOKEN_PASSTHROUGH` forwards the caller's token so a peer that shares an IdP can
evaluate entitlements itself and return more. This makes the public surface the de-facto federation
surface, exactly as the thread anticipated.

### Two smaller questions the thread also raised

- **De-duplication** (same agent on multiple peers, which copy wins?):
  [`ResultMerger`](src/main/java/io/apicurio/registry/federation/poc/fanout/ResultMerger.java) keys on
  the agent's canonical A2A interface URL and resolves collisions by a configurable strategy
  (`local-first` default, `peer-priority`, `most-recent`).
- **A2A-native discovery** (rather than a bespoke side-channel): the registry already publishes itself
  as an agent via `RegistryAgentCardBuilder`, so peer capability is discovered by reading an extension
  on the peer's Agent Card, in the spirit of the community discovery proposal (a2aproject/A2A#741) the
  registry docs reference.
- **Credential handling**: peer config is replicated through every storage backend, so an inline
  credential column would leak into the KafkaSQL journal topic and the gitops backing repo. The peer
  row stores only a `credentialSecretRef`
  ([`PeerCredentialResolver`](src/main/java/io/apicurio/registry/federation/poc/credential/PeerCredentialResolver.java)),
  resolved at call time, matching the operator's existing `*SecretRef` pattern (#8578).

## Mapping to the #8424 subtasks

| Subtask | POC component |
|---|---|
| [#8573](https://github.com/Apicurio/apicurio-registry/issues/8573) storage for peer config | `peer/PeerRegistry`, `peer/PeerRegistryStore`, `db/peers.ddl`, `credential/PeerCredentialResolver` |
| [#8574](https://github.com/Apicurio/apicurio-registry/issues/8574) peer management API | `rest/PeersResource`, `rest/PeerUrlValidator` and DTOs |
| [#8575](https://github.com/Apicurio/apicurio-registry/issues/8575) federated search fan-out | `fanout/FederatedSearchService`, `PeerSearchClient`, `ResultMerger`, `CapabilityNegotiator`, `PeerCircuitBreaker` |
| [#8576](https://github.com/Apicurio/apicurio-registry/issues/8576) Remote Registries UI | out of scope (Java slice); the API shape it binds to is here |
| [#8577](https://github.com/Apicurio/apicurio-registry/issues/8577) SDK regeneration | out of scope (generated) |
| [#8578](https://github.com/Apicurio/apicurio-registry/issues/8578) operator PeerRegistry CRD | credential-by-reference (`secretRef`) modelled; CRD/controller out of scope |
| [#8579](https://github.com/Apicurio/apicurio-registry/issues/8579) multi-instance tests | `e2e/FederatedSearchEndToEndTest` (mock peers stand in for instances) |

## API

```
POST /apis/registry/v3/admin/peers          # register a peer (admin)
GET  /apis/registry/v3/admin/peers          # list peers
PUT  /apis/registry/v3/admin/peers/{id}     # update / enable / disable
DELETE /apis/registry/v3/admin/peers/{id}   # remove
POST /apis/registry/v3/search/federated     # fan-out search (body = AgentSearchRequest)
```

The federated request body is the same `AgentSearchRequest` the local
`POST /.well-known/agents/search` accepts. The response extends the registry's `AgentSearchResults`
(`count` + `agents`) with a `peers` block carrying each source's status.

## Running

**Prerequisites:** JDK 17+, Maven, Docker.

### Live demo over real registries (recommended)

```bash
demo/run-live-demo.sh          # start 2 real registries, seed agents, run the coordinator, one federated search
demo/run-live-demo.sh --keep   # same, but leave everything running (EU :8091, APAC :8092, coordinator :8080)
```

This pulls `quay.io/apicurio/apicurio-registry:latest-snapshot` and points the coordinator at the
product's real `/.well-known/agents` endpoints, so the fan-out is exercised against real instances,
not stand-ins. The script prints the merged result with per-source status (the run captured in the
[demo](#demo)).

### Tests

```bash
# Fast unit tests only (no Docker): merge/dedup, local post-filter, visibility policy,
# capability parsing, URL validation
mvn test -Dtest='ResultMergerDedupTest,LocalPostFilterTest,FederationVisibilityPolicyTest,PeerHealthProbeParseTest,PeerUrlValidatorTest'

# Full suite including the multi-peer end-to-end tests (auto-starts PostgreSQL via Dev Services)
mvn test
```

The end-to-end tests use **in-process mock peers** ([`MockPeerServer`](src/main/java/io/apicurio/registry/federation/poc/demo/MockPeerServer.java))
rather than real registries, because a test needs to reproduce a slow peer, a failing peer, and a
private-visibility peer *deterministically*, which real instances will not do on demand. The mock
peers serve the same A2A wire contract, so the fan-out code under test is identical to the live path
above.

## What the tests prove

**`FederatedSearchEndToEndTest`** (Dev Services PostgreSQL, in-process mock peers serving the real A2A
endpoints):

- **Partial results, bounded:** local + a healthy peer + a slow peer + a down peer, one request
  returns `OK` / `DEGRADED` / `TIMEOUT` / `UNREACHABLE` and completes well before the slow peer would,
  proving the deadline actually bounds the call.
- **De-duplication:** the same agent held locally and on a peer collapses to one row, and the local
  copy wins under `local-first`.
- **Trust boundary:** under the default trust model a peer's private agent never appears in the
  merged results.
- **Capability degradation:** even a structured-capable peer is queried on its public surface and
  post-filtered locally under public-only (exactly one request, to `/agents/public`), and the correct
  subset comes back marked `DEGRADED`.
- **Circuit breaking:** a peer returning 500 trips its breaker after the failure threshold; the next
  request reports `CIRCUIT_OPEN` and does not reach the peer, while a healthy peer is unaffected.
- **Peer CRUD + validation:** registration rejects a URL with embedded credentials (400), round-trips
  the credential reference (never a secret), and 404s after delete.

**`FederatedSearchTokenPassthroughTest`**: with token passthrough, a structured-capable peer answers
server-side and may surface entitled/private agents the forwarded token authorizes, while a
public-only peer still degrades to public + local filtering.

Plus focused unit tests for the merge/dedup strategies, local post-filter, the visibility policy
across every trust-by-capability combination, Agent Card capability parsing, and URL validation.

## Out of scope

The Remote Registries UI (#8576) and SDK regeneration (#8577); the operator CRD and controller (#8578,
though credential-by-reference is modelled); the non-SQL storage variants of the peer store (the
canonical SQL variant is implemented, and the cross-variant requirement is noted); real OIDC wiring
(the REST resources document the `@Authorized` levels the real integration would use); and full A2A
Agent Card fidelity (only the fields the search surfaces carry are mirrored).

---

*Prepared as a proposal artifact for the CNCF LFX Mentorship (Apicurio Registry, 2026 Term 3).*
