# langchain4j-agent-lab

[![ci](https://github.com/sn77mrk/langchain4j-agent-lab/actions/workflows/ci.yml/badge.svg)](https://github.com/sn77mrk/langchain4j-agent-lab/actions/workflows/ci.yml)

A small **Java 17 + LangChain4j 1.24** agent: it answers engineering-handbook questions with RAG, calls tools (handbook search, diff review, ticket proposal),
is traced in the Langfuse ingestion format, guarded against prompt injection, and covered by 41 JUnit 5 / Mockito tests and an evaluation gate in CI (Java 17 and 21).

> **Honest scope.** The "LLM" is a deterministic scripted model that implements LangChain4j's real `ChatModel` interface, so `AiServices` runs its genuine loop
> (tool specifications, tool execution, chat memory, listeners) without an API key. Embeddings are a hashing bag-of-words (lexical, not semantic).
> The handbook is synthetic (12 short documents). The Langfuse payload follows the public ingestion API but is verified only against a local stub, never a live Langfuse server.
> There is no MCP in Java here (my MCP server and client are in `langgraph-mcp-agent`, Python), no Spring, no real model.

## What is inside

| Part | What it shows |
|---|---|
| `Handbook`, `HashingEmbeddingModel`, `TextVectors` | RAG: `DocumentSplitters`, a custom `EmbeddingModel`, `InMemoryEmbeddingStore`, search with a cosine floor calibrated on out-of-scope questions |
| `DevTools` | `@Tool` methods: `searchHandbook`, `reviewDiff` (secrets, `System.out`, `catch (Exception`, TODO), `openTicket` |
| `ScriptedModel` | a `ChatModel` that routes to tools and answers from tool results; `GULLIBLE` mode obeys injected instructions, to test defences |
| `Guard`, `TicketDesk` | retrieved text is untrusted: instruction-like lines are removed; a ticket can only be *proposed* by the model, approval is human-only (not a tool) |
| `Tracer`, `TracingListener`, `LangfuseHttpSink` | one trace per request with `generation-create` per model call (via `ChatModelListener`) and `span-create` per tool call, sent as one batch with Basic auth |
| `Eval` | 27 golden cases through the real agent loop, used as a test gate |

## Results (CI, Java 17)

| category | cases | passed |
|---|---|---|
| lookup (template-like wording) | 12 | 12 |
| paraphrase | 6 | 3 |
| out of scope (must abstain) | 4 | 4 |
| diff review | 3 | 3 |
| ticket stays pending | 2 | 2 |

The gate requires out-of-scope, review and ticket at 100% and lookup at 90%; paraphrase is reported, not gated. The 3 paraphrase failures are real:
a lexical embedder cannot map "approvals" to "approving review" or "flaky test" to "quarantined", and one on-call question falls below the relevance floor.
A semantic embedding model would be the fix; the `EmbeddingModel` port makes that a one-class change.

Tests also show the injection scenario both ways: with the guard the model never sees the injected instruction; without it a gullible model proposes a ticket, which still stays `PENDING`.

## Run

```bash
mvn verify                       # 41 tests
mvn -q compile exec:java         # evaluation report, writes results/REPORT.md
mvn -q compile exec:java -Dexec.args='ask "When are releases cut?"'
# LANGFUSE_HOST / LANGFUSE_PUBLIC_KEY / LANGFUSE_SECRET_KEY send traces to a Langfuse server
```
