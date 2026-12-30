-- 2026년 1년에 고르게 퍼진 가짜 이벤트 100만 건
TRUNCATE event_log RESTART IDENTITY;
INSERT INTO event_log (type, created_at)
SELECT 'EVENT', timestamp '2026-01-01' + (i * 31.536) * interval '1 second'
  FROM generate_series(0, 999999) i;
ANALYZE event_log;
