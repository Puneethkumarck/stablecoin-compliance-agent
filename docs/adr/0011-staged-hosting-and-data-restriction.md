# Stage 1 runs locally on the Anthropic API with public data only; stage 2 moves the model into the company cloud account

Stage 1 runs on a local machine (Docker Compose) and calls Claude through the Anthropic API directly. Because of that, it may process only public legal texts and Test-set Questions: no real internal Questions and no company documents. Stage 2 runs in the company cloud account and reaches Claude through Bedrock (the owner chose AWS on 2026-11-28; the region is decided at stage 2), which keeps real Questions inside the company's own cloud boundary. The model, storage, authentication and Archive each sit behind an interface, so the move is configuration plus deployment, not a rewrite.

## Consequences

The data restriction is a rule of how the system is operated, not something the code enforces. It must not be relaxed by simply pointing stage 1 at real Questions.
