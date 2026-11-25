package com.nhyh.joojoo.global.game;

/** 리플레이 커서 위치. barIndex=재생 중인 일봉 인덱스(0~), progress=그 봉 내 진행도(0~1). */
public record CursorPosition(int barIndex, double progress) {
}
