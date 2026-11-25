-- 유니버스 확장: 저베타 방어주 6종 + ETF(레버리지·인버스) 4종 추가 (총 20종목).
-- V22와 동일하게 별칭(alias_name)으로 실명을 가리고, 코드 충돌 시 별칭/섹터만 갱신한다.
-- ETF도 stocks 테이블에 동일하게 적재한다(타입 컬럼 없음). ETF 별칭은 실명(운용사)만 가리고
-- 레버리지·인버스 메커니즘은 유지한다.
-- 백필 러너는 Flyway 이후 실행되므로 신규 DB에서도 row가 보장되며,
-- ensureStock 이 alias 있는 이 row 를 찾아 NOT NULL 위반을 피한다.
INSERT INTO stocks (stock_code, name, alias_name, sector, created_at, updated_at) VALUES
    ('033780', 'KT&G',                  '케이티지',        '필수소비', now(), now()),
    ('015760', '한국전력',              '번개공사',        '유틸리티', now(), now()),
    ('017670', 'SK텔레콤',              'ks텔레콤',        '통신',     now(), now()),
    ('035250', '강원랜드',              '관동랜드',        '레저',     now(), now()),
    ('004370', '농심',                  '너구리식품',      '식품',     now(), now()),
    ('036460', '한국가스공사',          '불꽃공사',        '유틸리티', now(), now()),
    ('122630', 'KODEX 레버리지',        '코덱스 2배',      '지수',     now(), now()),
    ('069500', 'KODEX 200',             '코덱스 200',      '지수',     now(), now()),
    ('114800', 'KODEX 인버스',          '코덱스 인버스',   '지수',     now(), now()),
    ('252670', 'KODEX 200선물인버스2X', '코덱스 인버스2X', '지수',     now(), now())
ON CONFLICT (stock_code) DO UPDATE
    SET alias_name = EXCLUDED.alias_name,
        sector     = EXCLUDED.sector,
        updated_at = now();
