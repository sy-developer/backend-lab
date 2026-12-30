import { Injectable, Logger } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';

/** 장애 알림. 웹훅 주소가 없으면 콘솔에만 찍는다. */
@Injectable()
export class SlackService {
  private readonly logger = new Logger('Slack');

  constructor(private readonly config: ConfigService) {}

  /** 알림 실패가 메시지 처리를 멈추게 하면 안 되므로 예외를 던지지 않는다. */
  async send(message: string) {
    const url = this.config.get<string>('SLACK_WEBHOOK_URL');
    if (!url) {
      this.logger.warn(`[콘솔 알림] ${message}`);
      return;
    }
    try {
      await fetch(url, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ text: message }),
        signal: AbortSignal.timeout(3000),
      });
    } catch (e) {
      this.logger.error(`알림 전송 실패: ${(e as Error).message}`);
    }
  }
}
