import { Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import Redis from 'ioredis';
import { SlackService } from '../common/slack.service';
import { BaseConsumerService, StreamFields } from './base-consumer.service';
import { FakeSmsSender } from './fake-sms-sender';

const SENT_TTL_SECONDS = 24 * 60 * 60;

@Injectable()
export class SmsConsumerService extends BaseConsumerService {
  constructor(
    redis: Redis,
    slack: SlackService,
    config: ConfigService,
    private readonly sender: FakeSmsSender,
  ) {
    super(redis, slack, config);
  }

  /**
   * 보낸 기록을 Redis 에 두어, 다른 인스턴스가 메시지를 다시 받아도 또 보내지 않는다.
   * 「발송」과 「기록」 사이에 죽으면 한 번 더 나갈 수 있다(at-least-once).
   */
  protected async processMessage(id: string, fields: StreamFields) {
    const uuid = fields.uuid || id;
    const sentKey = `sms:sent:${uuid}`;
    if (await this.redis.exists(sentKey)) {
      this.logger.warn(`이미 보낸 메시지라 건너뜀: ${uuid}`);
      return;
    }
    await this.sender.send(uuid, fields.to, fields.text);
    await this.redis.set(sentKey, '1', 'EX', SENT_TTL_SECONDS);
    this.logger.log(`발송 완료: ${uuid}`);
  }
}
