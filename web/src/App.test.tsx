import { act, cleanup, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { HEALTH_TIMEOUT_MS } from './answeringHealth';

const fetchMock = vi.fn<typeof fetch>();

function healthResponse(status: string, httpStatus = 200): Response {
  return new Response(JSON.stringify({ status }), {
    status: httpStatus,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('App', () => {
  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    cleanup();
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('should wait five seconds before giving up', () => {
    expect(HEALTH_TIMEOUT_MS).toBe(5000);
  });

  it('should request health through the forwarding path on its own origin', async () => {
    fetchMock.mockResolvedValue(healthResponse('UP'));

    render(<App />);
    await screen.findByText('Answering is reachable.');

    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[0]?.[0]).toBe('/answering/actuator/health');
  });

  it('should show checking while the request is in flight', () => {
    fetchMock.mockReturnValue(new Promise<Response>(() => undefined));

    render(<App />);

    expect(screen.getByRole('status').textContent).toBe('Checking Answering…');
  });

  it('should show reachable when Answering reports UP', async () => {
    fetchMock.mockResolvedValue(healthResponse('UP'));

    render(<App />);

    expect((await screen.findByText('Answering is reachable.')).getAttribute('role')).toBe('status');
  });

  it('should name the status when Answering answers but is not up', async () => {
    fetchMock.mockResolvedValue(healthResponse('DOWN', 503));

    render(<App />);

    await screen.findByText('Answering answered but is not up: DOWN.');

    expect(screen.getByRole('status').textContent).toBe('Answering answered but is not up: DOWN.');
  });

  it('should show not reachable when the request fails', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

    render(<App />);
    await screen.findByText('Answering is not reachable.');

    expect(screen.getByRole('status').textContent).toBe('Answering is not reachable.');
  });

  it('should show not reachable when the response is not a health status', async () => {
    fetchMock.mockResolvedValue(new Response('<html>502 Bad Gateway</html>', { status: 502 }));

    render(<App />);
    await screen.findByText('Answering is not reachable.');

    expect(screen.getByRole('status').textContent).toBe('Answering is not reachable.');
  });

  it('should show not reachable when the JSON body has no health status', async () => {
    fetchMock.mockResolvedValue(
      new Response(JSON.stringify({ status: 404, error: 'Not Found' }), {
        status: 404,
        headers: { 'Content-Type': 'application/json' },
      }),
    );

    render(<App />);
    await screen.findByText('Answering is not reachable.');

    expect(screen.getByRole('status').textContent).toBe('Answering is not reachable.');
  });

  it('should abort the request when the page unmounts', () => {
    let signal: AbortSignal | undefined;
    fetchMock.mockImplementation((_input, init) => {
      signal = init?.signal ?? undefined;
      return new Promise<Response>(() => undefined);
    });

    const { unmount } = render(<App />);
    expect(signal?.aborted).toBe(false);
    unmount();

    expect(signal?.aborted).toBe(true);
  });

  it('should show not reachable when the request times out', async () => {
    vi.useFakeTimers();
    fetchMock.mockImplementation(
      (_input, init) =>
        new Promise<Response>((_resolve, reject) => {
          init?.signal?.addEventListener('abort', () => {
            reject(new DOMException('The operation was aborted.', 'AbortError'));
          });
        }),
    );

    render(<App />);
    expect(screen.getByRole('status').textContent).toBe('Checking Answering…');

    await act(async () => {
      await vi.advanceTimersByTimeAsync(HEALTH_TIMEOUT_MS - 1);
    });
    expect(screen.getByRole('status').textContent).toBe('Checking Answering…');

    await act(async () => {
      await vi.advanceTimersByTimeAsync(1);
    });

    expect(screen.getByRole('status').textContent).toBe('Answering is not reachable.');
  });
});
