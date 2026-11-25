# Frontend workspace

```text
frontend/
├─ src/
│  ├─ app/                  # 라우터 및 전역 스타일
│  ├─ features/
│  │  ├─ auth/              # 로그인 화면
│  │  ├─ home/              # 메인 화면
│  │  ├─ game/              # 게임 화면 및 Phaser 게임 로직
│  │  └─ stock/             # 주식 준비 화면
│  ├─ shared/               # 공통 헤더 등 재사용 코드
│  ├─ main.tsx              # React 진입점
│  └─ vite-env.d.ts
├─ public/                  # 배경·캐릭터·아이템 등 정적 파일
├─ vite/                    # 개발 서버 및 빌드 설정
├─ dist/                    # 빌드 결과 (자동 생성)
├─ node_modules/            # 설치 패키지 (자동 생성)
├─ .gitignore
├─ index.html
├─ package.json             # 의존성 및 실행 명령
├─ pnpm-lock.yaml
├─ pnpm-workspace.yaml
├─ tsconfig.json
├─ log.js
├─ LICENSE
└─ README.md
```
