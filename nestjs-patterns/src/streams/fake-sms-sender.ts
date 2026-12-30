import { Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import Redis from 'ioredis';
import { setTimeout as sleep } from 'timers/promises';

/** 진짜 문자 대신 Redis 목록에 남긴다. 어느 프로세스가 몇 번 보냈는지 테스트에서 확인한다. */
@Injectable()
export class FakeSmsSender {
  static readonly OUTBOX = 'demo:sms:outbox';

  constructor(
    private readonly redis: Redis,
    private readonly config: ConfigService,
  ) {}

  async send(uuid: string, to: string, text: string) {
    await sleep(Number(this.config.get('FAKE_SEND_DELAY_MS', 0)));
    if (text === 'FAIL') throw new Error('가짜 발송 실패');
    await this.redis.rpush(FakeSmsSender.OUTBOX, JSON.stringify({ uuid, to, text, pid: process.pid }));
  }
}
