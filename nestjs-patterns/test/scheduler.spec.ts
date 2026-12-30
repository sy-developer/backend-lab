import Redis from 'ioredis';
import { StartedTestContainer } from 'testcontainers';
import { SlotLockService } from '../src/scheduler/slot-lock.service';
import { AppProcess, sleep, startRedis } from './support';

const RUNS = 'demo:sync:runs';
const INTERVAL_MS = 1000;

type Run = { slot: number; pid: number };

describe('인스턴스 2개의 스케줄러', () => {
  let container: StartedTestContainer;
  let redis: Redis;
  let apps: AppProcess[] = [];

  beforeAll(async () => {
    ({ container, redis } = await startRedis());
  });

  afterEach(async () => {
    await Promise.all(apps.map((app) => app.crash()));
    apps = [];
    await redis.flushall();
  });

  afterAll(async () => {
    await redis?.quit();
    await container?.stop();
  });

  async function startTwo(mode: string) {
    const start = (isRunner: boolean) =>
      AppProcess.start({
        REDIS_HOST: container.getHost(),
        REDIS_PORT: String(container.getMappedPort(6379)),
        STREAM_KEY: 'stream:sms',
        STREAM_GROUP: 'sms-group',
        CONSUMER_ENABLED: 'false',
        SCHEDULER_MODE: mode,
        SCHEDULER_IS_RUNNER: String(isRunner),
        SCHEDULER_INTERVAL_MS: String(INTERVAL_MS),
      });
    apps = await Promise.all([start(true), start(false)]);
  }

  /** 6초 동안 지켜보고, 잘렸을 수 있는 첫 칸과 마지막 칸을 뺀 실행 기록을 칸별로 묶는다. */
  async function observe(): Promise<Run[][]> {
    await redis.del(RUNS);
    await sleep(6 * INTERVAL_MS);
    const runs: Run[] = (await redis.lrange(RUNS, 0, -1)).map((row) => JSON.parse(row));
    const slots = [...new Set(runs.map((run) => run.slot))].sort((a, b) => a - b).slice(1, -1);
    expect(slots.length).toBeGreaterThanOrEqual(3);
    // 건너뛴 칸이 없어야 한다
    expect(slots.at(-1)! - slots[0]).toBe(slots.length - 1);
    return slots.map((slot) => runs.filter((run) => run.slot === slot));
  }

  it('off: 칸마다 두 번 돈다 (문제 재현)', async () => {
    await startTwo('off');
    for (const runs of await observe()) {
      expect(runs.map((run) => run.pid).sort()).toEqual(apps.map((app) => app.pid).sort());
    }
  });

  it('config: 지정한 인스턴스만 돈다', async () => {
    await startTwo('config');
    for (const runs of await observe()) {
      expect(runs.map((run) => run.pid)).toEqual([apps[0].pid]);
    }
  });

  it('lock: 칸마다 한 번만 돌고, 한 대가 죽어도 이어서 돈다', async () => {
    await startTwo('lock');
    for (const runs of await observe()) expect(runs).toHaveLength(1);

    await apps[0].crash();
    for (const runs of await observe()) expect(runs.map((run) => run.pid)).toEqual([apps[1].pid]);
  });

  it('락: 어느 시점에 시도해도 칸마다 한 번만 잡힌다', async () => {
    const lock = new SlotLockService(redis);
    const acquired: number[] = [];
    const until = Date.now() + 3500;
    while (Date.now() < until) {
      const slots = await Promise.all(Array.from({ length: 10 }, () => lock.acquire('lock:test', INTERVAL_MS)));
      acquired.push(...slots.filter((slot) => slot !== null));
      await sleep(20);
    }
    expect(acquired.length).toBeGreaterThanOrEqual(4);
    expect(new Set(acquired).size).toBe(acquired.length);
  });
});
