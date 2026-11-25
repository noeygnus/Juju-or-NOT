import * as Phaser from 'phaser';
import { QUIZ_CATEGORIES, type QuizCategory } from '../questions';

export interface ResultAnswer {
    question: string;
    selected: number | null;
    correct: number;
    isCorrect: boolean;
}

export interface GameResult {
    category: QuizCategory;
    wrongNotesSaved: boolean;
    answers: ResultAnswer[];
    coinMoney: number;
    quizMoney: number;
    multiplier: number;
}

/** A separate scene stops gameplay and keeps the final answers immutable. */
export class ResultScene extends Phaser.Scene {
    constructor() {
        super('ResultScene');
    }

    create(result: GameResult) {
        const completed = result.answers.every(answer => answer.selected !== null);
        // Fit the whole result even on screens with a different aspect ratio.
        this.scale.scaleMode = Phaser.Scale.FIT;
        this.scale.displaySize.setAspectMode(Phaser.Scale.FIT);
        this.scale.refresh();
        // ResultScene keeps the original 1280x720 composition and scales it to the
        // fixed 1920x1080 stage required by GAME_UI_SPEC.
        this.cameras.main.setZoom(1.5).centerOn(640, 360).setBackgroundColor('#82c8ef');
        this.add.image(640, 360, 'morning').setOrigin(0.5).setDisplaySize(1280, 720)
            .setScrollFactor(0).setTint(0xaaaaff);
        this.add.rectangle(640, 360, 1280, 720, 0x3525d8, 0.18);
        this.cameras.main.fadeIn(280, 12, 17, 51);
        this.createCelebration(completed);
        this.panel(240, 24, 800, 680, 0x12194d);

        if (completed) {
            this.add.image(660, 86, 'gameClearTitle').setDisplaySize(500, 215).setDepth(5);
        } else {
            this.label(660, 86, 'TIME UP!', 48, '#ffe477', true)
                .setFontFamily('"DungGeunMo", "Malgun Gothic", sans-serif').setStroke('#080a20', 9);
        }
        this.star(390, 98, 27);
        this.label(655, 149, completed ? `${result.answers.length}문제를 모두 완료했어요!` : '시간 종료! 결과를 확인해 보세요.', 18, '#ffffff', true);
        this.button(265, 49, 64, 72, '←\n포탈', false, () => this.scene.start('CategoryScene'), 20);

        for (const [x, y, size, color] of [
            [365, 65, 6, 0xffe477], [924, 64, 5, 0xa5eeff], [953, 91, 8, 0xffe477],
            [948, 136, 12, 0xffe477], [357, 133, 6, 0xa5eeff], [421, 147, 5, 0xffb9f0],
            [975, 211, 9, 0xffb9f0], [326, 235, 8, 0xffe477], [110, 53, 9, 0xffe477],
            [1130, 47, 12, 0xffe477], [1184, 110, 7, 0xffe477]
        ]) this.star(x, y, size, color);

        this.panel(290, 176, 700, 210, 0x141c54, true);
        const rays = this.add.graphics();
        for (let i = 0; i < 11; i++) {
            rays.fillStyle(0x687bff, 0.055);
            rays.fillTriangle(681, 279, 320 + i * 62, 184, 345 + i * 62, 184);
        }
        this.label(680, 201, '총 획득 금액', 24, '#ffffff', true);
        const total = Math.floor((result.coinMoney + result.quizMoney) * result.multiplier);
        const amount = this.label(685, 251, `${total.toLocaleString('ko-KR')}원`, 61, '#ffdf65', true)
            .setFontFamily('"DungGeunMo", "Malgun Gothic", sans-serif').setStroke('#080a20', 8);
        if (amount.width > 365) amount.setScale(365 / amount.width);
        this.drawCoins();
        this.panel(480, 292, 430, 92, 0x0b123a);
        const rewards: [string, string, string, string][] = [
            ['●', '코인 획득', `+${result.coinMoney.toLocaleString('ko-KR')}원`, '#ffdb59'],
            ['✓', '퀴즈 정답', `+${result.quizMoney.toLocaleString('ko-KR')}원`, '#87df4a'],
            ['▥', result.category === 'entertainment' ? '오락 보너스' : '경제 보너스', `×${result.multiplier}`, '#8fd9ff']
        ];
        rewards.forEach(([icon, title, value, color], index) => {
            const y = 310 + index * 25;
            this.label(502, y, icon, 18, color);
            this.fit(this.label(536, y, title, 16), 115);
            this.add.rectangle(730, y + 2, 125, 2, 0x7c85b0, 0.8);
            this.fit(this.label(884, y, value, 17, '#ffe366').setOrigin(1, 0.5), 125);
        });

        this.panel(290, 410, 700, 194, 0x0c123d);
        this.panel(544, 381, 193, 40, 0x3c52b9);
        this.label(640, 402, '문제 결과', 24, '#ffffff', true);
        const symbols = ['①', '②', '③'];
        result.answers.forEach((answer, index) => {
            const y = 438 + index * 29;
            this.label(308, y, `Q${index + 1}`, 17, '#ffe366');
            this.fit(this.label(350, y, this.shortQuestion(answer.question, 27), 12, '#dbe8ff'), 320);
            this.fit(this.label(700, y, `내 답 ${answer.selected === null ? '—' : symbols[answer.selected]}`, 13), 85);
            this.fit(this.label(805, y, `정답 ${symbols[answer.correct]}`, 13), 85);
            this.label(945, y, answer.selected === null ? '—' : answer.isCorrect ? '✓' : '×', 22,
                answer.selected === null ? '#99a4c4' : answer.isCorrect ? '#94e447' : '#ff704b');
        });

        if (result.answers.some(answer => answer.selected !== null && !answer.isCorrect)) {
            this.label(640, 584, result.wrongNotesSaved
                ? '틀린 문제는 마이페이지 > 오답노트에서 다시 확인할 수 있어요.'
                : '오답노트 저장에 실패했어요. 브라우저 저장 공간을 확인해 주세요.', 11, '#9edbff', true);
        }
        const retryButton = this.add.image(455, 655, 'gameRetry').setDisplaySize(276, 66).setDepth(5);
        const investButton = this.add.image(812, 655, 'gameInvest').setDisplaySize(318, 66).setDepth(5);
        this.tweens.add({ targets: [retryButton, investButton], y: '+=5', duration: 700, yoyo: true, repeat: -1, ease: 'Sine.inOut', delay: 350 });
        this.add.zone(455, 655, 276, 66).setInteractive({ useHandCursor: true })
            .on('pointerdown', () => this.scene.start('GameScene', { category: result.category })).setDepth(6);
        this.add.zone(812, 655, 318, 66).setInteractive({ useHandCursor: true })
            .on('pointerdown', () => { window.location.href = '/stock'; }).setDepth(6);
        this.label(640, 690, QUIZ_CATEGORIES[result.category].label, 12, '#9edbff', true);
    }

