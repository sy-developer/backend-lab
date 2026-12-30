import { Injectable } from '@nestjs/common';
import Redis from 'ioredis';

/**
 * 시간을 주기 길이의 칸(slot)으로 나누고, 칸마다 한 인스턴스만 통과시킨다.
 * 칸 번호는 Redis 시계로 계산하므로 인스턴스마다 시계가 조금 달라도 같은 칸을 본다.
 *
 * 「TTL이 주기보다 조금 짧은 락」은 인스턴스의 시작 시각이 어긋나면 샌다.
 * 예: 주기 3초, TTL 2.5초일 때 2.7초 늦게 도는 인스턴스는 풀린 락을 다시 잡는다.
 */
@Injectable()
export class SlotLockService {
  private static readonly ACQUIRE = `
    local t = redis.call('TIME')
    local slot = math.floor((t[1] * 1000 + math.floor(t[2] / 1000)) / tonumber(ARGV[1]))
    local key = KEYS[1] .. ':' .. string.format('%d', slot)
    if redis.call('SET', key, ARGV[2], 'PX', ARGV[1] * 2, 'NX') then
      return slot
    end
    return -1`;

  constructor(private readonly redis: Redis) {}

  /** 이번 칸을 차지하면 칸 번호를, 이미 다른 인스턴스가 차지했으면 null 을 돌려준다. */
  async acquire(name: string, intervalMs: number): Promise<number | null> {
    const slot = Number(await this.redis.eval(SlotLockService.ACQUIRE, 1, name, intervalMs, process.pid));
    return slot === -1 ? null : slot;
  }
}
