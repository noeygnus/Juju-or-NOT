package com.nhyh.joojoo.stock.ingest;

import com.nhyh.joojoo.stock.entity.DailyPrice;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.ingest.dto.StockPriceResponse;
import com.nhyh.joojoo.stock.repository.DailyPriceRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class StockPriceIngestService {

    private static final DateTimeFormatter BASIC_DATE = DateTimeFormatter.BASIC_ISO_DATE; // yyyyMMdd
    private static final int PAGE_SIZE = 100;

    private final StockRepository stockRepository;
    private final DailyPriceRepository dailyPriceRepository;

    @Transactional
    public int ingest(PriceFetcher fetcher, String srtnCd, LocalDate beginBasDt, LocalDate endBasDt) {
        int savedTotal = 0;
        int pageNo = 1;
        int totalCount = Integer.MAX_VALUE;
        Stock stock = null;

        while ((long) (pageNo - 1) * PAGE_SIZE < totalCount) {
            StockPriceResponse res = fetcher.fetch(srtnCd, beginBasDt, endBasDt, pageNo, PAGE_SIZE);

            StockPriceResponse.Header header = res.response().header();
            if (!"00".equals(header.resultCode())) {
                throw new IllegalStateException(
                        "KRX API 오류: " + header.resultCode() + " " + header.resultMsg());
            }

            StockPriceResponse.Body body = res.response().body();
            totalCount = body.totalCount();

            List<StockPriceResponse.Item> items =
                    (body.items() == null) ? null : body.items().item();
            if (items == null || items.isEmpty()) {
                break;
            }

            if (stock == null) {
                StockPriceResponse.Item first = items.get(0);
                stock = ensureStock(first.srtnCd(), first.itmsNm());
            }

            List<DailyPrice> toSave = new ArrayList<>();
            for (StockPriceResponse.Item it : items) {
                LocalDate tradeDate = LocalDate.parse(it.basDt(), BASIC_DATE);
                if (dailyPriceRepository.existsByStock_IdAndTradeDate(stock.getId(), tradeDate)) {
                    continue; // 이미 있는 일봉은 skip (멱등성)
                }
                toSave.add(DailyPrice.builder()
                        .stock(stock)
                        .tradeDate(tradeDate)
                        .openPrice(Long.parseLong(it.mkp()))
                        .highPrice(Long.parseLong(it.hipr()))
                        .lowPrice(Long.parseLong(it.lopr()))
                        .closePrice(Long.parseLong(it.clpr()))
                        .volume(Long.parseLong(it.trqu()))
                        .build());
            }
            dailyPriceRepository.saveAll(toSave);
            savedTotal += toSave.size();
            log.info("[INGEST] {} page {}: {}건 저장 (누적 {})", srtnCd, pageNo, toSave.size(), savedTotal);
            pageNo++;
        }
        return savedTotal;
    }

    private Stock ensureStock(String code, String name) {
        return stockRepository.findByCode(code)
                .orElseGet(() -> stockRepository.save(
                        Stock.builder().code(code).name(name).build()));
    }
}
