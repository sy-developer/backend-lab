import { Body, Controller, Post } from '@nestjs/common';
import { ProducerService } from './producer.service';
import { PublishMessageDto } from './publish-message.dto';

@Controller('streams')
export class StreamsController {
  constructor(private readonly producer: ProducerService) {}

  @Post('publish')
  async publish(@Body() dto: PublishMessageDto) {
    return { published: await this.producer.publish(dto) };
  }
}
