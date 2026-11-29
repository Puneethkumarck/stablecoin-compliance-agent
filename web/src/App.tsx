import { useEffect, useState } from 'react';
import { type AnsweringHealth, fetchAnsweringHealth } from './answeringHealth';

type Check = AnsweringHealth | { readonly kind: 'checking' };

function describe(check: Check): string {
  switch (check.kind) {
    case 'checking':
      return 'Checking Answering…';
    case 'up':
      return 'Answering is reachable.';
    case 'not-up':
      return `Answering answered but is not up: ${check.status}.`;
    case 'unreachable':
      return 'Answering is not reachable.';
  }
}

export function App() {
  const [check, setCheck] = useState<Check>({ kind: 'checking' });

  useEffect(() => {
    const controller = new AbortController();
    void fetchAnsweringHealth(controller.signal).then((health) => {
      if (!controller.signal.aborted) {
        setCheck(health);
      }
    });
    return () => {
      controller.abort();
    };
  }, []);

  return (
    <main>
      <h1>Stablecoin Regulation Compliance Agent</h1>
      <p role="status">{describe(check)}</p>
    </main>
  );
}
