import { Module } from '@nestjs/common';
import { SlotLockService } from './slot-lock.service';
import { SyncScheduler } from './sync.scheduler';

@Module({ providers: [SlotLockService, SyncScheduler] })
export class SchedulerModule {}
