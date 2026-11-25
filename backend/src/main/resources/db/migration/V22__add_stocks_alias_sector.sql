-- 게임에서 실명 노출을 막기 위한 별칭(alias_name)과 섹터 분류(sector) 추가.
-- name(실명)은 내부 참조용으로 유지하고, 화면/응답에는 alias_name만 노출한다.
ALTER TABLE stocks ADD COLUMN alias_name VARCHAR(100);
ALTER TABLE stocks ADD COLUMN sector     VARCHAR(50);

-- 종목 유니버스(10종목)를 선언적으로 시딩한다.
-- 코드가 이미 있으면(백필로 실명이 들어온 경우 포함) alias_name/sector만 갱신하고,
-- 없으면 실명까지 함께 insert 한다. (백필 러너는 Flyway 이후 실행되므로 신규 DB에서도 row 보장)
INSERT INTO stocks (stock_code, name, alias_name, sector, created_at, updated_at) VALUES
    ('005930', '삼성전자',         '드래곤전자',         '반도체', now(), now()),
    ('000660', 'SK하이닉스',       'ks바이닉스',         '반도체', now(), now()),
    ('035420', 'NAVER',            'NEVER',              '플랫폼', now(), now()),
    ('207940', '삼성바이오로직스', '드래곤하이오로직스', '바이오', now(), now()),
    ('035720', '카카오',           '닙스',               '플랫폼', now(), now()),
    ('005380', '현대차',           '미래마차',           '자동차', now(), now()),
    ('006400', '삼성SDI',          '드래곤SDI',          '배터리', now(), now()),
    ('051910', 'LG화학',           'AB슈타인',           '화학',   now(), now()),
    ('000270', '기아',             '타이거즈',           '자동차', now(), now()),
    ('323410', '카카오뱅크',       '닙스은행',           '금융',   now(), now())
ON CONFLICT (stock_code) DO UPDATE
    SET alias_name = EXCLUDED.alias_name,
        sector     = EXCLUDED.sector,
        updated_at = now();

-- 모든 종목은 반드시 별칭을 가져야 한다(실명 유출 방지 불변식). 시딩 이후 NOT NULL 부여.
ALTER TABLE stocks ALTER COLUMN alias_name SET NOT NULL;
