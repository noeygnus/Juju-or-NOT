# GAME_UI_SPEC.md
> 기준 화면: 1920 × 1080  
> 대상: React + TypeScript + Phaser 기반 게임 UI  
> 목적: 레퍼런스 이미지와 실제 구현 화면의 위치·크기·정렬 차이를 최소화하고, Codex가 임의로 레이아웃을 재해석하지 못하도록 고정 규칙을 제공한다.

---

# 0. 구현 원칙

## 절대 규칙
1. **모든 UI는 1920×1080 기준 좌표로 설계한다.**
2. 게임 전체는 `position: relative`인 단일 캔버스 컨테이너 안에서 관리한다.
3. HUD / 문제 패널 / 정답 게이트 / 결과 모달은 모두 **절대좌표 기반**으로 배치한다.
4. 브라우저 크기가 바뀌어도 개별 요소 위치를 다시 계산하지 않는다.  
   → 1920×1080 전체 화면을 통째로 scale 한다.
5. 프레임, 아이콘, 장식은 PNG/WebP 에셋으로 사용한다.
6. 문제, 답변, 점수, 금액, 진행도, 버튼 텍스트 등 **변하는 정보는 이미지에 넣지 말고 HTML 텍스트로 렌더링한다.**
7. 디자인 수치가 명시되어 있으면 Codex가 임의로 margin, padding, font-size, width, height를 바꾸지 않는다.
8. 한 번에 전체 화면을 수정하지 않는다. 섹션 단위로 구현하고 캡처 비교 후 다음 단계로 넘어간다.

---

# 1. 공통 캔버스

```css
.game-root {
  width: 100vw;
  height: 100vh;
  overflow: hidden;
  background: #6fb7ff;
}

.game-stage {
  position: relative;
  width: 1920px;
  height: 1080px;
  overflow: hidden;
  transform-origin: top left;
}
```

권장 scale 계산:

```ts
const scale = Math.min(
  window.innerWidth / 1920,
  window.innerHeight / 1080
);
```

```tsx
<div
  className="game-stage"
  style={{ transform: `scale(${scale})` }}
>
  ...
</div>
```

---

# 2. 공통 레이어 / z-index

| Layer | z-index |
|---|---:|
| Sky background | 0 |
| Far city / clouds | 2 |
| Decorative moving objects | 5 |
| Coins / birds / obstacles | 10 |
| Player plane | 20 |
| Answer gates | 30 |
| Question HUD | 40 |
| Main HUD | 50 |
| Toast / feedback | 70 |
| Game clear overlay | 100 |
| Result modal | 110 |

**주의:** z-index는 동일한 stacking context 안에서만 사용한다.  
불필요한 `transform`, `filter`, `opacity < 1`로 새로운 stacking context를 만들지 않는다.

---

# 3. 폰트 규칙

## 기본
- Korean UI font: `"Pretendard", "Noto Sans KR", sans-serif`
- 숫자/게임 강조: `"Pretendard", "Arial Black", sans-serif`
- `word-break: keep-all`
- `overflow-wrap: break-word`
- `text-rendering: geometricPrecision`

## 텍스트 수직 정렬
텍스트 박스 안에서 중앙 정렬이 필요한 경우 반드시 아래 패턴을 사용한다.

```css
.text-center-box {
  display: flex;
  align-items: center;
  justify-content: center;
  text-align: center;
}
```

`padding-top`으로 억지 정렬하지 않는다.

---

# 4. 게임 플레이 화면

## 4-1. 배경

### `background-sky`
- x: 0
- y: 0
- width: 1920
- height: 1080
- z-index: 0
- `object-fit: cover`

### `background-city`
- x: 0
- y: 600
- width: 1920
- height: 480
- z-index: 2

도시는 화면 하단을 채우되 문제 UI 뒤에서 시각적 노이즈가 너무 강하지 않도록 opacity를 필요 시 0.85 수준까지 낮출 수 있다.

---

# 4-2. 상단 HUD

## Money HUD
- id: `hud-money`
- x: 58
- y: 34
- width: 270
- height: 70
- z-index: 50

구조:

