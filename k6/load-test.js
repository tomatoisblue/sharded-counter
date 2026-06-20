import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const POST_ID = __ENV.POST_ID || '1';
const HOLD_MS = __ENV.HOLD_MS || '20';
const ITERATIONS = parseInt(__ENV.ITERATIONS) || 10000;
const VUS = Math.min(200, ITERATIONS);

export const options = {
  scenarios: {
    likes: {
      executor: 'shared-iterations',
      vus: VUS,
      iterations: ITERATIONS,
      maxDuration: '2m',
    },
  },
};

export default function () {
  const userId = exec.scenario.iterationInTest + 1;

  const res = http.post(
    `${BASE_URL}/api/posts/${POST_ID}/like?userId=${userId}&holdMs=${HOLD_MS}`,
    null,
    { timeout: '3s' }
  );

  check(res, {
    'status is 200': (r) => r.status === 200,
  });
}
