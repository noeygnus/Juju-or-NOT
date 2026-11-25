package com.nhyh.joojoo.stock.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "stocks")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Stock extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "stock_id")
    private Long id;

    @Column(name = "stock_code", nullable = false, unique = true, length = 20)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    /** 게임 화면/응답에 노출하는 별칭. 실명(name)은 내부 참조용으로만 사용한다. */
    @Column(name = "alias_name", nullable = false, length = 100)
    private String aliasName;

    /** 섹터 분류(반도체·플랫폼 등). 표시·필터용. */
    @Column(name = "sector", length = 50)
    private String sector;

    @Column(name = "logo_url", columnDefinition = "TEXT")
    private String logoUrl;

    @Builder
    private Stock(String code, String name, String aliasName, String sector, String logoUrl) {
        this.code = code;
        this.name = name;
        this.aliasName = aliasName;
        this.sector = sector;
        this.logoUrl = logoUrl;
    }
}