```tsx
<div className="hud-money">
  <img className="hud-money__icon" />
  <span className="hud-money__value">1,000원</span>
</div>
```

### icon
- 52 × 52
- left: 0
- center vertically

### value
- font-size: 38px
- font-weight: 800
- line-height: 1
- margin-left: 16px
- color: #fff4b2
- text-shadow: 0 3px 0 #1a234e

---

## Main Timer
- id: `hud-main-timer`
- x: 825
- y: 12
- width: 280
- height: 88
- z-index: 50

### value
- font-size: 44px
- font-weight: 800
- centered both axes

---

## Exit Button
- id: `btn-exit`
- x: 1815
- y: 20
- width: 78
- height: 48
- z-index: 50

최소 클릭 영역:
- 90 × 60

---

# 4-3. 문제 패널

## Question Panel
- id: `quiz-panel`
- x: 450
- y: 125
- width: 1050
- height: 140
- z-index: 40

권장 구조:

```tsx
<div className="quiz-panel">
  <img className="quiz-panel__frame" />
  <div className="quiz-panel__content">
    {question}
  </div>
</div>
```

### Frame
- absolute inset: 0
- width/height: 100%
- pointer-events: none

### Text safe area
- left: 95
- right: 95
- top: 25
- bottom: 25

즉 실제 텍스트 영역:
- width: 860
- height: 90

### Question Text
- font-size: 33px
- font-weight: 700
- line-height: 1.3
- color: #15214f
- centered vertically
- centered horizontally
- max 2 lines

```css
.quiz-panel__content {
  position: absolute;
  left: 95px;
  right: 95px;
  top: 25px;
  height: 90px;

  display: flex;
  align-items: center;
  justify-content: center;

  text-align: center;
  word-break: keep-all;
  font-size: 33px;
  line-height: 1.3;
  font-weight: 700;
}
```

---

# 4-4. 문제 제한시간 게이지

- id: `question-timebar`
- x: 675
- y: 270
- width: 560
- height: 28
- z-index: 40

### bar background
- width: 560
- height: 18

### active fill
- height: 18
- transition: width 100ms linear

### text
- y offset: +24
- font-size: 22px
- font-weight: 700
- center aligned

---

# 4-5. 진행도

- id: `question-progress`
- x: 720
- y: 320
- width: 550
- height: 90
- z-index: 40

권장 구성:
- label
- 5 dots
- current question count

### Dot
- 24 × 24
- gap: 18
- inactive: navy
- complete: green
- wrong/current alert: red/orange

---

# 4-6. 플레이어

- id: `player-plane`
- default x: 240
- default y: 490
- render width: 330
- render height: auto
- z-index: 20

플레이어 이동 가능 영역:
- minY: 330
- maxY: 820

비행 애니메이션:
- idle bob: ±8px
- duration: 900ms
- easing: ease-in-out
- infinite alternate

속도 효과:
- 뒤쪽 flame / streak는 별도 asset
- plane보다 z-index 1 낮게

---

# 4-7. 정답 게이트

정답 게이트는 HTML 카드가 아니라 **게임 오브젝트처럼 보여야 한다.**

공통 크기:
- width: 530
- height: 150

공통 x:
- 1010

### Gate A
- y: 355

### Gate B
- y: 555

### Gate C
- y: 755

---

## AnswerGate DOM 구조

```tsx
<div className={`answer-gate answer-gate--${variant}`}>
  <img className="answer-gate__frame" />
  <div className="answer-gate__label">{variant}</div>
  <div className="answer-gate__text">{text}</div>
</div>
```

### frame
- inset: 0
- width/height: 100%

### label safe area
- x: 28
- y: 25
- width: 90
- height: 90

### label font
- 44px
- font-weight: 900
- centered both axes

### answer text safe area
- x: 135
- y: 28
- width: 350
- height: 95

### answer text
- font-size: 27px
- font-weight: 600
- line-height: 1.3
- centered vertically
- left aligned 또는 디자인에 따라 center
- max 2~3 lines

```css
.answer-gate__text {
  position: absolute;
  left: 135px;
  top: 28px;
  width: 350px;
  height: 95px;

  display: flex;
  align-items: center;
  justify-content: center;

  text-align: center;
  word-break: keep-all;
  font-size: 27px;
  line-height: 1.3;
  font-weight: 600;
}
```

