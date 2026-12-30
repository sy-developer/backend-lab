import { Logger, OnApplicationBootstrap, OnModuleDestroy } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import Redis from 'ioredis';
import { hostname } from 'os';
import { setTimeout as sleep } from 'timers/promises';
import { SlackService } from '../common/slack.service';

const BLOCK_MS = 1000;
const ERROR_BACKOFF_MS = 1000;

export type StreamFields = Record<string, string>;

/**
 * Redis Streams 컨슈머의 공통 부분: 그룹 생성, 읽기, 처리한 뒤 ack, 종료.
 * 채널(SMS, 푸시 등)마다 상속해서 processMessage 만 구현한다.
 */
export abstract class BaseConsumerService implements OnApplicationBootstrap, OnModuleDestroy {
  protected readonly logger = new Logger(this.constructor.name);
  readonly streamKey: string;
  readonly groupName: string;
  readonly consumerName = `${hostname()}-${process.pid}`;
  readonly enabled: boolean;

  private subscriber?: Redis;
  private loop?: Promise<void>;
  private stopping = false;

  constructor(
    protected readonly redis: Redis,
    protected readonly slack: SlackService,
    config: ConfigService,
  ) {
    this.streamKey = config.getOrThrow('STREAM_KEY');
    this.groupName = config.getOrThrow('STREAM_GROUP');
    this.enabled = config.get('CONSUMER_ENABLED') === 'true';
  }

  protected abstract processMessage(id: string, fields: StreamFields): Promise<void>;

  async onApplicationBootstrap() {
    if (!this.enabled) return;
    await this.createGroup();
    // XREADGROUP BLOCK 이 연결을 붙잡으므로 읽기 전용 연결을 따로 쓴다
    this.subscriber = this.redis.duplicate();
    this.loop = this.listen(this.subscriber);
  }

  /** 처리 중인 메시지를 끝까지 마친 뒤 멈춘다. */
  async onModuleDestroy() {
    this.stopping = true;
    await this.loop;
    await this.subscriber?.quit();
    if (this.enabled) await this.leaveGroup();
  }

  /** 새 메시지와 회수한 메시지가 같은 길을 지난다. 처리가 실패하면 ack 하지 않는다. */
  async handle(id: string, fields: StreamFields) {
    await this.processMessage(id, fields);
    await this.redis.xack(this.streamKey, this.groupName, id);
  }

  private async createGroup() {
    try {
      // '$' 로 만들면 그룹이 생기기 전에 발행된 메시지를 영영 읽지 못한다
      await this.redis.xgroup('CREATE', this.streamKey, this.groupName, '0', 'MKSTREAM');
    } catch (e) {
      if (!(e as Error).message.includes('BUSYGROUP')) throw e;
    }
  }

  private async listen(subscriber: Redis) {
    this.logger.log(`${this.streamKey} 읽기 시작 (${this.consumerName})`);
    while (!this.stopping) {
      try {
        const res = (await subscriber.xreadgroup(
          'GROUP', this.groupName, this.consumerName,
          'COUNT', 1, 'BLOCK', BLOCK_MS,
          'STREAMS', this.streamKey, '>',
        )) as [string, [string, string[]][]][] | null;
        for (const [id, raw] of res?.[0][1] ?? []) {
          await this.handle(id, toFields(raw));
        }
      } catch (e) {
        // ack 하지 않았으므로 메시지는 PEL 에 남고 PelReclaimerService 가 다시 처리한다
        await this.reportError((e as Error).message);
        await sleep(ERROR_BACKOFF_MS);
      }
    }
  }

  private async reportError(message: string) {
    this.logger.error(message);
    await this.slack.send(`메시지 처리 실패: ${message}`);
  }

  /**
   * XGROUP DELCONSUMER 는 그 컨슈머의 미처리 메시지까지 지운다.
   * 남은 메시지가 있으면 컨슈머를 지우지 않고 다른 인스턴스가 회수하게 둔다.
   * 확인과 삭제 사이에 끼어들 수 없게 Lua 로 한 번에 한다.
   */
  private async leaveGroup() {
    await this.redis.eval(
      `if #redis.call('XPENDING', KEYS[1], ARGV[1], '-', '+', 1, ARGV[2]) == 0 then
         return redis.call('XGROUP', 'DELCONSUMER', KEYS[1], ARGV[1], ARGV[2])
       end
       return -1`,
      1, this.streamKey, this.groupName, this.consumerName,
    );
  }
}

export function toFields(raw: string[]): StreamFields {
  const fields: StreamFields = {};
  for (let i = 0; i < raw.length; i += 2) fields[raw[i]] = raw[i + 1];
  return fields;
}
