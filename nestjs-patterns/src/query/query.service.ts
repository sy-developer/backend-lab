import { Injectable } from '@nestjs/common';
import { Prisma } from '@prisma/client';
import { PrismaService } from '../common/prisma.service';
import { DateRangeDto } from './date-range.dto';

/** 같은 결과를 내는 두 조건. 건수와 함께 실제 실행 계획을 돌려준다. */
@Injectable()
export class QueryService {
  constructor(private readonly prisma: PrismaService) {}

  /** 컬럼을 date 로 바꿔 비교한다. created_at 인덱스를 못 쓴다. */
  slow({ from, to }: DateRangeDto) {
    return this.measure(Prisma.sql`
      SELECT count(*) FROM event_log
       WHERE created_at::date BETWEEN ${from}::date AND ${to}::date`);
  }

  /** 컬럼은 그대로 두고 값 쪽을 범위로 바꾼다. 종료일은 「다음 날 0시 전」까지다. */
  fast({ from, to }: DateRangeDto) {
    return this.measure(Prisma.sql`
      SELECT count(*) FROM event_log
       WHERE created_at >= ${from}::date
         AND created_at <  ${to}::date + 1`);
  }

  private async measure(sql: Prisma.Sql) {
    const [{ count }] = await this.prisma.$queryRaw<{ count: bigint }[]>(sql);
    const plan = await this.prisma.$queryRaw<{ 'QUERY PLAN': string }[]>(
      Prisma.sql`EXPLAIN (ANALYZE) ${sql}`,
    );
    return { count: Number(count), plan: plan.map((row) => row['QUERY PLAN']) };
  }
}