---

# 4-8. 정답 게이트 상호작용

hover / selection:
- scale: 1.00 → 1.035
- glow opacity: 0 → 1
- duration: 120ms

correct:
- scale: 1.08
- flash green
- `+ POINT` toast
- subtle camera shake

wrong:
- horizontal shake 3회
- red flash
- plane knockback 30~50px

---

# 4-9. 코인 / 장애물

## Coin
- standard render size: 54 × 54
- z-index: 10
- pickup hitbox: 44 × 44

## Bird
- standard render size: 80 × 60
- z-index: 10
- hitbox는 실제 그림보다 10~15% 작게

장애물과 장식 오브젝트는 UI 레이어와 겹쳐도 `pointer-events: none`.

---

# 5. Game Clear / Result Screen

결과 화면은 배경 위에 **결과 보드 + 보상 + 문제 결과 + CTA** 구조로 만든다.

---

# 5-1. 결과 화면 배경

- width: 1920
- height: 1080

권장:
- 플레이 화면의 도시를 유지
- 배경 brightness: 0.85
- 화면 중심부에 약한 vignette
- confetti는 결과 보드 뒤쪽에 배치

---

# 5-2. GAME CLEAR Title

- id: `game-clear-title`
- x: 545
- y: 40
- width: 830
- height: 210
- z-index: 110

타이틀은 PNG asset 사용.

권장 asset:
`game-clear-title.png`

---

# 5-3. Character celebration

- id: `result-character-plane`
- x: 55
- y: 210
- width: 390
- height: auto
- z-index: 110

애니메이션:
- translateY ±10px
- rotate ±1deg
- duration 1000ms

---

# 5-4. Main Result Panel

- id: `result-summary-panel`
- x: 420
- y: 255
- width: 1110
- height: 375
- z-index: 110

권장 asset:
`result-summary-frame.png`

---

## Total Reward Label
- x inside panel: 300
- y: 52
- width: 500
- height: 45
- font-size: 30px
- font-weight: 700

## Total Reward Value
- x: 220
- y: 95
- width: 680
- height: 95
- font-size: 72px
- font-weight: 900
- color: #ffd95b
- letter-spacing: -2px
- centered

예:
`463,500원`

---

# 5-5. Reward Breakdown

Panel internal x:
- 315

Panel internal y:
- 205

Width:
- 630

Height:
- 135

Row height:
- 42

구조:

```tsx
<div className="reward-row">
  <img className="reward-row__icon" />
  <span className="reward-row__label">코인 획득</span>
  <span className="reward-row__value">+209,000원</span>
</div>
```

### label
- font-size: 24px
- font-weight: 600

### value
- margin-left: auto
- font-size: 24px
- font-weight: 800
- color: #ffe261

---

# 5-6. Trophy / Badge

- id: `result-badge`
- x: 1560
- y: 310
- width: 250
- height: 270
- z-index: 110

asset:
`badge-future-investor.png`

---

# 5-7. Quiz Result Panel

- id: `quiz-result-panel`
- x: 420
- y: 655
- width: 1110
- height: 285
- z-index: 110

asset:
`quiz-result-frame.png`

## Header
- x: 365
- y: -36
- width: 380
- height: 65

## Row layout
Top start:
- y: 55

Row height:
- 39

5 rows.

Columns:

| column | x | width |
|---|---:|---:|
| Q label | 40 | 85 |
| Question | 135 | 470 |
| My answer | 625 | 150 |
| Correct answer | 790 | 165 |
| Status icon | 980 | 70 |

### Q label
- font-size: 22px
- font-weight: 800

### Question
- font-size: 18px
- font-weight: 500
- white-space: nowrap
- overflow: hidden
- text-overflow: ellipsis

### Answer
- font-size: 20px
- centered

### status
- 32 × 32

---

# 5-8. Bottom CTA buttons

## Retry
- id: `btn-retry`
- x: 430
- y: 965
- width: 430
- height: 90

## Invest
- id: `btn-invest`
- x: 1060
- y: 965
- width: 430
- height: 90

