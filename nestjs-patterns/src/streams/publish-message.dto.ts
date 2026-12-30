import { ApiProperty, ApiPropertyOptional } from '@nestjs/swagger';
import { IsNotEmpty, IsOptional, IsString } from 'class-validator';

export class PublishMessageDto {
  @ApiProperty({ example: 'user-1' })
  @IsString()
  @IsNotEmpty()
  to!: string;

  @ApiProperty({ example: '안녕하세요' })
  @IsString()
  @IsNotEmpty()
  text!: string;

  /** 같은 uuid 로 다시 발행해도 한 번만 보낸다. 없으면 스트림 메시지 id 를 쓴다. */
  @ApiPropertyOptional()
  @IsOptional()
  @IsString()
  @IsNotEmpty()
  uuid?: string;
}
