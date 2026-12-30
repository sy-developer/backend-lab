import { Provider } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import Redis from 'ioredis';

/** 앱 전역에서 공유하는 ioredis 인스턴스 (DI 토큰: Redis) */
export const RedisProvider: Provider = {
  provide: Redis,
  inject: [ConfigService],
  useFactory: (config: ConfigService) =>
    new Redis({
      host: config.get('REDIS_HOST', 'localhost'),
      port: Number(config.get('REDIS_PORT', 6379)),
      maxRetriesPerRequest: null,
    }),
};
