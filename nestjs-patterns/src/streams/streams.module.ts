import { Module } from '@nestjs/common';
import { FakeSmsSender } from './fake-sms-sender';
import { PelReclaimerService } from './pel-reclaimer.service';
import { ProducerService } from './producer.service';
import { SmsConsumerService } from './sms-consumer.service';
import { StreamsController } from './streams.controller';

@Module({
  controllers: [StreamsController],
  providers: [ProducerService, FakeSmsSender, SmsConsumerService, PelReclaimerService],
})
export class StreamsModule {}
