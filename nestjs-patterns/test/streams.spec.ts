import { INestApplicationContext } from '@nestjs/common';
import { NestFactory } from '@nestjs/core';
import Redis from 'ioredis';
import { StartedTestContainer } from 'testcontainers';
import { AppProcess, sleep, startRedis, waitUntil } from './support';

const STREAM = 'stream:sms';
const GROUP = 'sms-group';
const OUTBOX = 'demo:sms:outbox';

describe('Redis Streams 컨슈머', () => {
  let container: StartedTestContainer;
  let redis: Redis;
  let env: Record<string, string>;
  const apps: AppProcess[] = [];

  beforeAll(async () => {
    ({ container, redis } = await startRedis());
    env = {
      REDIS_HOST: container.getHost(),
      REDIS_PORT: String(container.getMappedPort(6379)),
      STREAM_KEY: STREAM,
      STREAM_GROUP: GROUP,
      CONSUMER_ENABLED: 'true',
      PEL_RECLAIM_IDLE_MS: '500',
      PEL_RECLAIM_INTERVAL_MS: '200',
      MAX_DELIVERIES: '3',
      SCHEDULER_MODE: 'config',
      SCHEDULER_IS_RUNNER: 'false',
      SLACK_WEBHOOK_URL: '',
    };
  });

  afterEach(async () => {
    await Promise.all(apps.splice(0).map((app) => app.crash()));
    await redis.flushall();
  });

  afterAll(async () => {
    await redis?.quit();
    await container?.stop();
  });

  async function start(overrides: Record<string, string> = {}) {
    const app = await AppProcess.start({ ...env, ...overrides });
    apps.push(app);
    return app;
  }

  const publish = (text: string, uuid: string) => redis.xadd(STREAM, '*', 'to', 'user-1', 'text', text, 'uuid', uuid);
  const outbox = async () => (await redis.lrange(OUTBOX, 0, -1)).map((row) => JSON.parse(row));
  const pendingCount = async () => ((await redis.xpending(STREAM, GROUP)) as [number])[0];

  it('처리 도중 컨슈머가 죽으면 다른 인스턴스가 그 메시지를 다시 처리한다', async () => {
    const dying = await start({ FAKE_SEND_DELAY_MS: '60000' });
    await publish('안녕하세요', 'crash-1');
    await waitUntil('죽을 컨슈머가 메시지를 받음', async () => (await pendingCount()) === 1);

    await dying.crash();
    expect(await outbox()).toEqual([]);
    expect(await pendingCount()).toBe(1);

    const survivor = await start();
    await waitUntil('살아 있는 컨슈머가 ack', async () => (await pendingCount()) === 0);

    expect(await outbox()).toEqual([{ uuid: 'crash-1', to: 'user-1', text: '안녕하세요', pid: survivor.pid }]);
  });

  it('회수를 끄면 죽은 컨슈머의 메시지는 그대로 남는다 (문제 재현)', async () => {
    const dying = await start({ FAKE_SEND_DELAY_MS: '60000' });
    await publish('안녕하세요', 'stuck-1');
    await waitUntil('죽을 컨슈머가 메시지를 받음', async () => (await pendingCount()) === 1);
    await dying.crash();

    await start({ PEL_RECLAIM_INTERVAL_MS: '3600000' });
    await publish('새 메시지', 'new-1');
    await waitUntil('새 메시지 발송', async () => (await outbox()).length === 1);
    await sleep(1500);

    expect((await outbox()).map((sent) => sent.uuid)).toEqual(['new-1']);
    expect(await pendingCount()).toBe(1);
  });

  it('발송까지 마치고 ack 직전에 죽었으면 다시 보내지 않고 ack 만 한다', async () => {
    await redis.xgroup('CREATE', STREAM, GROUP, '0', 'MKSTREAM');
    await publish('이미 보냄', 'sent-1');
    await redis.xreadgroup('GROUP', GROUP, 'dead-consumer', 'COUNT', 1, 'STREAMS', STREAM, '>');
    await redis.set('sms:sent:sent-1', '1');

    await start();
    await waitUntil('ack', async () => (await pendingCount()) === 0);

    expect(await outbox()).toEqual([]);
  });

  it('계속 실패하는 메시지는 3번 시도한 뒤 dead 스트림으로 옮긴다', async () => {
    await start();
    await publish('FAIL', 'poison-1');
    await publish('정상', 'ok-1');

    await waitUntil('dead 스트림으로 이동', async () => (await redis.xlen(`${STREAM}:dead`)) === 1);
    await waitUntil('남은 메시지 없음', async () => (await pendingCount()) === 0);

    const [[, fields]] = await redis.xrange(`${STREAM}:dead`, '-', '+');
    expect(fields).toEqual(expect.arrayContaining(['uuid', 'poison-1']));
    expect((await outbox()).map((sent) => sent.uuid)).toEqual(['ok-1']);
  });

  it('컨슈머 그룹이 생기기 전에 발행된 메시지도 처리한다', async () => {
    await publish('먼저 발행', 'early-1');
    await start();
    await waitUntil('발송', async () => (await outbox()).length === 1);
  });

  it('API로 발행하면 uuid 가 없는 메시지도 각각 보내고, 빈 값은 400으로 막는다', async () => {
    const app = await start();
    const post = (body: object) =>
      fetch(`${app.url}/streams/publish`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
      });

    expect((await post({ to: 'user-1', text: '첫째' })).status).toBe(201);
    expect((await post({ to: 'user-1', text: '둘째' })).status).toBe(201);
    expect((await post({ to: 'user-1' })).status).toBe(400);

    await waitUntil('2건 발송', async () => (await outbox()).length === 2);
  });

  describe('정상 종료', () => {
    async function startInProcess(): Promise<INestApplicationContext> {
      // 회수가 끼어들지 않게 대기 시간을 길게 둔다
      Object.assign(process.env, env, { PEL_RECLAIM_IDLE_MS: '3600000' });
      const { AppModule } = await import('../src/app.module');
      return NestFactory.createApplicationContext(AppModule, { logger: false });
    }
    const consumers = async () => (await redis.xinfo('CONSUMERS', STREAM, GROUP)) as unknown[];

    it('미처리 메시지가 있으면 컨슈머를 지우지 않아 메시지가 남는다', async () => {
      const app = await startInProcess();
      await publish('FAIL', 'keep-1');
      await waitUntil('처리 실패로 남음', async () => (await pendingCount()) === 1);
      await app.close();

      expect(await pendingCount()).toBe(1);
      expect(await consumers()).toHaveLength(1);
    });

    it('미처리 메시지가 없으면 컨슈머를 지운다', async () => {
      const app = await startInProcess();
      await publish('정상', 'done-1');
      await waitUntil('발송', async () => (await outbox()).length === 1);
      await app.close();

      expect(await consumers()).toHaveLength(0);
    });
  });
});
