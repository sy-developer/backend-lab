import { execSync } from 'child_process';
import { join } from 'path';
import { PrismaService } from '../src/common/prisma.service';
import { QueryService } from '../src/query/query.service';
import { GenericContainer, StartedTestContainer, Wait } from 'testcontainers';

describe('날짜 조회 쿼리', () => {
  let container: StartedTestContainer;
  let prisma: PrismaService;
  let query: QueryService;

  beforeAll(async () => {
    container = await new GenericContainer('postgres:17-alpine')
      .withEnvironment({ POSTGRES_USER: 'test', POSTGRES_PASSWORD: 'test', POSTGRES_DB: 'test' })
      .withExposedPorts(5432)
      .withWaitStrategy(Wait.forLogMessage(/ready to accept connections/, 2))
      .start();
    process.env.DATABASE_URL =
      `postgresql://test:test@${container.getHost()}:${container.getMappedPort(5432)}/test?schema=public`;
    // README 와 같은 명령으로 테이블과 100만 건을 만든다
    execSync('npm run db:setup', { cwd: join(__dirname, '..'), env: process.env, stdio: 'pipe' });
    prisma = new PrismaService();
    query = new QueryService(prisma);
  });

  afterAll(async () => {
    await prisma?.$disconnect();
    await container?.stop();
  });

  it.each([
    ['2026-03-01', '2026-03-07'],
    ['2026-02-28', '2026-03-01'],
    ['2026-12-31', '2027-01-01'],
    ['2026-01-01', '2026-12-31'],
    ['2030-01-01', '2030-01-31'],
  ])('%s ~ %s: 두 쿼리의 건수가 같다', async (from, to) => {
    const [slow, fast] = await Promise.all([query.slow({ from, to }), query.fast({ from, to })]);
    expect(fast.count).toBe(slow.count);
    expect(fast.count > 0).toBe(from < '2030');
  });

  it('종료일의 마지막 순간은 넣고 다음 날 0시는 뺀다', async () => {
    await prisma.$executeRaw`
      INSERT INTO event_log (type, created_at)
      VALUES ('EDGE', '2028-05-10 23:59:59.999'), ('EDGE', '2028-05-11 00:00:00')`;
    const range = { from: '2028-05-10', to: '2028-05-10' };
    expect((await query.fast(range)).count).toBe(1);
    expect((await query.slow(range)).count).toBe(1);
  });

  it('느린 쿼리는 전체를 읽고 빠른 쿼리는 인덱스를 탄다', async () => {
    const range = { from: '2026-03-01', to: '2026-03-07' };
    expect((await query.slow(range)).plan.join('\n')).toContain('Seq Scan');
    const plan = (await query.fast(range)).plan.join('\n');
    expect(plan).toContain('event_log_created_at_idx');
    expect(plan).not.toContain('Seq Scan');
  });
});