### text
- font-size: 34px
- font-weight: 800
- centered vertically/horizontally

### Button rule
텍스트는 버튼 이미지에 포함하지 않는다.

구조:

```tsx
<button className="result-btn">
  <img className="result-btn__bg" />
  <span className="result-btn__text">다시하기</span>
</button>
```

---

# 5-9. Back Button

- id: `btn-back`
- x: 40
- y: 40
- width: 110
- height: 95
- z-index: 120

---

# 6. 권장 에셋 구조

```text
public/
└── assets/
    └── game/
        ├── common/
        │   ├── coin.png
        │   ├── coin-stack.png
        │   ├── bird-01.png
        │   ├── bird-02.png
        │   ├── cloud-01.png
        │   ├── cloud-02.png
        │   └── city-background.png
        │
        ├── player/
        │   ├── player-plane-idle.png
        │   ├── player-plane-happy.png
        │   ├── player-plane-hit.png
        │   └── player-plane-clear.png
        │
        ├── quiz/
        │   ├── quiz-panel.png
        │   ├── gate-a.png
        │   ├── gate-b.png
        │   ├── gate-c.png
        │   ├── timer-frame.png
        │   └── progress-dot.png
        │
        └── result/
            ├── game-clear-title.png
            ├── result-summary-frame.png
            ├── quiz-result-frame.png
            ├── badge-future-investor.png
            ├── btn-blue.png
            ├── btn-gold.png
            ├── icon-correct.png
            ├── icon-wrong.png
            └── confetti.png
```

**금지:**  
`image1.png`, `img_final2.png`, `asset-new.png` 같은 의미 없는 이름.

---

# 7. React 컴포넌트 구조

```text
GamePage
├─ GameStage
│  ├─ BackgroundLayer
│  ├─ GameObjectLayer
│  │  ├─ Coins
│  │  ├─ Birds
│  │  └─ PlayerPlane
│  │
│  ├─ QuizLayer
│  │  ├─ QuizPanel
│  │  ├─ QuestionTimer
│  │  ├─ QuestionProgress
│  │  └─ AnswerGateList
│  │     ├─ AnswerGate A
│  │     ├─ AnswerGate B
│  │     └─ AnswerGate C
│  │
│  ├─ HUDLayer
│  │  ├─ MoneyHUD
│  │  ├─ MainTimer
│  │  └─ ExitButton
│  │
│  └─ FeedbackLayer
│
└─ GameResultOverlay
   ├─ GameClearTitle
   ├─ CelebrationCharacter
   ├─ ResultSummary
   ├─ InvestorBadge
   ├─ QuizResultTable
   └─ ResultActions
```

---

# 8. CSS 구현 규칙

## 절대좌표
레이아웃 핵심 요소는 `top`, `left`, `width`, `height`를 명시한다.

```css
.quiz-panel {
  position: absolute;
  left: 450px;
  top: 125px;
  width: 1050px;
  height: 140px;
}
```

## 이미지
```css
.asset-frame {
  width: 100%;
  height: 100%;
  object-fit: fill;
  user-select: none;
  pointer-events: none;
}
```

## 금지
- 핵심 UI에 `%` width 사용 금지
- 핵심 UI에 `vw`, `vh` 사용 금지
- 문제 카드 배치에 grid auto-layout 사용 금지
- 레퍼런스와 다른 임의 gap 사용 금지
- 부모 padding을 바꾸어 위치를 맞추는 방식 금지
- 텍스트 수직정렬을 `padding-top`으로 맞추는 방식 금지

---

# 9. 텍스트 오버플로 처리

## 문제
2줄까지 허용.

```css
.question-text {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
```

## 답변
3줄까지 허용.

```css
.answer-text {
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
```

단, flex 수직정렬과 line-clamp 충돌 가능성이 있으므로 실제 구현에서는 내부 wrapper를 하나 더 둔다.

---

# 10. 긴 문제 대응

문자 길이에 따라 font-size 자동 조정:

```ts
function getQuestionFontSize(text: string) {
  if (text.length <= 28) return 33;
  if (text.length <= 42) return 29;
  return 26;
}
```

답변:

