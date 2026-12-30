import { Injectable, Logger, OnApplicationBootstrap, OnModuleDestroy } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import Redis from 'ioredis';
import { SlotLockService } from './slot-lock.service';

/**
 * 여러 인스턴스에서 같은 주기 작업이 겹쳐 도는 문제와 해결.
 *   off    : 인스턴스마다 돈다 (문제 재현)
 *   config : SCHEDULER_IS_RUNNER=true 인 인스턴스만 돈다
 *   lock   : 칸마다 락을 잡은 인스턴스만 돈다
 */
@Injectable()
export class SyncScheduler implements OnApplicationBootstrap, OnModuleDestroy {
  /** 실행 기록. 테스트에서 칸마다 몇 번 돌았는지 센다. */
  static readonly RUNS = 'demo:sync:runs';

  private readonly logger = new Logger(SyncScheduler.name);
  private readonly mode: string;
  private readonly intervalMs: number;
  private readonly isRunner: boolean;
  private timer?: NodeJS.Timeout;
  private running?: Promise<void>;
  private stopping = false;

  constructor(
    private readonly redis: Redis,
    private readonly lock: SlotLockService,
    config: ConfigService,
  ) {
    this.mode = config.get('SCHEDULER_MODE', 'lock');
    this.intervalMs = Number(config.get('SCHEDULER_INTERVAL_MS', 3000));
    this.isRunner = config.get('SCHEDULER_IS_RUNNER') === 'true';
    if (!['off', 'config', 'lock'].includes(this.mode)) {
      throw new Error(`SCHEDULER_MODE 는 off, config, lock 중 하나여야 합니다: ${this.mode}`);
    }
  }

  onApplicationBootstrap() {
    this.scheduleNext();
  }

  async onModuleDestroy() {
    this.stopping = true;
    clearTimeout(this.timer);
    await this.running;
  }

  /** 칸의 한가운데에 맞춰 돈다. setInterval 처럼 조금씩 밀려 칸을 건너뛰는 일이 없다. */
  private scheduleNext() {
    if (this.stopping) return;
    const untilNextSlot = this.intervalMs - (Date.now() % this.intervalMs);
    this.timer = setTimeout(() => {
      this.running = this.tick()
        .catch((e: Error) => this.logger.error(`동기화 실패: ${e.message}`))
        .finally(() => this.scheduleNext());
    }, untilNextSlot + this.intervalMs / 2);
  }

  private async tick() {
    if (this.mode === 'config' && !this.isRunner) return;
    if (this.mode === 'lock' && (await this.lock.acquire('lock:sync', this.intervalMs)) === null) return;
    await this.job();
  }

  private async job() {
    const slot = Math.floor(Date.now() / this.intervalMs);
    await this.redis.rpush(SyncScheduler.RUNS, JSON.stringify({ slot, pid: process.pid }));
    this.logger.log(`동기화 실행 (slot=${slot}, pid=${process.pid})`);
  }
}
