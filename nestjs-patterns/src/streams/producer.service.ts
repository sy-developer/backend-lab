import { Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import Redis from 'ioredis';
import { PublishMessageDto } from './publish-message.dto';

@Injectable()
export class ProducerService {
  constructor(
    private readonly redis: Redis,
    private readonly config: ConfigService,
  ) {}

  async publish(message: PublishMessageDto) {
    const fields = Object.entries(message).filter(([, value]) => value !== undefined).flat();
    // 스트림이 끝없이 커지지 않게 길이를 제한한다
    return this.redis.xadd(this.config.getOrThrow('STREAM_KEY'), 'MAXLEN', '~', 10000, '*', ...fields);
  }
}