    /** Keeps the result screen feeling like a celebration without needing a video asset. */
    private createCelebration(completed: boolean) {
        const bursts = completed
            ? [[180, 155, 0xffd75a], [1100, 175, 0x80e8ff], [1040, 430, 0xff87ca], [215, 500, 0x9ff06c]]
            : [[165, 170, 0x80e8ff], [1110, 190, 0xffd75a], [1080, 470, 0xff87ca]];

        bursts.forEach(([x, y, color], index) => {
            this.time.delayedCall(120 + index * 180, () => this.fireworkBurst(x, y, color));
        });
        this.time.addEvent({
            delay: completed ? 1700 : 2300,
            loop: true,
            callback: () => {
                const [x, y, color] = Phaser.Utils.Array.GetRandom(bursts);
                this.fireworkBurst(x, y, color);
            }
        });

        for (let i = 0; i < 28; i++) {
            const leftSide = i % 2 === 0;
            const confetti = this.add.rectangle(
                leftSide ? Phaser.Math.Between(38, 225) : Phaser.Math.Between(1055, 1240),
                Phaser.Math.Between(-40, 700),
                Phaser.Math.Between(4, 8), Phaser.Math.Between(9, 16),
                Phaser.Utils.Array.GetRandom([0xffdf63, 0x72e7ff, 0xff8bc8, 0x9bea67])
            ).setDepth(4).setRotation(Phaser.Math.FloatBetween(-0.8, 0.8));
            this.tweens.add({
                targets: confetti, y: confetti.y + Phaser.Math.Between(100, 260), rotation: confetti.rotation + Phaser.Math.FloatBetween(2, 5),
                alpha: 0.25, duration: Phaser.Math.Between(1800, 3200), delay: Phaser.Math.Between(0, 900),
                repeat: -1, ease: 'Sine.inOut'
            });
        }
    }

    private fireworkBurst(x: number, y: number, color: number) {
        const core = this.add.circle(x, y, 4, 0xffffff).setDepth(4);
        this.tweens.add({ targets: core, scale: 2.6, alpha: 0, duration: 360, ease: 'Quad.out', onComplete: () => core.destroy() });
        for (let i = 0; i < 18; i++) {
            const angle = (Math.PI * 2 * i) / 18 + Phaser.Math.FloatBetween(-0.1, 0.1);
            const distance = Phaser.Math.Between(42, 94);
            const spark = this.add.circle(x, y, Phaser.Math.Between(2, 4), color).setDepth(4);
            this.tweens.add({
                targets: spark, x: x + Math.cos(angle) * distance, y: y + Math.sin(angle) * distance + 22,
                alpha: 0, scale: 0.25, duration: Phaser.Math.Between(650, 980), ease: 'Cubic.out',
                onComplete: () => spark.destroy()
            });
        }
    }

