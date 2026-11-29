// The web app's only way to Answering: a path on its own origin, which the web server forwards to
// Answering's configured base URL (design D3). Later API calls go next to this one.

export const ANSWERING_HEALTH_PATH = '/answering/actuator/health';
export const HEALTH_TIMEOUT_MS = 5000;

export type AnsweringHealth =
  | { readonly kind: 'up' }
  | { readonly kind: 'not-up'; readonly status: string }
  | { readonly kind: 'unreachable' };

function statusOf(body: unknown): string | undefined {
  if (typeof body === 'object' && body !== null && 'status' in body && typeof body.status === 'string') {
    return body.status;
  }
  return undefined;
}

// Never rejects: a failed, timed-out, aborted or unreadable request is reported as unreachable.
// `signal` lets the caller abort it, for example when the page unmounts.
export async function fetchAnsweringHealth(signal?: AbortSignal): Promise<AnsweringHealth> {
  const controller = new AbortController();
  const abort = () => {
    controller.abort();
  };
  const timeout = setTimeout(abort, HEALTH_TIMEOUT_MS);
  signal?.addEventListener('abort', abort);
  if (signal?.aborted) {
    abort();
  }
  try {
    const response = await fetch(ANSWERING_HEALTH_PATH, {
      headers: { Accept: 'application/json' },
      signal: controller.signal,
    });
    const status = statusOf(await response.json());
    if (status === undefined) {
      return { kind: 'unreachable' };
    }
    return status === 'UP' ? { kind: 'up' } : { kind: 'not-up', status };
  } catch {
    return { kind: 'unreachable' };
  } finally {
    clearTimeout(timeout);
    signal?.removeEventListener('abort', abort);
  }
}
