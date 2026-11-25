package com.nhyh.joojoo.stock.repository;

import com.nhyh.joojoo.stock.entity.Stock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StockRepository extends JpaRepository<Stock, Long> {

    Optional<Stock> findByCode(String code);
    boolean existsByCode(String code);
    // 별칭 또는 종목코드에 keyword 포함 (페이징). 실명(name)은 노출/검색 대상이 아니다.
    Page<Stock> findByAliasNameContainingIgnoreCaseOrCodeContainingIgnoreCase(
            String aliasName, String code, Pageable pageable);

}
