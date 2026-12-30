import { Controller, Get, Query } from '@nestjs/common';
import { DateRangeDto } from './date-range.dto';
import { QueryService } from './query.service';

@Controller('query')
export class QueryController {
  constructor(private readonly query: QueryService) {}

  @Get('slow')
  slow(@Query() range: DateRangeDto) {
    return this.query.slow(range);
  }

  @Get('fast')
  fast(@Query() range: DateRangeDto) {
    return this.query.fast(range);
  }
}
