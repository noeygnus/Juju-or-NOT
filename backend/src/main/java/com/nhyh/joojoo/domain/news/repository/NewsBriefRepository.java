package com.nhyh.joojoo.domain.news.repository;

import com.nhyh.joojoo.domain.news.entity.NewsBrief;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NewsBriefRepository extends JpaRepository<NewsBrief, Long> {

    /** 게임 거래일 순번으로 브리핑 단건 조회. 누락일(예: 39, 83)이면 비어 있다. */
    Optional<NewsBrief> findByGameDayNo(Integer gameDayNo);

    /** 해당 순번 이하에서 가장 최근 브리핑. 현재 거래일 브리핑이 누락일일 때 직전 거래일 날짜 대체용. */
    Optional<NewsBrief> findTopByGameDayNoLessThanEqualOrderByGameDayNoDesc(Integer gameDayNo);

    /** 적재된 브리핑의 최대 game_day_no. 리플레이 loop 길이(barCount) 계산에 사용한다. */
    @Query("select max(b.gameDayNo) from NewsBrief b")
    Integer findMaxGameDayNo();
}
