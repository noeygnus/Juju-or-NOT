package com.nhyh.joojoo.domain.game.dto;

import java.util.List;

/**
 * 오답노트 페이지 조회 응답. 정렬이 끝난 전체 목록을 page/size 로 잘라 페이지 메타데이터와 함께 반환한다.
 */
public record WrongAnswerNoteResponse(
        List<WrongAnswerNoteItem> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last,
        boolean hasNext
) {

    /**
     * 정렬이 완료된 전체 목록을 받아 요청한 page/size 구간으로 잘라 응답을 만든다.
     */
    public static WrongAnswerNoteResponse of(List<WrongAnswerNoteItem> sorted, int page, int size) {
        long totalElements = sorted.size();
        int totalPages = (int) Math.ceil((double) totalElements / size);

        int fromIndex = Math.min(page * size, sorted.size());
        int toIndex = Math.min(fromIndex + size, sorted.size());
        List<WrongAnswerNoteItem> content = List.copyOf(sorted.subList(fromIndex, toIndex));

        boolean first = page == 0;
        boolean last = totalPages == 0 || page >= totalPages - 1;
        boolean hasNext = page < totalPages - 1;

        return new WrongAnswerNoteResponse(content, page, size, totalElements, totalPages, first, last, hasNext);
    }
}
