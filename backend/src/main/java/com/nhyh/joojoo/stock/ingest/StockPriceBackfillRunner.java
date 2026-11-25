package com.nhyh.joojoo.stock.ingest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "krx.backfill", name = "enabled", havingValue = "true")
public class StockPriceBackfillRunner implements ApplicationRunner {

    private final BackfillProperties properties;
    private final StockPriceIngestService ingestService;
    private final StockPriceApiClient stockClient;
    private final EtfPriceApiClient etfClient;

    @Override
    public void run(ApplicationArguments args) {
        int stockCount = size(properties.codes());
        int etfCount = size(properties.etfCodes());
        log.info("[BACKFILL] 시작: 주식 {}종목 + ETF {}종목, {} ~ {}",
                stockCount, etfCount, properties.beginDate(), properties.endDate());

        int grandTotal = backfill(stockClient, properties.codes())
                + backfill(etfClient, properties.etfCodes());

        log.info("[BACKFILL] 전체 완료: 총 {}건 저장", grandTotal);
    }

    private int backfill(PriceFetcher fetcher, List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (String code : codes) {
            try {
                int saved = ingestService.ingest(fetcher, code, properties.beginDate(), properties.endDate());
                total += saved;
                log.info("[BACKFILL] {} 완료: {}건", code, saved);
            } catch (Exception e) {
                // 한 종목 실패가 전체를 막지 않도록 격리
                log.error("[BACKFILL] {} 실패: {}", code, e.getMessage(), e);
            }
        }
        return total;
    }

    private int size(List<String> codes) {
        return codes == null ? 0 : codes.size();
    }
}