```ts
function getAnswerFontSize(text: string) {
  if (text.length <= 18) return 27;
  if (text.length <= 28) return 24;
  return 21;
}
```

---

# 11. Codex 작업 순서

Codex에게 전체 화면을 한 번에 만들게 하지 않는다.

## Phase 1
- 1920×1080 canvas
- background
- scale logic

검수 후 다음 단계.

## Phase 2
- money HUD
- timer
- exit

검수 후 다음 단계.

## Phase 3
- quiz panel
- question text
- timer bar
- progress

검수 후 다음 단계.

## Phase 4
- player
- gate A/B/C

검수 후 다음 단계.

## Phase 5
- result overlay
- summary
- quiz result
- CTA

---

# 12. Codex에 넣을 기본 프롬프트

아래 내용을 그대로 프로젝트 작업 지시로 사용할 수 있다.

```text
GAME_UI_SPEC.md를 이 프로젝트의 UI 구현 기준으로 사용해.

중요:
1. 1920×1080 기준 좌표를 유지해.
2. GAME_UI_SPEC.md에 있는 x/y/width/height 값을 임의로 변경하지 마.
3. 디자인을 “더 보기 좋게” 재해석하지 마.
4. 프레임과 아이콘은 이미지 asset으로 사용하고, 문제/답변/점수/금액/버튼 문구는 HTML text로 렌더링해.
5. 텍스트는 각 컴포넌트의 safe area 안에서 flex 기반으로 수직/수평 정렬해.
6. padding-top, margin-top 등의 임시 보정으로 텍스트를 맞추지 마.
7. 기존 CSS와 충돌하면 기존 CSS를 정리하고 spec 값을 우선해.
8. 모든 핵심 HUD는 game-stage 내부 absolute positioning으로 구현해.
9. 반응형 대응은 각 요소를 재배치하지 말고 전체 1920×1080 canvas를 scale하는 방식으로 처리해.
10. 이번 작업에서는 내가 지정한 섹션만 수정하고, 다른 UI는 건드리지 마.

작업 후:
- 수정한 파일 목록
- 주요 좌표
- 남아 있는 차이
를 보고해.
```

---

# 13. 스크린샷 비교 프롬프트

구현 이후 오차 수정 시 아래 방식으로 지시한다.

```text
현재 게임 화면을 1920×1080으로 캡처한 뒤 reference 이미지와 비교해.

수정 기준:
- 위치 오차 6px 이상이면 수정
- 크기 오차 2% 이상이면 수정
- 텍스트 수직 중심 오차 4px 이상이면 수정
- 글자가 safe area 밖으로 나가면 font-size만 단계적으로 줄여

다른 요소는 건드리지 말고 다음 항목만 수정해:
1. ...
2. ...
3. ...

임의로 전체 레이아웃을 재구성하지 마.
```

---

# 14. 완료 기준

## Play Screen
- [ ] Question panel center alignment 오차 ≤ 6px
- [ ] A/B/C gate 간 수직 간격 동일
- [ ] 답변 텍스트가 gate safe area 중앙에 위치
- [ ] Player와 UI가 겹치지 않음
- [ ] Coin/Bird가 HUD 위로 올라오지 않음
- [ ] 1920×1080에서 레퍼런스와 비율 일치

## Result Screen
- [ ] GAME CLEAR 타이틀 중심 정렬
- [ ] 463,500원 숫자 영역 중앙
- [ ] reward 3개 행 높이 동일
- [ ] quiz result 5개 행 baseline 일치
- [ ] 다시하기 / 투자하러 가기 버튼 동일 높이
- [ ] 버튼 텍스트 수직 정렬 정확
- [ ] 결과 보드와 캐릭터가 겹치지 않음

---

# 15. 가장 중요한 원칙

**이미지를 비슷하게 “추정”해서 만드는 것이 아니라, 모든 요소를 숫자로 고정해서 조립한다.**

Codex는 디자인 결정을 하지 않는다.  
Codex는 이 문서에 정의된 좌표와 safe area를 구현한다.

레이아웃 수정이 필요하면 먼저 `GAME_UI_SPEC.md`를 수정한 뒤 코드에 반영한다.
