import { ApiProperty } from '@nestjs/swagger';
import { IsDateString, Matches } from 'class-validator';

const DATE_ONLY = /^\d{4}-\d{2}-\d{2}$/;

export class DateRangeDto {
  @ApiProperty({ example: '2026-03-01' })
  @Matches(DATE_ONLY)
  @IsDateString({ strict: true })
  from!: string;

  @ApiProperty({ example: '2026-03-07' })
  @Matches(DATE_ONLY)
  @IsDateString({ strict: true })
  to!: string;
}
