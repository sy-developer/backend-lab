import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:18080';
const VUS = Number(__ENV.VUS || 3);
const SECONDS = Number(__ENV.SECONDS_PER_STRATEGY || 20);
const GAP = 10; // 앞 방식의 남은 요청이 다음 측정에 섞이지 않게 둔다

const STRATEGIES = ['n-plus-one', 'single-query', 'materialized'];

const scenarios = {};
const thresholds = { checks: ['rate==1'] };
STRATEGIES.forEach((strategy, i) => {
  scenarios[strategy] = {
    executor: 'constant-vus',
    exec: 'load',
    vus: VUS,
    duration: `${SECONDS}s`,
    startTime: `${i * (SECONDS + GAP)}s`,
    gracefulStop: `${GAP}s`,
    env: { STRATEGY: strategy },
  };
  // 임계값을 걸어야 방식별 값이 요약에 따로 나온다
  thresholds[`http_req_duration{scenario:${strategy}}`] = ['max>=0'];
  thresholds[`http_reqs{scenario:${strategy}}`] = ['count>=0'];
});

export const options = {
  scenarios,
  thresholds,
  summaryTrendStats: ['avg', 'med', 'p(95)', 'max'],
};

function url(strategy, month) {
  const mm = String(month).padStart(2, '0');
  const lastDay = new Date(Date.UTC(2026, month, 0)).getUTCDate();
  return `${BASE_URL}/api/attendee-conflicts/${strategy}?from=2026-${mm}-01&to=2026-${mm}-${lastDay}`;
}

// 측정 전에 방식마다 한 번씩 불러 JVM과 DB 캐시를 데운다
export function setup() {
  STRATEGIES.forEach((strategy) => http.get(url(strategy, 1)));
}

// 세 방식 모두 1~12월을 같은 순서로 돌며 조회한다
export function load() {
  const month = ((__VU + __ITER) % 12) + 1;
  const res = http.get(url(__ENV.STRATEGY, month));
  check(res, { '200이고 결과가 있다': (r) => r.status === 200 && r.json().length > 0 });
}

export function handleSummary(data) {
  const ms = (v) => `${v.toFixed(0)}ms`;
  const lines = [
    `VU ${VUS}, 방식마다 ${SECONDS}초, 요청 1건 = 한 달 조회`,
    '| 방식 | 요청 수 | 평균 | p95 | 최대 | 처리량 |',
    '|---|---|---|---|---|---|',
  ];
  STRATEGIES.forEach((s) => {
    const d = data.metrics[`http_req_duration{scenario:${s}}`].values;
    const n = data.metrics[`http_reqs{scenario:${s}}`].values.count;
    // 처리량 = VU / 평균 응답 시간. 측정 시간이 지나 끝난 요청이 섞여도 부풀지 않는다
    lines.push(`| ${s} | ${n} | ${ms(d.avg)} | ${ms(d['p(95)'])} | ${ms(d.max)} | ${((VUS * 1000) / d.avg).toFixed(2)}건/초 |`);
  });
  lines.push(`검사 통과 ${data.metrics.checks.values.passes}건, 실패 ${data.metrics.checks.values.fails}건`);
  return { stdout: `\n${lines.join('\n')}\n` };
}
