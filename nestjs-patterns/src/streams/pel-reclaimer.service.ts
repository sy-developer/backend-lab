import { Injectable, Logger, OnApplicationBootstrap, OnModuleDestroy } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import Redis from 'ioredis';
import { SlackService } from '../common/slack.service';
import { toFields } from './base-consumer.service';
import { SmsConsumerService } from './sms-consumer.service';

/**
 * 죽은 컨슈머가 ack 하지 못한 메시지(PEL)를 가져와 다시 처리한다.
 * 계속 실패하는 메시지는 dead 스트림으로 옮겨 무한 반복을 막는다.
 */
@Injectable()
export class PelReclaimerService implements OnApplicationBootstrap, OnModuleDestroy {
  private readonly logger = new Logger(PelReclaimerService.name);
  private readonly idleMs: number;
  private readonly intervalMs: number;
  private readonly maxDeliveries: number;
  private timer?: NodeJS.Timeout;
  private running?: Promise<void>;

  constructor(
    private readonly redis: Redis,
    private readonly consumer: SmsConsumerService,
    private readonly slack: SlackService,
    config: ConfigService,
  ) {
    this.idleMs = Number(config.get('PEL_RECLAIM_IDLE_MS', 30000));
    this.intervalMs = Number(config.get('PEL_RECLAIM_INTERVAL_MS', 5000));
    this.maxDeliveries = Number(config.get('MAX_DELIVERIES', 3));
  }

  onApplicationBootstrap() {
    if (!this.consumer.enabled) return;
    this.timer = setInterval(() => {
      // 앞 회차가 아직 돌고 있으면 건너뛴다
      this.running ??= this.reclaim()
        .catch((e: Error) => this.logger.error(`회수 실패: ${e.message}`))
        .finally(() => (this.running = undefined));
    }, this.intervalMs);
  }

  async onModuleDestroy() {
    clearInterval(this.timer);
    await this.running;
  }

  private async reclaim() {
    const { streamKey, groupName, consumerName } = this.consumer;
    let cursor = '0-0';
    do {
      // 한 건씩 가져온다. 여러 건을 잡으면 뒤쪽 메시지가 기다리는 동안 다시 회수 대상이 된다
      const [next, messages] = (await this.redis.xautoclaim(
        streamKey, groupName, consumerName, this.idleMs, cursor, 'COUNT', 1,
      )) as [string, [string, string[]][]];
      cursor = next;
      for (const [id, raw] of messages) await this.retry(id, raw);
    } while (cursor !== '0-0');
  }

  private async retry(id: string, raw: string[]) {
    const { streamKey, groupName } = this.consumer;
    const pending = (await this.redis.xpending(streamKey, groupName, id, id, 1)) as [string, string, number, number][];
    const deliveries = pending[0]?.[3] ?? 0;

    // XAUTOCLAIM 도 전달 횟수를 1 올린다
    if (deliveries > this.maxDeliveries) {
      await this.redis
        .multi()
        .xadd(`${streamKey}:dead`, '*', 'originalId', id, ...raw)
        .xack(streamKey, groupName, id)
        .exec();
      await this.slack.send(`${this.maxDeliveries}번 실패해 dead 스트림으로 옮김: ${id}`);
      return;
    }

    this.logger.warn(`미처리 메시지 회수: ${id} (전달 ${deliveries}번째)`);
    try {
      await this.consumer.handle(id, toFields(raw));
    } catch (e) {
      this.logger.error(`재처리 실패: ${id} ${(e as Error).message}`);
    }
  }
}