    private label(x: number, y: number, text: string, size: number, color = '#ffffff', centered = false) {
        return this.add.text(x, y, text, {
            fontFamily: '"DungGeunMo", "Malgun Gothic", sans-serif', fontSize: `${Math.round(size * 1.08)}px`, fontStyle: 'normal', color,
            stroke: '#10122f', strokeThickness: Math.max(1, Math.min(3, Math.floor(size / 8))), align: 'center'
        }).setOrigin(centered ? 0.5 : 0, 0.5);
    }

    private shortQuestion(question: string, maxLength = 22) {
        const compact = question.replace(/\s+/g, ' ').trim();
        return compact.length > maxLength ? `${compact.slice(0, maxLength)}…` : compact;
    }

    private fit(text: Phaser.GameObjects.Text, maxWidth: number) {
        text.setScale(1);
        if (text.width > maxWidth) text.setScale(maxWidth / text.width);
        return text;
    }

    private panel(x: number, y: number, w: number, h: number, color: number, glow = false) {
        const g = this.add.graphics();
        const shape = (inset: number, fill: number) => {
            const left = x + inset, top = y + inset, right = x + w - inset, bottom = y + h - inset;
            const cut = Math.min(18, h / 5);
            g.fillStyle(fill);
            g.fillPoints([
                { x: left + cut, y: top }, { x: right - cut, y: top },
                { x: right - cut, y: top + 5 }, { x: right - 5, y: top + 5 },
                { x: right - 5, y: top + cut }, { x: right, y: top + cut },
                { x: right, y: bottom - cut }, { x: right - 5, y: bottom - cut },
                { x: right - 5, y: bottom - 5 }, { x: right - cut, y: bottom - 5 },
                { x: right - cut, y: bottom }, { x: left + cut, y: bottom },
                { x: left + cut, y: bottom - 5 }, { x: left + 5, y: bottom - 5 },
                { x: left + 5, y: bottom - cut }, { x: left, y: bottom - cut },
                { x: left, y: top + cut }, { x: left + 5, y: top + cut },
                { x: left + 5, y: top + 5 }, { x: left + cut, y: top + 5 }
            ].map(point => new Phaser.Math.Vector2(point.x, point.y)), true);
        };
        // Four clean chamfered layers keep the border crisp at both 1280px and mobile FIT scale.
        shape(-4, 0x07091d);
        shape(0, 0xe4f5ff);
        shape(4, glow ? 0x7592ff : 0x354ca6);
        shape(9, color);
        return g;
    }

    private button(x: number, y: number, w: number, h: number, title: string, gold: boolean, action: () => void, size = 34) {
        const base = this.panel(x, y + 6, w, h, 0x080c24);
        const face = this.panel(x, y, w, h, gold ? 0xefb837 : 0x465de4);
        const shine = this.add.rectangle(x + w / 2, y + 18, w - 32, 12, 0xffffff, 0.12);
        const label = this.label(x + w / 2, y + h / 2, title, size, gold ? '#fff8dc' : '#ffffff', true)
            .setStroke(gold ? '#663810' : '#111947', 5);
        const hit = this.add.zone(x + w / 2, y + h / 2, w, h).setInteractive({ useHandCursor: true });
        hit.on('pointerover', () => { face.setAlpha(0.85); });
        hit.on('pointerout', () => { face.setAlpha(1); });
        hit.on('pointerdown', action);
        return [base, face, shine, label, hit];
    }

    private star(x: number, y: number, radius: number, color = 0xffdc5b) {
        this.add.star(x, y, 5, radius * 0.46, radius, color).setStrokeStyle(2, 0xffefab);
    }

    private drawCoins() {
        const g = this.add.graphics();
        const stack = (x: number, y: number, count: number) => {
            for (let i = count - 1; i >= 0; i--) {
                const yy = y + i * 9;
                g.fillStyle(0x9b5c16).fillEllipse(x, yy + 7, 58, 22);
                g.lineStyle(2, 0x39200e).strokeEllipse(x, yy + 7, 58, 22);
                g.fillStyle(0xf4bd45).fillEllipse(x, yy, 58, 21);
                g.lineStyle(2, 0xffe995).strokeEllipse(x, yy, 53, 17);
            }
            this.label(x, y + 1, '₩', 17, '#fff9d8', true).setStroke('#bb7922', 1);
        };
        stack(397, 240, 2);
        stack(365, 278, 2);
        g.fillStyle(0x794715).fillCircle(454, 291, 34);
        g.fillStyle(0xf1b93e).fillCircle(451, 286, 32);
        g.lineStyle(3, 0xffe994).strokeCircle(451, 286, 27);
        this.label(451, 287, '₩', 35, '#fff9d8', true).setStroke('#b87520', 2);
    }

}
