-- 회의 예약 도메인. 모두 이 예제를 위해 새로 만든 구조다.
CREATE TABLE member (
    id   bigint PRIMARY KEY,
    name text   NOT NULL,
    team text
);

CREATE TABLE room (
    id   bigint PRIMARY KEY,
    name text   NOT NULL
);

CREATE TABLE booking (
    id           bigint PRIMARY KEY,
    room_id      bigint NOT NULL REFERENCES room (id),
    organizer_id bigint REFERENCES member (id),
    title        text   NOT NULL,
    booking_date date   NOT NULL,
    start_time   time   NOT NULL,
    end_time     time   NOT NULL,
    status       text   NOT NULL CHECK (status IN ('CONFIRMED', 'CANCELLED')),
    CHECK (start_time < end_time)
);

CREATE TABLE booking_attendee (
    booking_id bigint NOT NULL REFERENCES booking (id),
    member_id  bigint NOT NULL REFERENCES member (id),
    PRIMARY KEY (booking_id, member_id)
);

CREATE INDEX idx_booking_date ON booking (booking_date);
CREATE INDEX idx_booking_attendee_member ON booking_attendee (member_id);

-- 이름표를 만드는 함수. 부를 때마다 member 를 한 번 더 조회한다.
CREATE FUNCTION member_label(p_member_id bigint) RETURNS text
    LANGUAGE plpgsql STABLE AS
$$
DECLARE
    v_label text;
BEGIN
    SELECT m.name || ' (' || coalesce(m.team, '소속 없음') || ')'
      INTO v_label
      FROM member m
     WHERE m.id = p_member_id;
    RETURN v_label;
END;
$$;

-- 무거운 뷰.
-- 참석자가 있는 예약만 보이려고 참석자와 조인한 뒤 DISTINCT 로 중복을 없앤다.
-- 그래서 함수가 「예약 수」가 아니라 「예약 x 참석자 수」만큼 불린다.
CREATE VIEW booking_schedule AS
SELECT DISTINCT
       b.id                         AS booking_id,
       r.name                       AS room_name,
       b.title,
       member_label(b.organizer_id) AS organizer,
       b.booking_date,
       b.start_time,
       b.end_time
  FROM booking b
  JOIN room r             ON r.id = b.room_id
  JOIN booking_attendee a ON a.booking_id = b.id
 WHERE b.status = 'CONFIRMED';
