#!/usr/bin/env python3
"""Seed real Agent Cards into the two demo registries via the Apicurio Registry v3 REST API.

Each card is registered as an AGENT_CARD artifact with an `apicurio.agent.visibility` label, exactly
as a real deployment would. The registry then serves the public ones from /.well-known/agents/public,
which is the surface the federation coordinator queries under the default (public-only) trust model.
"""
import json
import urllib.request
import urllib.error

EU = "http://localhost:8091"
APAC = "http://localhost:8092"


def card(name, desc, iface, skill, streaming):
    return {
        "name": name, "description": desc, "version": "1.0.0", "protocolVersion": "1.0",
        "url": iface,
        "supportedInterfaces": [{"url": iface, "protocolBinding": "http+json", "protocolVersion": "1.0"}],
        "capabilities": {"streaming": streaming, "pushNotifications": False},
        "defaultInputModes": ["text/plain"], "defaultOutputModes": ["text/plain"],
        "skills": [{"id": skill, "name": skill.title(), "description": desc, "tags": [skill]}],
    }


def seed(base, artifact_id, name, desc, iface, skill, streaming, visibility):
    content = json.dumps(card(name, desc, iface, skill, streaming))
    body = {
        "artifactId": artifact_id, "artifactType": "AGENT_CARD", "name": name, "description": desc,
        "labels": {"apicurio.agent.visibility": visibility},
        "firstVersion": {
            "version": "1.0.0",
            "labels": {"apicurio.agent.visibility": visibility},
            "content": {"content": content, "contentType": "application/json"},
        },
    }
    url = base + "/apis/registry/v3/groups/agents/artifacts?ifExists=FIND_OR_CREATE_VERSION"
    req = urllib.request.Request(url, data=json.dumps(body).encode(),
                                 headers={"Content-Type": "application/json"}, method="POST")
    try:
        with urllib.request.urlopen(req) as r:
            print(f"  {base}  {artifact_id:16s} ({visibility}) -> HTTP {r.status}")
    except urllib.error.HTTPError as e:
        print(f"  {base}  {artifact_id} FAILED HTTP {e.code}: {e.read().decode()[:300]}")


# Registry EU: one public translation agent, one PRIVATE agent (must never federate), and a
# public agent with a different skill (must be filtered out of a translate search).
seed(EU, "translate-eu", "Translation Agent EU", "Translates between EU languages",
     "https://agents.eu.example/translate", "translate", True, "public")
seed(EU, "secret-eu", "Confidential Billing EU", "Internal billing translation, restricted",
     "https://agents.eu.example/secret", "translate", False, "private")
seed(EU, "summarize-eu", "Summarizer EU", "Summarizes documents",
     "https://agents.eu.example/summarize", "summarize", False, "public")

# Registry APAC: a public translation agent (different instance) and an unrelated public agent.
seed(APAC, "translate-apac", "Translation Agent APAC", "Translates between APAC languages",
     "https://agents.apac.example/translate", "translate", False, "public")
seed(APAC, "billing-apac", "Billing Agent APAC", "Handles billing queries",
     "https://agents.apac.example/billing", "billing", False, "public")

print("Seed complete.")
