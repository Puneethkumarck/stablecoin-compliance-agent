# Embeddings come from a self-hosted open-weights model, the same in every stage

Passages and Questions are embedded by an open-weights model that we host ourselves, as a container next to the deployables, behind an `EmbeddingPort`. The same model runs in stage 1 (Docker Compose) and stage 2 (the operator's cloud account). Anthropic offers no embedding model, so this is a second model supplier whatever we choose. Questions are real internal data in stage 2, and [0011](0011-staged-hosting-and-data-restriction.md) keeps them inside the company's cloud boundary. A self-hosted model sends nothing out in any stage and has no per-call cost.

## Considered Options

- **A hosted embedding API (Voyage, or the cloud provider's own):** rejected. It might score better on legal text, but the supplier would differ between stages, so moving to stage 2 would force a full re-embed and re-evaluation, and stage 1 would send text to a second outside supplier.

## Consequences

The specific model is chosen by `evaluationTest` retrieval scores over a few candidates and pinned as `(model, version)`. That pair is part of the embedding cache key, so changing the model means a full rebuild into a new Generation ([0020](0020-version-identity-is-normalised-text-fingerprint.md)) and a fresh evaluation run. The ingester embeds Passages and ships the vectors in each Version bundle; Answering embeds Questions and refuses a bundle whose model differs from its own. The embedding container has to be deployed and monitored alongside both deployables.
