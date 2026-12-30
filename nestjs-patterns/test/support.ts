import { ChildProcess, fork } from 'child_process';
import { once } from 'events';
import Redis from 'ioredis';
import { AddressInfo, createServer } from 'net';
import { join } from 'path';
import { GenericContainer, StartedTestContainer, Wait } from 'testcontainers';
import { setTimeout as sleep } from 'timers/promises';

export { sleep };

export async function startRedis(): Promise<{ container: StartedTestContainer; redis: Redis }> {
  const container = await new GenericContainer('redis:7-alpine')
    .withExposedPorts(6379)
    .withWaitStrategy(Wait.forLogMessage(/Ready to accept connections/))
    .start();
  return { container, redis: new Redis({ host: container.getHost(), port: container.getMappedPort(6379) }) };
}

export async function waitUntil(what: string, check: () => Promise<boolean>, timeoutMs = 20000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    if (await check()) return;
    await sleep(50);
  }
  throw new Error(`시간 안에 끝나지 않음: ${what}`);
}

/** 빌드한 앱을 별도 프로세스로 띄운다. 인스턴스 여러 개와 강제 종료를 실제로 재현한다. */
export class AppProcess {
  private constructor(
    readonly process: ChildProcess,
    readonly url: string,
  ) {}

  static async start(env: Record<string, string>): Promise<AppProcess> {
    const port = await freePort();
    const child = fork(join(__dirname, '../dist/main.js'), {
      env: { ...process.env, ...env, PORT: String(port) },
      silent: true,
    });
    let output = '';
    child.stdout?.on('data', (data) => (output += data));
    child.stderr?.on('data', (data) => (output += data));

    const app = new AppProcess(child, `http://127.0.0.1:${port}`);
    await waitUntil('앱 시작', async () => {
      if (child.exitCode !== null) throw new Error(`앱이 바로 종료됨\n${output}`);
      return fetch(`${app.url}/docs`).then((res) => res.ok, () => false);
    });
    return app;
  }

  get pid() {
    return this.process.pid!;
  }

  /** 정리할 틈을 주지 않고 죽인다. */
  async crash() {
    if (this.process.exitCode !== null || this.process.signalCode !== null) return;
    const exited = once(this.process, 'exit');
    this.process.kill('SIGKILL');
    await exited;
  }
}

async function freePort(): Promise<number> {
  const server = createServer().listen(0, '127.0.0.1');
  await once(server, 'listening');
  const { port } = server.address() as AddressInfo;
  server.close();
  await once(server, 'close');
  return port;
}
