-- 2026년 1년치 가짜 데이터를 만든다. setseed 로 매번 같은 데이터가 나온다.
-- 회의실이 겹치는 예약은 막지 않는다(이 예제는 「사람」의 시간이 겹치는지만 본다).
CREATE PROCEDURE seed_demo(p_members int, p_bookings_per_month int)
    LANGUAGE plpgsql AS
$$
BEGIN
    PERFORM setseed(0.42);

    -- 이름이 같은 사람을 일부러 섞는다(정렬이 흔들리는지 보려고).
    INSERT INTO member (id, name, team)
    SELECT i,
           '참석자' || lpad((i % greatest(p_members * 9 / 10, 1))::text, 4, '0'),
           (ARRAY ['개발', '디자인', '영업', '인사', '재무', NULL])[1 + i % 6]
      FROM generate_series(1, p_members) i;

    INSERT INTO room (id, name)
    SELECT i, '회의실' || lpad(i::text, 2, '0') FROM generate_series(1, 20) i;

    INSERT INTO booking (id, room_id, organizer_id, title, booking_date, start_time, end_time, status)
    SELECT row_number() OVER (ORDER BY x.month, x.n),
           x.room_id,
           x.organizer_id,
           '회의 ' || x.month || '-' || x.n,
           make_date(2026, x.month, x.day),
           time '09:00' + x.start_slot * interval '30 minutes',
           time '09:00' + (x.start_slot + x.length_slot) * interval '30 minutes',
           x.status
      FROM (SELECT m                                                  AS month,
                   n,
                   1 + floor(random() * 20)::int                      AS room_id,
                   CASE WHEN random() < 0.98
                        THEN 1 + floor(random() * p_members)::int END AS organizer_id,
                   1 + floor(random() * 28)::int                      AS day,
                   floor(random() * 16)::int                          AS start_slot,
                   1 + floor(random() * 4)::int                       AS length_slot,
                   CASE WHEN random() < 0.9
                        THEN 'CONFIRMED' ELSE 'CANCELLED' END         AS status
              FROM generate_series(1, 12) m,
                   generate_series(1, p_bookings_per_month) n) x;

    -- 예약마다 최대 3명
    INSERT INTO booking_attendee (booking_id, member_id)
    SELECT b.id, 1 + floor(random() * p_members)::int
      FROM booking b, generate_series(1, 3)
        ON CONFLICT DO NOTHING;

    ANALYZE member, room, booking, booking_attendee;
END;
$$;
