-- 닉네임 중복 방지를 위한 UNIQUE 제약 추가
-- nickname 은 온보딩 완료 전 NULL 이며, PostgreSQL UNIQUE 는 NULL 을 서로 다른 값으로 취급하므로
-- 온보딩 전 다수 사용자의 NULL 닉네임은 그대로 허용되고, 설정된 닉네임만 유일성이 보장된다.

ALTER TABLE users
    ADD CONSTRAINT uk_users_nickname UNIQUE (nickname);
