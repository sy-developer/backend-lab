import { Global, Module, OnApplicationShutdown } from '@nestjs/common';
import { ConfigModule } from '@nestjs/config';
import Redis from 'ioredis';
import { PrismaService } from './common/prisma.service';
import { RedisProvider } from './common/redis.provider';
import { SlackService } from './common/slack.service';
import { QueryModule } from './query/query.module';
import { SchedulerModule } from './scheduler/scheduler.module';
import { StreamsModule } from './streams/streams.module';

@Global()
@Module({
  imports: [ConfigModule.forRoot({ isGlobal: true }), StreamsModule, SchedulerModule, QueryModule],
  providers: [RedisProvider, SlackService, PrismaService],
  exports: [Redis, SlackService, PrismaService],
})
export class AppModule implements OnApplicationShutdown {
  constructor(private readonly redis: Redis) {}

  // 컨슈머와 스케줄러가 onModuleDestroy 에서 멈춘 뒤에 공용 연결을 닫는다
  async onApplicationShutdown() {
    await this.redis.quit();
  }
}
