import * as Phaser from 'phaser';
import { appendWrongNotes } from '../../../shared/lib/wrongNotes';
import { trackEvent } from '../../../shared/lib/analytics';
import { getAuthSession } from '../../auth/authStorage';
import { finishRunningQuiz, startRunningQuiz, submitRunningQuizAnswer } from '../api/runningQuiz';
import { QUIZ_CATEGORIES, type Question, type QuizCategory } from '../questions';

interface RuntimeQuestion extends Question {
    gameQuizId?: number;
    questionOrder: number;
    choiceNos: [number, number, number];
}

interface AnswerRecord {
    gameQuizId?: number;
    questionOrder: number;
    selectedChoiceNo: number;
    question: string;
    explanation: string;
    correct: string;
    selected: string;
    isCorrect: boolean;
}

interface ChoiceRow {
    container: Phaser.GameObjects.Container;
    panel: Phaser.GameObjects.Image;
    feedback: Phaser.GameObjects.Rectangle;
    label: Phaser.GameObjects.Text;
}

const GAME_SECONDS = 60;
const QUESTION_LIMIT_MS = 10_000;
const BIRD_SPAWN_MIN_MS = 8_000;
const BIRD_SPAWN_MAX_MS = 12_000;
const COIN_VALUE = 1_000;
const BAG_VALUE = 5_000;
const BIRD_PENALTY = 3_000;
const QUIZ_VALUE = 50_000;
const ECONOMY_MULTIPLIER = 1.5;
const ECONOMY_LANES = [310, 450, 590];
const ENTERTAINMENT_LANES = [305, 450, 595];
const CHOICE_X = 800;
const CHOICE_WIDTH = 500;
const PLAYER_START_X = 200;
const PLAYER_RIGHT_EDGE = CHOICE_X - CHOICE_WIDTH / 2;
const QUESTION_BAR_WIDTH = 300;
const FONT = '"DungGeunMo", "Malgun Gothic", sans-serif';
const AVATAR_IDS = ['h', 'l', 't'] as const;
type AvatarId = typeof AVATAR_IDS[number];

const ECONOMY_CHARACTER_FILES: Record<AvatarId, { idle: string; correct: string }> = {
    h: { idle: '황사장 퀴즈.png', correct: '황사장 정답.png' },
    l: { idle: '자용님 퀴즈.png', correct: '자용님 정답.png' },
    t: { idle: '람프씨 퀴즈.png', correct: '람프씨 정답.png' },
};
const PARK_CHARACTER_NAMES: Record<AvatarId, string> = { h: 'hwang', l: 'lee', t: 'trump' };

export class GameScene extends Phaser.Scene {
    private category: QuizCategory = 'economy';
    private activeQuestions: RuntimeQuestion[] = [];
    private gameSessionId: number | null = null;
    private sessionLoading = false;
    private collisionCount = 0;
    private get questions() { return this.activeQuestions; }
    private get lanes() { return this.category === 'entertainment' ? ENTERTAINMENT_LANES : ECONOMY_LANES; }

    init(data: { category?: QuizCategory } = {}) {
        this.category = data.category === 'entertainment' ? 'entertainment' : 'economy';
    }

    private player!: Phaser.Physics.Arcade.Image;
    private playerKeys = { idle: 'economy-h-idle', correct: 'economy-h-correct', wrong: 'economy-h-idle' };
    private cursors!: Phaser.Types.Input.Keyboard.CursorKeys;
    private wasd!: { up: Phaser.Input.Keyboard.Key; down: Phaser.Input.Keyboard.Key; left: Phaser.Input.Keyboard.Key; right: Phaser.Input.Keyboard.Key };
    private backgrounds: Phaser.GameObjects.Image[] = [];
    private coins!: Phaser.Physics.Arcade.Group;
    private bags!: Phaser.Physics.Arcade.Group;
    private birds!: Phaser.Physics.Arcade.Group;
    private timerText!: Phaser.GameObjects.Text;
    private moneyText!: Phaser.GameObjects.Text;
    private questionText!: Phaser.GameObjects.Text;
    private questionTimeBar!: Phaser.GameObjects.Rectangle;
    private questionTimeText!: Phaser.GameObjects.Text;
    private questionBarX = 447;
    private questionBarWidth = QUESTION_BAR_WIDTH;
    private progressText!: Phaser.GameObjects.Text;
    private progressDots: Phaser.GameObjects.Arc[] = [];
    private choices: ChoiceRow[] = [];
    private questionIndex = 0;
    private remainingMs = GAME_SECONDS * 1000;
    private questionElapsedMs = 0;
    private questionLimitMs = QUESTION_LIMIT_MS;
    private currentBackgroundKey = '';
    private coinMoney = 0;
    private collectedCoinCount = 0;
    private quizMoney = 0;
    private coinCollectCount = 0;
    private bagCollectCount = 0;
    private obstacleCollisionCount = 0;
    private gameStartedAt = 0;
    private selectedLane = 1;
    private hasMovedForCurrentQuestion = false;
    private answering = false;
    private contactArmed = true;
    private ended = false;
    private nextCoinAt = 0;
    private bagSpawnCount = 0;
    private bagSpawnTimes: number[] = [];
    private nextBirdAt = 0;
    private answers: AnswerRecord[] = [];
    private comboText!: Phaser.GameObjects.Text;
    private combo = 0;
    private nextTrailAt = 0;
    private reducedMotion = false;
    private readonly pressedMovementCodes = new Set<string>();
    private readonly movementCodes = new Set(['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight', 'KeyW', 'KeyA', 'KeyS', 'KeyD']);

    constructor() {
        super('GameScene');
    }

    preload() {
        const loading = this.createQuizLoadingScreen();
        const onProgress = (value: number) => loading.bar.setDisplaySize(Math.max(1, 316 * value), 14);
        this.load.on('progress', onProgress);
        this.load.once('complete', () => {
            this.load.off('progress', onProgress);
            loading.container.destroy(true);
        });
        this.load.image('morning', '/assets/backgrounds/mor.png');
        this.load.image('evening', '/assets/backgrounds/eve.png');
        this.load.image('night', '/assets/backgrounds/night.png');
        this.load.image('entertainment-background', '/assets/backgrounds/game.png');
        this.load.image('quiz-wan', '/assets/backgrounds/quiz-wan.png');
        for (const avatarId of AVATAR_IDS) {
            const economy = ECONOMY_CHARACTER_FILES[avatarId];
            const parkName = PARK_CHARACTER_NAMES[avatarId];
            this.load.image(`economy-${avatarId}-idle`, `/assets/characters/${economy.idle}`);
            this.load.image(`economy-${avatarId}-correct`, `/assets/characters/${economy.correct}`);
            this.load.image(`park-${avatarId}-idle`, `/assets/characters/park-${parkName}.png`);
            this.load.image(`park-${avatarId}-correct`, `/assets/characters/correct-${parkName}.png`);
            this.load.image(`park-${avatarId}-wrong`, `/assets/characters/wrong-${parkName}.png`);
        }
        this.load.image('player', '/assets/characters/자용님 가자.png');
        this.load.image('happy', '/assets/characters/자용님 정답.png');
        this.load.image('oops', '/assets/characters/자용님 퀴즈.png');
        for (const key of ['quiz-panel', 'quiz-a', 'quiz-b', 'quiz-c', 'game-clear', 'retry', 'invest']) {
            const file = ['quiz-panel', 'game-clear', 'retry', 'invest'].includes(key)
                ? `${key}-category-original` : key;
            this.load.image(key, `/assets/items/${file}.png`);
        }
        this.load.image('entertainment-elements', '/assets/items/7d1a2251-350b-4e66-81b4-21f53e36d907.png');
        for (const key of ['a', 'b', 'c']) this.load.image(`ent-quiz-${key}`, `/assets/items/2quiz-${key}.png`);
        this.load.image('coin', '/assets/items/money.png');
        this.load.image('bird', '/assets/items/bird.png');
        this.load.image('reward', '/assets/items/money-pocket.png');
        this.load.image('economy-result', '/assets/items/result.png');
        this.load.image('economy-retry', '/assets/items/retry.png');
        this.load.image('economy-notes', '/assets/items/note.png');
        this.load.image('economy-category', '/assets/items/category.png');
        this.load.image('economy-invest', '/assets/items/goinginvest.png');
        this.load.image('economy-context', '/assets/items/context.png');
        this.load.image('economy-result-full', '/assets/items/economy-result-popup-blurred-v1.png');
        this.load.image('entertainment-result-full', '/assets/items/entertainment-result-popup-blurred-v1.png');
        this.load.image('economy-result-morning', '/assets/game/result_mor.png');
        this.load.image('economy-result-evening', '/assets/game/result_eve.png');
        this.load.image('economy-result-night', '/assets/game/result_night.png');
        this.load.image('economy-clear-title', '/assets/game/clear.png');
        this.load.image('economy-star-gray', '/assets/game/star_gray.png');
        this.load.image('economy-star-yellow', '/assets/game/star_yellow.png');
    }

    private createQuizLoadingScreen() {
        const container = this.add.container(0, 0).setDepth(200);
        container.add(this.add.rectangle(640, 360, 1280, 720, 0x081638));
        container.add(this.add.circle(640, 165, 320, 0x294aab, 0.3));
        for (const [x, y, radius, color] of [
            [108, 108, 4, 0xffe56f], [242, 214, 3, 0x84ebff], [990, 115, 4, 0xffe56f],
            [1130, 282, 3, 0x84ebff], [158, 510, 3, 0x84ebff], [1054, 540, 4, 0xffe56f]
        ]) container.add(this.add.circle(x, y, radius, color));

        const ticket = this.add.rectangle(640, 350, 560, 400, 0x193778).setStrokeStyle(4, 0xa9efff);
        const inner = this.add.rectangle(640, 350, 530, 370, 0x10285e).setStrokeStyle(2, 0x5b98f4);
        const badge = this.add.circle(640, 250, 43, 0x2b62ce).setStrokeStyle(3, 0xb4f7ff);
        const sparkle = this.add.star(640, 250, 4, 11, 25, 0xffe56f).setStrokeStyle(2, 0xfff7b6);
        const eyebrow = this.add.text(640, 184, 'F L I G H T   Q U I Z', { fontFamily: FONT, fontSize: '17px', color: '#96f1ff' }).setOrigin(0.5);
        const title = this.add.text(640, 330, '게임 세계로 출발해요!', { fontFamily: FONT, fontSize: '33px', color: '#fff3b5', stroke: '#0a1945', strokeThickness: 5 }).setOrigin(0.5);
        const subtitle = this.add.text(640, 385, '퀴즈와 캐릭터를 준비하고 있어요', { fontFamily: FONT, fontSize: '18px', color: '#d7edff' }).setOrigin(0.5);
        const track = this.add.rectangle(640, 462, 330, 22, 0x071535).setStrokeStyle(2, 0x8ce7ff);
        const bar = this.add.rectangle(482, 462, 1, 14, 0x75e8ff).setOrigin(0, 0.5);
        const status = this.add.text(640, 510, 'L O A D I N G . . .', { fontFamily: FONT, fontSize: '15px', color: '#91edff' }).setOrigin(0.5);
        container.add([ticket, inner, badge, sparkle, eyebrow, title, subtitle, track, bar, status]);
        this.tweens.add({ targets: [badge, sparkle], y: '-=7', duration: 650, yoyo: true, repeat: -1, ease: 'Sine.InOut' });
        return { container, bar };
    }

    create() {
        this.resetState();
        trackEvent('game_start', { game_category: this.category });
        for (const key of ['game-clear', 'retry', 'invest']) this.prepareUiTexture(key);
        this.prepareEntertainmentTextures();
        this.prepareCharacterCutouts();
        this.selectPlayerAssets();
        this.createBackground();
        this.createControlsHint();
        this.createPlayer();
        this.createHud();
        this.createChoices();
        void this.beginGameSession();
    }

    private async beginGameSession() {
        if (!getAuthSession()) {
            window.location.href = '/';
            return;
        }

        this.sessionLoading = true;
        this.questionText.setText('문제를 불러오는 중...');
        try {
            const started = await startRunningQuiz(this.category === 'economy' ? 'ECONOMY' : 'ENTERTAINMENT');
            if (!started.questions || started.questions.length !== 5 || started.questions.some(question => question.choices.length !== 3)) {
                throw new Error('게임 문제 형식이 올바르지 않습니다.');
            }
            this.gameSessionId = started.gameSessionId;
            this.activeQuestions = started.questions
                .sort((a, b) => a.questionOrder - b.questionOrder)
                .map(question => ({
                    gameQuizId: question.questionId,
                    questionOrder: question.questionOrder,
                    question: question.question,
                    choices: question.choices.map(choice => choice.content) as [string, string, string],
                    choiceNos: question.choices.map(choice => choice.choiceNo) as [number, number, number],
                    // The server intentionally keeps the answer secret until submission.
                    answer: -1,
                    explanation: '',
                }));
            this.sessionLoading = false;
            this.showQuestion();
        } catch (error) {
            this.sessionLoading = false;
            this.questionText.setText('게임을 시작하지 못했습니다. 다시 시도해 주세요.');
            console.error('Failed to start running quiz session', error);
        }
    }

    update(_time: number, delta: number) {
        if (this.ended || this.answering || this.sessionLoading) return;

        delta = Math.min(delta, 50);
        this.remainingMs = Math.max(0, this.remainingMs - delta);
        this.questionElapsedMs += delta;
        this.updateTimer();
        this.updateFlightTrail();
        if (this.category === 'economy') this.syncTimeBasedBackground();
        this.collectNearbyCoins();
        if (this.remainingMs <= 0) {
            this.finishGame();
            return;
        }
        if (this.questionElapsedMs >= this.questionLimitMs) {
            this.submitAnswer();
            return;
        }

        const directionX = Number(this.cursors.right.isDown || this.wasd.right.isDown || this.pressedMovementCodes.has('ArrowRight') || this.pressedMovementCodes.has('KeyD')) - Number(this.cursors.left.isDown || this.wasd.left.isDown || this.pressedMovementCodes.has('ArrowLeft') || this.pressedMovementCodes.has('KeyA'));
        const directionY = Number(this.cursors.down.isDown || this.wasd.down.isDown || this.pressedMovementCodes.has('ArrowDown') || this.pressedMovementCodes.has('KeyS')) - Number(this.cursors.up.isDown || this.wasd.up.isDown || this.pressedMovementCodes.has('ArrowUp') || this.pressedMovementCodes.has('KeyW'));
        const distance = 440 * delta / 1000 / Math.max(1, Math.hypot(directionX, directionY));
        if (directionX !== 0 || directionY !== 0) this.hasMovedForCurrentQuestion = true;
        const halfWidth = this.player.displayWidth / 2;
        // The character must move into the gate before it can be selected.
        this.player.x = Phaser.Math.Clamp(this.player.x + directionX * distance, halfWidth, PLAYER_RIGHT_EDGE);
        this.player.y = Phaser.Math.Clamp(this.player.y + directionY * distance, this.lanes[0], this.lanes[2]);
        this.player.rotation = directionY * 0.035;
        this.selectedLane = this.lanes.reduce((nearest, laneY, index) =>
            Math.abs(laneY - this.player.y) < Math.abs(this.lanes[nearest] - this.player.y) ? index : nearest, 0);
        this.updateChoiceHighlight();
        this.updateQuestionTimeBar();
        const touchingAnswer = this.isTouchingSelectedAnswer();
        if (!touchingAnswer) this.contactArmed = true;
        if (touchingAnswer && this.contactArmed) {
            this.submitAnswer();
            return;
        }

        const speed = 320;
        this.backgrounds.forEach(background => {
            background.x -= speed * 0.08 * delta / 1000;
            if (background.x <= -640) background.x += 2560;
        });
        this.spawnObjects(speed);
    }

    private isTouchingSelectedAnswer() {
        const choice = this.choices[this.selectedLane];
        if (!choice) return false;

        const answerBounds = new Phaser.Geom.Rectangle(
            choice.container.x - choice.panel.displayWidth / 2,
            choice.container.y - choice.panel.displayHeight / 2,
            choice.panel.displayWidth,
            choice.panel.displayHeight,
        );

        // The player is deliberately kept to the left of the gate centre, so
        // checking only its centre made an answer impossible to select: the
        // player's maximum x (550) is left of a gate's left edge (595).
        // Use the visible middle of the character instead. This matches what
        // players see--touching a gate submits that lane--while ignoring the
        // transparent padding around the character artwork.
        const playerBounds = new Phaser.Geom.Rectangle(
            this.player.x - this.player.displayWidth * 0.35,
            this.player.y - this.player.displayHeight * 0.35,
            this.player.displayWidth * 0.7,
            this.player.displayHeight * 0.7,
        );
        return Phaser.Geom.Intersects.RectangleToRectangle(playerBounds, answerBounds);
    }

    private resetState() {
        this.questionIndex = 0;
        this.contactArmed = true;
        this.remainingMs = GAME_SECONDS * 1000;
        this.questionElapsedMs = 0;
        this.currentBackgroundKey = '';
        this.coinMoney = 0;
        this.collectedCoinCount = 0;
        this.quizMoney = 0;
        this.coinCollectCount = 0;
        this.bagCollectCount = 0;
        this.obstacleCollisionCount = 0;
        this.gameStartedAt = performance.now();
        this.selectedLane = 1;
        this.hasMovedForCurrentQuestion = false;
        this.answering = false;
        this.ended = false;
        this.nextCoinAt = 0;
        this.bagSpawnCount = 0;
        const bagSpawnLimit = Phaser.Math.Between(1, 5);
        this.bagSpawnTimes = Phaser.Utils.Array.Shuffle(
            Array.from({ length: 5 }, (_, index) => Phaser.Math.Between(8000 + index * 10000, 12000 + index * 10000)),
        ).slice(0, bagSpawnLimit).sort((a, b) => a - b);
        this.nextBirdAt = 0;
        this.answers = [];
        this.gameSessionId = null;
        this.sessionLoading = false;
        this.collisionCount = 0;
        this.activeQuestions = QUIZ_CATEGORIES[this.category].questions.map((question, index) => ({
            ...question,
            gameQuizId: undefined,
            questionOrder: index + 1,
            choiceNos: [1, 2, 3],
        }));
        this.combo = 0;
        this.nextTrailAt = 0;
        this.questionBarX = 447;
        this.questionBarWidth = QUESTION_BAR_WIDTH;
        this.reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
        this.progressDots = [];
        this.choices = [];
        this.backgrounds = [];
        this.physics.resume();
    }

    private createBackground() {
        if (this.category === 'entertainment') {
            this.currentBackgroundKey = 'entertainment-background';
            this.backgrounds = [
                this.add.image(640, 360, this.currentBackgroundKey).setDisplaySize(1280, 720),
                this.add.image(1920, 360, this.currentBackgroundKey).setDisplaySize(1280, 720)
            ];
            return;
        }
        const key = this.getTimeBasedBackgroundKey();
        this.currentBackgroundKey = key;
        this.backgrounds = [
            this.add.image(640, 360, key).setDisplaySize(1280, 720),
            this.add.image(1920, 360, key).setDisplaySize(1280, 720)
        ];
    }

    private createControlsHint() {
        this.text(640, 703, '방향키  이동    ·    답안 게이트에 닿아 선택    ·    SPACE / 터치  즉시 선택    ·    ENTER  해설 닫기', 13, '#d4eeff')
            .setOrigin(0.5).setStroke('#102951', 3).setDepth(51);
    }

    private updateFlightTrail() {
        if (this.reducedMotion) return;
        if (this.time.now < this.nextTrailAt) return;
        this.nextTrailAt = this.time.now + 90;
        const trail = this.add.circle(this.player.x - 70, this.player.y + 26, Phaser.Math.Between(3, 7), 0xd5faff, 0.55).setDepth(10);
        this.tweens.add({ targets: trail, x: trail.x - 90, scale: 0.1, alpha: 0, duration: 420,
            onComplete: () => trail.destroy() });
    }

    private getTimeBasedBackgroundKey() {
        const hour = new Date().getHours();
        if (hour >= 9 && hour < 12) return 'morning';
        if (hour >= 12 && hour < 15) return 'evening';
        if (hour >= 15 && hour < 18) return 'night';
        return hour < 9 ? 'morning' : 'night';
    }

    private syncTimeBasedBackground() {
        const nextKey = this.getTimeBasedBackgroundKey();
        if (nextKey === this.currentBackgroundKey) return;
        this.currentBackgroundKey = nextKey;
        this.backgrounds.forEach(background => background.setTexture(nextKey));
    }

    private collectCoin(item: Phaser.Physics.Arcade.Image) {
        if (!item.active) return;
        this.burst(item.x, item.y, 0xffdf65, 16);
        item.destroy();
        this.collectedCoinCount++;
        this.coinMoney += COIN_VALUE;
        this.coinCollectCount++;
        trackEvent('game_item_collect', { game_category: this.category, item_type: 'coin', item_value: COIN_VALUE });
        this.updateMoney();
        this.floatText(this.player.x + 20, this.player.y - 98, '+1,000', '#ffe493');
    }

    private collectBag(item: Phaser.Physics.Arcade.Image) {
        if (!item.active) return;
        this.burst(item.x, item.y, 0xa6ffcf, 18);
        item.destroy();
        this.coinMoney += BAG_VALUE;
        this.bagCollectCount++;
        trackEvent('game_item_collect', { game_category: this.category, item_type: 'money_bag', item_value: BAG_VALUE });
        this.updateMoney();
        this.floatText(this.player.x + 20, this.player.y - 108, '+5,000', '#baffd7');
    }

    private hitBird(item: Phaser.Physics.Arcade.Image) {
        if (!item.active) return;
        this.collisionCount++;
        this.createHitEffect(item.x, item.y);
        item.destroy();
        // Keep the local running total aligned with the server, which applies
        // collision penalties to the final reward rather than only to coins.
        this.coinMoney -= BIRD_PENALTY;
        this.obstacleCollisionCount++;
        trackEvent('game_obstacle_collision', { game_category: this.category, obstacle_type: 'bird' });
        this.updateMoney();
        this.cameras.main.shake(170, 0.004);
        this.floatText(this.player.x + 20, this.player.y - 98, `-${BIRD_PENALTY.toLocaleString()}원`, '#ff9bb0');
    }

    private collectNearbyCoins() {
        if (!this.coins || this.answering || this.ended) return;
        for (const item of this.coins.getChildren() as Phaser.Physics.Arcade.Image[]) {
            if (item.active && this.isTouchingItem(item, 'coin')) {
                this.collectCoin(item);
            }
        }
        for (const item of this.bags.getChildren() as Phaser.Physics.Arcade.Image[]) {
            if (item.active && this.isTouchingItem(item, 'bag')) {
                this.collectBag(item);
            }
        }
        for (const item of this.birds.getChildren() as Phaser.Physics.Arcade.Image[]) {
            if (item.active && this.isTouchingItem(item, 'bird')) {
                this.hitBird(item);
            }
        }
    }

    /** Uses the visible character footprint for the amusement-game collectibles. */
    private isTouchingItem(item: Phaser.Physics.Arcade.Image, type: 'coin' | 'bag' | 'bird') {
        const economyRadius = type === 'coin' ? 92 : 98;
        // The park character artwork has much more transparent padding than the
        // economy character. A smaller radius prevents invisible early pickups.
        const entertainmentRadius = type === 'coin' ? 64 : 68;
        const radius = this.category === 'entertainment' ? entertainmentRadius : economyRadius;
        return Phaser.Math.Distance.Between(this.player.x, this.player.y, item.x, item.y) < radius;
    }

    private selectPlayerAssets() {
        const storedAvatar = window.localStorage.getItem('profileAvatarId');
        const avatarId: AvatarId = AVATAR_IDS.includes(storedAvatar as AvatarId) ? storedAvatar as AvatarId : 'h';
        if (this.category === 'entertainment') {
            this.playerKeys = {
                idle: `park-${avatarId}-idle-cutout`,
                correct: `park-${avatarId}-correct-cutout`,
                wrong: `park-${avatarId}-wrong-cutout`,
            };
            return;
        }
        this.playerKeys = {
            idle: `economy-${avatarId}-idle-cutout`,
            correct: `economy-${avatarId}-correct-cutout`,
            wrong: `economy-${avatarId}-idle-cutout`,
        };
    }

    private prepareCharacterCutouts() {
        const keys = AVATAR_IDS.flatMap(avatarId => [
            `economy-${avatarId}-idle`, `economy-${avatarId}-correct`,
            `park-${avatarId}-idle`, `park-${avatarId}-correct`, `park-${avatarId}-wrong`,
        ]);
        for (const key of keys) {
            const cutoutKey = `${key}-cutout`;
            if (this.textures.exists(cutoutKey)) continue;
            const source = this.textures.get(key).getSourceImage() as HTMLImageElement;
            const canvas = this.textures.createCanvas(cutoutKey, source.width, source.height)!;
            canvas.context.drawImage(source, 0, 0);
            const pixels = canvas.context.getImageData(0, 0, source.width, source.height);
            const visited = new Uint8Array(source.width * source.height);
            const queue: number[] = [];
            const isBackground = (index: number) => {
                const offset = index * 4;
                const red = pixels.data[offset];
                const green = pixels.data[offset + 1];
                const blue = pixels.data[offset + 2];
                return pixels.data[offset + 3] > 0 && Math.max(red, green, blue) - Math.min(red, green, blue) < 24 && Math.min(red, green, blue) > 145;
            };
            const visit = (index: number) => {
                if (visited[index]) return;
                visited[index] = 1;
                if (!isBackground(index)) return;
                pixels.data[index * 4 + 3] = 0;
                queue.push(index);
            };
            for (let x = 0; x < source.width; x++) { visit(x); visit((source.height - 1) * source.width + x); }
            for (let y = 0; y < source.height; y++) { visit(y * source.width); visit(y * source.width + source.width - 1); }
            for (let cursor = 0; cursor < queue.length; cursor++) {
                const index = queue[cursor];
                if (index % source.width > 0) visit(index - 1);
                if (index % source.width < source.width - 1) visit(index + 1);
                if (index >= source.width) visit(index - source.width);
                if (index < source.width * (source.height - 1)) visit(index + source.width);
            }
            canvas.context.putImageData(pixels, 0, 0);
            canvas.refresh();
        }
    }

    private createPlayer() {
        this.coins = this.physics.add.group();
        this.bags = this.physics.add.group();
        this.birds = this.physics.add.group();
        this.player = this.physics.add.image(PLAYER_START_X, this.lanes[1], this.playerKeys.idle).setDisplaySize(210, 200).setDepth(40);
        this.player.body!.setSize(450, 280).setOffset(140, 360);

        this.physics.add.overlap(this.player, this.coins, (_player, coin) => {
            const item = coin as Phaser.Physics.Arcade.Image;
            if (this.answering || this.ended || !this.isTouchingItem(item, 'coin')) return;
            this.collectCoin(item);
        });

        this.physics.add.overlap(this.player, this.bags, (_player, bag) => {
            const item = bag as Phaser.Physics.Arcade.Image;
            if (this.answering || this.ended || !this.isTouchingItem(item, 'bag')) return;
            this.collectBag(item);
        });

        this.physics.add.overlap(this.player, this.birds, (_player, bird) => {
            const item = bird as Phaser.Physics.Arcade.Image;
            if (this.answering || this.ended || !this.isTouchingItem(item, 'bird')) return;
            this.hitBird(item);
        });

        this.cursors = this.input.keyboard!.createCursorKeys();
        this.wasd = this.input.keyboard!.addKeys({
            up: Phaser.Input.Keyboard.KeyCodes.W, down: Phaser.Input.Keyboard.KeyCodes.S,
            left: Phaser.Input.Keyboard.KeyCodes.A, right: Phaser.Input.Keyboard.KeyCodes.D
        }) as typeof this.wasd;
        this.input.keyboard!.addCapture(['UP', 'DOWN', 'LEFT', 'RIGHT', 'W', 'A', 'S', 'D', 'SPACE', 'ENTER']);
        this.input.keyboard!.on('keydown-SPACE', () => {
            if (this.isTouchingSelectedAnswer()) this.submitAnswer();
        });
        const onKeyDown = (event: KeyboardEvent) => {
            if (!this.movementCodes.has(event.code)) return;
            this.pressedMovementCodes.add(event.code);
            event.preventDefault();
        };
        const onKeyUp = (event: KeyboardEvent) => this.pressedMovementCodes.delete(event.code);
        const clearPressedKeys = () => this.pressedMovementCodes.clear();
        window.addEventListener('keydown', onKeyDown);
        window.addEventListener('keyup', onKeyUp);
        window.addEventListener('blur', clearPressedKeys);
        this.events.once('shutdown', () => this.input.keyboard?.removeAllListeners());
        this.events.once('shutdown', () => {
            window.removeEventListener('keydown', onKeyDown);
            window.removeEventListener('keyup', onKeyUp);
            window.removeEventListener('blur', clearPressedKeys);
            clearPressedKeys();
        });
    }

    private createHud() {
        const entertainment = this.category === 'entertainment';
        // This is a Phaser input object, just like EXIT. It stays above the
        // canvas and cannot be blocked by a React/HTML overlay.
        const backLabel = this.text(42, 43, '<', 38, '#75efff').setOrigin(0.5).setDepth(53)
            .setStroke('#102951', 5);
        const backHitbox = this.add.rectangle(42, 43, 76, 62, 0xffffff, 0)
            .setDepth(54).setInteractive({ useHandCursor: true });
        backHitbox.on('pointerdown', () => this.scene.start('CategoryScene'));
        backHitbox.on('pointerover', () => backLabel.setScale(1.12));
        backHitbox.on('pointerout', () => backLabel.setScale(1));

        this.comboText = this.text(170, 94, 'READY', 20, '#ffe493').setStroke('#102951', 4).setDepth(51).setVisible(false);
        if (entertainment) {
            this.createEntertainmentFrame(640, 43, 220, 62);
            this.add.image(529, 43, 'ent-clock').setDisplaySize(55, 48).setDepth(51);
        } else this.createHudFrame(640, 43, 220, 62);
        this.text(570, 43, 'TIME', 15, '#a9dbff').setDepth(51);
        this.timerText = this.text(672, 43, '01:00', 30).setOrigin(0.5).setStroke('#102951', 4).setDepth(51);

        // Use one clean coin-pouch asset in the HUD; the entertainment atlas crop included stray neighboring pixels.
        this.add.image(126, 54, 'reward').setDisplaySize(76, 76).setDepth(51);
        this.moneyText = this.text(173, 54, '0원', 32, '#fff4a7').setStroke('#102951', 7).setDepth(51);

        this.createQuizPanel(entertainment ? 'ent-quiz-panel' : 'quiz-panel', 640, 150, 660, 150).setDepth(50);
        this.questionText = this.text(640, 156, '', 22, '#ffffff').setOrigin(0.5).setAlign('center').setDepth(51);

        if (entertainment) {
            this.add.image(640, 199, 'ent-timer-bar').setDisplaySize(414, 42).setDepth(50);
            this.questionBarX = 480;
            this.questionBarWidth = 268;
        } else this.createHudFrame(640, 199, 414, 28);
        this.add.rectangle(this.questionBarX, 199, this.questionBarWidth, 10, entertainment ? 0x4d2a66 : 0x030d28).setOrigin(0, 0.5).setDepth(51);
        this.questionTimeBar = this.add.rectangle(this.questionBarX, 199, this.questionBarWidth, 10, entertainment ? 0xed89c7 : 0x78ef9f).setOrigin(0, 0.5).setDepth(52);
        this.questionTimeText = this.text(797, 199, '10.0초', 14, '#ffffff').setOrigin(0.5).setDepth(52);

        if (entertainment) this.createEntertainmentFrame(930, 43, 300, 44);
        else this.createHudFrame(930, 43, 300, 44);
        this.text(798, 43, '진행', 15, '#a9dbff').setDepth(51);
        for (let i = 0; i < this.questions.length; i++) {
            this.progressDots.push(this.add.circle(862 + i * 27, 43, 8, 0x091445).setStrokeStyle(2, 0x8da0ff).setDepth(51));
        }
        this.progressText = this.text(1062, 43, `01/${this.questions.length.toString().padStart(2, '0')}`, 18)
            .setOrigin(1, 0.5).setDepth(51);

        // Exit shares the exact HUD frame and baseline used by the timer/progress controls.
        const exitFrame = entertainment
            ? this.createEntertainmentFrame(1190, 43, 100, 44)
            : this.createHudFrame(1190, 43, 100, 44);
        const exitLabel = this.text(1190, 43, 'EXIT', 14, entertainment ? '#fff2fa' : '#dffaff').setOrigin(0.5).setDepth(51);
        const exitHitbox = this.add.rectangle(1190, 43, 100, 44, 0xffffff, 0)
            .setDepth(52).setInteractive({ useHandCursor: true });
        exitHitbox.on('pointerdown', () => this.scene.start('CategoryScene'));
        exitHitbox.on('pointerover', () => { exitFrame.setAlpha(0.78); exitLabel.setScale(1.05); });
        exitHitbox.on('pointerout', () => { exitFrame.setAlpha(1); exitLabel.setScale(1); });
    }

    private prepareUiTexture(key: string) {
        if (this.textures.exists(`${key}-ui`)) return;
        const source = this.textures.get(key).getSourceImage() as HTMLImageElement;
        const texture = this.textures.createCanvas(`${key}-ui`, source.width, source.height)!;
        const context = texture.context;
        context.drawImage(source, 0, 0);
        const pixels = context.getImageData(0, 0, source.width, source.height);
        const visited = new Uint8Array(source.width * source.height);
        const queue: number[] = [];
        const visit = (index: number) => {
            if (visited[index]) return;
            visited[index] = 1;
            const offset = index * 4;
            if (Math.min(pixels.data[offset], pixels.data[offset + 1], pixels.data[offset + 2]) < 225) return;
            pixels.data[offset + 3] = 0;
            queue.push(index);
        };
        for (let x = 0; x < source.width; x++) { visit(x); visit((source.height - 1) * source.width + x); }
        for (let y = 0; y < source.height; y++) { visit(y * source.width); visit(y * source.width + source.width - 1); }
        for (let cursor = 0; cursor < queue.length; cursor++) {
            const index = queue[cursor];
            if (index % source.width > 0) visit(index - 1);
            if (index % source.width < source.width - 1) visit(index + 1);
            if (index >= source.width) visit(index - source.width);
            if (index < source.width * (source.height - 1)) visit(index + source.width);
        }
        context.putImageData(pixels, 0, 0);
        texture.refresh();
    }

    private prepareEntertainmentTextures() {
        if (this.textures.exists('ent-quiz-panel')) return;
        const source = this.textures.get('entertainment-elements').getSourceImage() as HTMLImageElement;
        // The newly supplied entertainment atlas contains the marquee panel at this exact crop.
        const texture = this.textures.createCanvas('ent-quiz-panel', 540, 252)!;
        texture.context.drawImage(source, 828, 25, 540, 252, 0, 0, 540, 252);
        texture.refresh();
        this.createEntertainmentCrop('ent-clock', source, 1368, 8, 160, 130);
        this.createEntertainmentCrop('ent-moneybag', source, 1368, 135, 168, 135);
        this.createEntertainmentCrop('ent-timer-bar', source, 842, 282, 510, 76, true);
    }

    private createEntertainmentCrop(key: string, source: HTMLImageElement, x: number, y: number, width: number, height: number, emptyGauge = false) {
        const texture = this.textures.createCanvas(key, width, height)!;
        texture.context.drawImage(source, x, y, width, height, 0, 0, width, height);
        if (emptyGauge) {
            // Preserve the supplied frame and stars, but clear its pre-filled bar for live progress.
            texture.context.fillStyle = '#4d2a66';
            texture.context.fillRect(58, 21, 332, 29);
        }
        texture.refresh();
    }

    private createHudFrame(x: number, y: number, width: number, height: number) {
        const frame = this.add.graphics().setPosition(x - width / 2, y - height / 2).setDepth(50);
        const bevel = Math.min(10, height / 4);
        const outline = [[bevel, 0], [width - bevel, 0], [width, bevel], [width, height - bevel],
            [width - bevel, height], [bevel, height], [0, height - bevel], [0, bevel]]
            .map(([pointX, pointY]) => new Phaser.Math.Vector2(pointX, pointY));
        frame.fillStyle(0x08234c, 0.98).fillPoints(outline, true);
        frame.lineStyle(5, 0x173c65).strokePoints(outline, true);
        frame.lineStyle(2, 0xa9d5f4).strokePoints(outline, true);
        frame.lineStyle(4, 0xffb52e);
        frame.lineBetween(0, bevel, bevel, 0);
        frame.lineBetween(width - bevel, height, width, height - bevel);
        return frame;
    }

    private createEntertainmentFrame(x: number, y: number, width: number, height: number) {
        const frame = this.add.graphics().setPosition(x - width / 2, y - height / 2).setDepth(50);
        frame.fillStyle(0x75445f, 0.98).fillRoundedRect(0, 0, width, height, 20);
        frame.lineStyle(6, 0xff9dcc).strokeRoundedRect(0, 0, width, height, 20);
        frame.lineStyle(2, 0xffd1e6).strokeRoundedRect(7, 7, width - 14, height - 14, 15);
        return frame;
    }

    private createPopupFrame(x: number, y: number, width: number, height: number) {
        return this.category === 'entertainment'
            ? this.createEntertainmentFrame(x, y, width, height)
            : this.createHudFrame(x, y, width, height);
    }

    // Stretch only the plain strips beside the center decoration, preserving
    // the title/letter, outer frame and cloud proportions at every panel width.
    private createQuizPanel(key: string, x: number, y: number, width: number, height: number) {
        // The new entertainment answer assets already have the final panel shape.
        // Scale uniformly; B has a slightly shorter source image and looked stretched
        // when it was forced into the A/C height.
        if (key === 'ent-quiz-a' || key === 'ent-quiz-b' || key === 'ent-quiz-c') {
            const source = this.textures.get(key).getSourceImage() as HTMLImageElement;
            return this.add.image(x, y, key).setDisplaySize(width, width * source.height / source.width);
        }
        const textureKey = `${key}-${width}-${height}`;
        if (!this.textures.exists(textureKey)) {
            const source = this.textures.get(key).getSourceImage() as HTMLImageElement;
            const targetWidth = Math.round(width * source.height / height);
            const texture = this.textures.createCanvas(textureKey, targetWidth, source.height)!;
            const cuts = key.endsWith('quiz-panel') ? [0, 0.23, 0.24, 0.73, 0.74, 1] : [0, 0.28, 0.30, 0.71, 0.73, 1];
            const edges = cuts.map(cut => Math.round(cut * source.width));
            const extra = targetWidth - source.width;
            let targetX = 0;
            for (let part = 0; part < edges.length - 1; part++) {
                const sourceWidth = edges[part + 1] - edges[part];
                const partWidth = sourceWidth + (part === 1 ? Math.floor(extra / 2) : part === 3 ? Math.ceil(extra / 2) : 0);
                texture.context.drawImage(source, edges[part], 0, sourceWidth, source.height,
                    targetX, 0, partWidth, source.height);
                targetX += partWidth;
            }
            texture.refresh();
        }
        return this.add.image(x, y, textureKey).setDisplaySize(width, height);
    }

    private fitQuizText(label: Phaser.GameObjects.Text, value: string, width: number, height: number, fontSize: number) {
        label.setText(value).setFontSize(fontSize).setScale(1).setWordWrapWidth(width, true).setLineSpacing(3);
        while (label.height > height && fontSize > 16) {
            label.setFontSize(--fontSize);
        }
        // Keep unusually long content inside its safe area without clipping.
        label.setScale(Math.min(1, width / Math.max(1, label.width), height / Math.max(1, label.height)));
    }

    private createScrollableResultRows(content: Phaser.GameObjects.Container, answers: AnswerRecord[]) {
        const viewportX = 375;
        const viewportWidth = 520;
        const rowStartY = 478;
        const rowHeight = 23;
        const rows = this.add.container(0, 0).setVisible(false);
        const labels = this.add.container(0, 0);
        const questionLabels: Array<{ label: Phaser.GameObjects.Text; width: number; value: string }> = [];
        let widestLabel = viewportWidth;

        answers.forEach((answer, index) => {
            const rowY = rowStartY + index * rowHeight;
            if (index % 2 === 1) rows.add(this.add.rectangle(640, rowY, 560, 21, 0xeaf3ff, 0.85));
            const value = `${index + 1}. ${answer.question}`;
            const questionLabel = this.text(viewportX, rowY, value, 13, '#173571');
            widestLabel = Math.max(widestLabel, questionLabel.width);
            questionLabels.push({ label: questionLabel, width: questionLabel.width, value });
            questionLabel.setFixedSize(viewportWidth, rowHeight).setAlign('left');
            labels.add(questionLabel);
        });
        rows.add(labels);

        const maxScroll = Math.max(0, widestLabel - viewportWidth);
        if (maxScroll > 0) {
            const trackWidth = viewportWidth;
            const trackLeft = viewportX;
            const trackY = rowStartY + Math.max(0, answers.length - 1) * rowHeight + 18;
            const thumbWidth = Phaser.Math.Clamp(trackWidth * viewportWidth / widestLabel, 70, trackWidth);
            const track = this.add.rectangle(640, trackY, trackWidth, 7, 0x70809a, 0.3)
                .setInteractive({ useHandCursor: true });
            const thumb = this.add.rectangle(trackLeft + thumbWidth / 2, trackY, thumbWidth, 11, 0x7c8798, 0.9)
                .setInteractive({ useHandCursor: true });
            const dragArea = this.add.rectangle(640, rowStartY + (answers.length - 1) * rowHeight / 2,
                viewportWidth, Math.max(rowHeight, answers.length * rowHeight), 0xffffff, 0.001)
                .setInteractive({ useHandCursor: true });
            rows.add([track, thumb, dragArea]);

            let scrollOffset = 0;
            const updateScroll = (nextOffset: number) => {
                scrollOffset = Phaser.Math.Clamp(nextOffset, 0, maxScroll);
                questionLabels.forEach(({ label, width, value }) => {
                    const startIndex = Math.floor((scrollOffset / Math.max(1, width)) * value.length);
                    label.setText(value.slice(startIndex));
                });
                const thumbTravel = trackWidth - thumbWidth;
                thumb.setX(trackLeft + thumbWidth / 2 + (scrollOffset / maxScroll) * thumbTravel);
            };
            updateScroll(0);

            track.on('pointerdown', (pointer: Phaser.Input.Pointer) => {
                const ratio = Phaser.Math.Clamp((pointer.x - trackLeft) / trackWidth, 0, 1);
                updateScroll(ratio * maxScroll);
            });
            this.input.setDraggable(thumb);
            thumb.on('drag', (_pointer: Phaser.Input.Pointer, dragX: number) => {
                const minX = trackLeft + thumbWidth / 2;
                const maxX = trackLeft + trackWidth - thumbWidth / 2;
                const nextX = Phaser.Math.Clamp(dragX, minX, maxX);
                updateScroll(((nextX - minX) / Math.max(1, maxX - minX)) * maxScroll);
            });

            let dragStartX = 0;
            let dragStartOffset = 0;
            this.input.setDraggable(dragArea);
            dragArea.on('dragstart', (pointer: Phaser.Input.Pointer) => {
                dragStartX = pointer.x;
                dragStartOffset = scrollOffset;
            });
            dragArea.on('drag', (pointer: Phaser.Input.Pointer) => {
                updateScroll(dragStartOffset + dragStartX - pointer.x);
            });
        }

        content.add(rows);
        return { rows, scrollHeight: maxScroll > 0 ? 18 : 0 };
    }

    private createResultActionButtons(content: Phaser.GameObjects.Container, actions: Array<{
        label: string;
        action: () => void;
    }>) {
        const positions = [370, 550, 730, 910];
        return actions.map(({ label, action }, index) => {
            const x = positions[index];
            const button = this.add.rectangle(x, 510, 160, 46, 0x3f6fd7)
                .setStrokeStyle(3, 0x214da9)
                .setInteractive({ useHandCursor: true });
            const buttonLabel = this.text(x, 510, label, 15, '#ffffff').setOrigin(0.5);
            button.on('pointerdown', action);
            button.on('pointerover', () => {
                button.setFillStyle(0xffd43b).setStrokeStyle(3, 0xf09a21);
                buttonLabel.setColor('#102d71');
            });
            button.on('pointerout', () => {
                button.setFillStyle(0x3f6fd7).setStrokeStyle(3, 0x214da9);
                buttonLabel.setColor('#ffffff');
            });
            content.add([button, buttonLabel]);
            return { button, label: buttonLabel };
        });
    }

    private fitEconomyChoiceText(label: Phaser.GameObjects.Text, value: string, width: number) {
        const height = 38;
        const minimumFontSize = 15;
        const compactValue = value.replace(/\s+/g, ' ').trim();
        let fontSize = 16;
        const render = () => label.setText(compactValue)
            .setFontSize(fontSize).setScale(1).setWordWrapWidth(width, true).setLineSpacing(0);

        render();
        while (label.height > height && fontSize > minimumFontSize) {
            fontSize--;
            render();
        }
    }

    private createChoices() {
        this.choices = [];
        const entertainment = this.category === 'entertainment';
        const choiceWidth = entertainment ? 360 : CHOICE_WIDTH;
        const choiceHeight = entertainment ? 82 : 132;
        for (let index = 0; index < 3; index++) {
            const panelKey = this.category === 'entertainment' ? `ent-quiz-${'abc'[index]}` : `quiz-${'abc'[index]}`;
            const panel = this.createQuizPanel(panelKey, 0, 0, choiceWidth, choiceHeight);
            const feedback = this.add.rectangle(0, 7, 410, 58).setFillStyle(0xffffff, 0).setVisible(false);
            // Economy answer art has a compact white writing plate in its middle.
            // Keep text inside that plate instead of using the full illustrated gate width.
            // Entertainment gates have a large circular badge on the left.
            // Keep answer copy in the rectangular writing area to its right.
            // The writable area of the entertainment artwork is offset right of
            // the badge. Keep the *text object's* centre at that area centre;
            // fixed-size Text otherwise pins short answers to its top edge.
            const label = this.text(entertainment ? 26 : 0, entertainment ? -4 : 8, '', this.category === 'economy' ? 16 : 18, '#10164a')
                .setOrigin(0.5)
                .setAlign('center');
            // The supplied amusement-park gates leave the circular badge blank.
            // Fill it with the matching A/B/C marker rather than placing it over the answer copy.
            const badge = entertainment
                ? this.text(-118, -5, 'ABC'[index], 22, '#fff7ff')
                    .setOrigin(0.5).setStroke('#8e205e', 4)
                : undefined;
            const children = badge ? [panel, feedback, label, badge] : [panel, feedback, label];
            const container = this.add.container(CHOICE_X, this.lanes[index], children).setDepth(35);
            // Answers are selected only when the character reaches a gate.
            // Do not make choice panels interactive: a mouse click must not
            // change lanes or submit an answer during gameplay.
            container.setSize(choiceWidth, choiceHeight);
            this.choices.push({ container, panel, feedback, label });
        }
    }

    private showQuestion() {
        const question = this.questions[this.questionIndex];
        this.questionElapsedMs = 0;
        this.hasMovedForCurrentQuestion = false;
        this.fitQuizText(this.questionText, question.question, 570, 58, 22);
        this.progressText.setText(`${(this.questionIndex + 1).toString().padStart(2, '0')}/${this.questions.length.toString().padStart(2, '0')}`);
        const economy = this.category === 'economy';
        const longestChoice = Math.max(...question.choices.map(choice => choice.replace(/\s+/g, '').length));
        const choiceWidth = economy ? Phaser.Math.Clamp(500 + Math.max(0, longestChoice - 26) * 13, 500, 700) : CHOICE_WIDTH;
        // The nine-slice gate stretches its white centre almost edge-to-edge.
        // Reserve only the frame and arrow margins so Korean text uses the full available line.
        const answerTextWidth = choiceWidth - 145;
        question.choices.forEach((choice, index) => {
            const row = this.choices[index];
            if (economy) {
                row.panel.setDisplaySize(choiceWidth, 132);
                row.container.setSize(choiceWidth, 132);
                this.fitEconomyChoiceText(row.label, choice, answerTextWidth);
            }
            else this.fitQuizText(this.choices[index].label, choice, 220, 42, 17);
            const container = row.container;
            container.x = CHOICE_X;
        });
        this.updateChoiceHighlight();
        this.updateQuestionTimeBar();
    }

    private updateChoiceHighlight() {
        this.choices.forEach((choice, index) => {
            const active = this.hasMovedForCurrentQuestion && index === this.selectedLane;
            // Keep only the occupied lane fully visible; the other gates recede
            // instead of using a rectangular selection frame over the artwork.
            choice.container.setAlpha(!this.hasMovedForCurrentQuestion || active ? 1 : 0.88);
            choice.container.setScale(active ? 1.035 : 1);
            choice.feedback
                .setVisible(false)
                .setAlpha(1);
        });
    }

    private updateQuestionTimeBar() {
        const remaining = Math.max(0, this.questionLimitMs - this.questionElapsedMs);
        const ratio = remaining / this.questionLimitMs;
        this.questionTimeBar.setDisplaySize(Math.max(0.01, this.questionBarWidth * ratio), 10);
        const entertainment = this.category === 'entertainment';
        this.questionTimeBar.setFillStyle(entertainment ? (ratio < 0.3 ? 0xe9649e : 0xed89c7) : (ratio < 0.3 ? 0xff5f78 : ratio < 0.55 ? 0xffd45f : 0x78ef9f), 1);
        this.questionTimeText.setText(`${(remaining / 1000).toFixed(1)}초`);
    }

    private async submitAnswer() {
        if (this.answering || this.ended) return;
        this.answering = true;
        this.contactArmed = false;
        this.physics.pause();

        const question = this.questions[this.questionIndex];
        const selectedChoiceNo = question.choiceNos[this.selectedLane];
        let isCorrect = this.selectedLane === question.answer;
        let correct = question.choices[question.answer];
        let explanation = question.explanation;
        if (this.gameSessionId !== null && question.gameQuizId !== undefined) {
            try {
                const submitted = await submitRunningQuizAnswer(this.gameSessionId, {
                    gameQuizId: question.gameQuizId,
                    questionOrder: question.questionOrder,
                    selectedChoiceNo,
                });
                isCorrect = submitted.isCorrect;
                correct = submitted.correctChoice;
                explanation = submitted.explanation;
                // The started session intentionally does not expose an answer.
                // Store the server-verified choice index once it is returned so
                // answer feedback and the explanation popup can render it.
                const correctAnswerIndex = question.choiceNos.indexOf(submitted.correctChoiceNo);
                if (correctAnswerIndex !== -1) {
                    question.answer = correctAnswerIndex;
                }
            } catch (error) {
                this.answering = false;
                this.contactArmed = true;
                this.physics.resume();
                this.questionText.setText('답안 전송에 실패했습니다. 다시 선택해 주세요.');
                console.error('Failed to submit running quiz answer', error);
                return;
            }
        }
        trackEvent('game_quiz_answer', {
            game_category: this.category,
            question_number: this.questionIndex + 1,
            is_correct: isCorrect,
            response_time_seconds: Number((this.questionElapsedMs / 1000).toFixed(1)),
        });
        const target = this.choices[this.selectedLane];
        this.answers.push({
            gameQuizId: question.gameQuizId,
            questionOrder: question.questionOrder,
            selectedChoiceNo,
            question: question.question,
            explanation,
            correct,
            selected: question.choices[this.selectedLane],
            isCorrect
        });

        this.choices.forEach((choice, index) => {
            const isAnswer = index === question.answer;
            const isSelected = index === this.selectedLane;
            const feedbackColor = this.category === 'entertainment'
                ? (isAnswer ? 0xcf7fda : 0xa84d9f)
                : (isAnswer ? 0x20d653 : 0xff5f78);
            // The answer gate artwork already communicates selection; avoid drawing a distracting green/red line over it.
            choice.feedback.setVisible(false).setStrokeStyle(3, feedbackColor);
            choice.container.setAlpha(isAnswer || isSelected ? 1 : 0.48);
        });

        const color = isCorrect ? 0x8affdd : 0xff8aa3;
        this.progressDots[this.questionIndex].setFillStyle(isCorrect ? 0x20d653 : 0xff5f78);
        this.player.setTexture(isCorrect ? this.playerKeys.correct : this.playerKeys.wrong).setDisplaySize(195, 198).setRotation(0);
        const ring = this.add.circle(this.player.x, this.player.y, 48)
            .setStrokeStyle(5, color).setDepth(30);
        this.tweens.add({
            targets: ring, scale: 2, alpha: 0, duration: 480, ease: 'Cubic.Out',
            onComplete: () => ring.destroy()
        });
        this.burst(this.player.x, this.player.y, color, 20);
        this.tweens.add({
            targets: target.feedback, alpha: 0.25, duration: 140, yoyo: true, repeat: 2
        });
        this.tweens.add({
            targets: this.player, angle: isCorrect ? -6 : 6,
            duration: 90, yoyo: true, repeat: isCorrect ? 1 : 2,
            onComplete: () => this.player.setRotation(0)
        });
        if (isCorrect) {
            this.combo++;
            this.comboText.setText(this.combo > 1 ? `${this.combo} COMBO!` : 'NICE!');
            if (!this.reducedMotion) {
                this.tweens.add({ targets: this.player, x: 1120, y: this.lanes[this.selectedLane],
                    duration: 580, ease: 'Cubic.InOut',
                    onComplete: () => this.burst(1120, this.player.y, 0xffe493, 24) });
                this.tweens.add({ targets: target.container, alpha: 0.15, duration: 500 });
            }
            this.quizMoney += QUIZ_VALUE;
            this.updateMoney();
            this.floatText(this.player.x, this.player.y - 100, '정답 +50,000', '#a4ffda');
            this.continueAfterFeedback(900);
        } else {
            this.combo = 0;
            this.comboText.setText('TRY AGAIN');
            this.floatText(this.player.x, this.player.y - 100, '오답', '#ff9bb0');
            this.showExplanation(explanation);
        }
    }

    private continueAfterFeedback(delay: number) {
        this.time.delayedCall(delay, () => {
            this.advanceToNextQuestion();
        });
    }

    private advanceToNextQuestion() {
        this.questionIndex++;
        if (this.questionIndex >= this.questions.length) {
            this.finishGame();
            return;
        }
        this.player.setTexture(this.playerKeys.idle).setDisplaySize(210, 200).setRotation(0).clearTint();
        // Reset both the visual position and Arcade body before rearming contact.
        this.player.setPosition(PLAYER_START_X, this.lanes[1]);
        this.player.body!.reset(PLAYER_START_X, this.lanes[1]);
        this.selectedLane = 1;
        this.contactArmed = true;
        for (const group of [this.coins, this.bags, this.birds]) {
            group.getChildren().slice().forEach(item => {
                if ((item as Phaser.Physics.Arcade.Image).x < PLAYER_START_X + 180) item.destroy();
            });
        }
        this.answering = false;
        this.physics.resume();
        this.showQuestion();
    }

    private showExplanation(explanation: string) {
        const box = this.add.container(0, 0).setDepth(80);
        box.add(this.add.rectangle(640, 360, 1280, 720, 0x020b24, 0.65).setInteractive());
        box.add(this.createPopupFrame(640, 360, 700, 250));
        box.add(this.createPopupFrame(640, 244, 210, 44));
        box.add(this.text(640, 244, '정답 해설', 23, '#ffe777').setOrigin(0.5));
        const answer = this.questions[this.questionIndex];
        const heading = this.text(640, 300, '', 20, '#a4ffda').setOrigin(0.5).setAlign('center');
        this.fitQuizText(heading, `정답 ${'ABC'[answer.answer]} · ${answer.choices[answer.answer]}`, 610, 48, 20);
        box.add(heading);
        const body = this.text(640, 365, '', 21, this.category === 'entertainment' ? '#f7eaff' : '#ffffff').setOrigin(0.5).setAlign('center');
        this.fitQuizText(body, explanation, 600, 76, 21);
        box.add(body);
        box.add(this.createPopupFrame(640, 445, 180, 42));
        box.add(this.text(640, 445, '계속하기 ↵ Enter', 17, '#ffe777').setOrigin(0.5));
        const next = this.add.rectangle(640, 445, 180, 42, 0xffffff, 0).setInteractive({ useHandCursor: true });
        box.add(next);
        let dismissed = false;
        const onEnter = (event: KeyboardEvent) => {
            if (!event.repeat) resume();
        };
        const resume = () => {
            if (dismissed || this.ended) return;
            dismissed = true;
            this.input.keyboard?.off('keydown-ENTER', onEnter);
            box.destroy(true);
            this.continueAfterFeedback(120);
        };
        next.once('pointerdown', resume);
        this.input.keyboard?.on('keydown-ENTER', onEnter);
    }

    private spawnObjects(speed: number) {
        if (this.time.now >= this.nextCoinAt) {
            const coin = this.coins.create(1360, this.pickSpawnLane(), 'coin') as Phaser.Physics.Arcade.Image;
            coin.setDisplaySize(80, 80).setDepth(15);
            coin.body!.setCircle(112, 50, 50);
            this.nextCoinAt = this.time.now + Phaser.Math.Between(1500, 2200);
        }
        const activeElapsedMs = GAME_SECONDS * 1000 - this.remainingMs;
        if (this.bagSpawnCount < this.bagSpawnTimes.length && activeElapsedMs >= this.bagSpawnTimes[this.bagSpawnCount]) {
            const bag = this.bags.create(1480, this.pickSpawnLane(), 'reward') as Phaser.Physics.Arcade.Image;
            bag.setDisplaySize(72, 72).setDepth(15);
            bag.body!.setSize(820, 780).setOffset(220, 260);
            this.bagSpawnCount++;
        }
        if (this.time.now >= this.nextBirdAt) {
            const bird = this.birds.create(1600, this.pickSpawnLane(), 'bird') as Phaser.Physics.Arcade.Image;
            bird.setDisplaySize(96, 74).setFlipX(true).setDepth(16);
            bird.body!.setSize(850, 600).setOffset(300, 250);
            this.nextBirdAt = this.time.now + Phaser.Math.Between(BIRD_SPAWN_MIN_MS, BIRD_SPAWN_MAX_MS);
        }
        [...this.coins.getChildren(), ...this.bags.getChildren(), ...this.birds.getChildren()].forEach(item => {
            const sprite = item as Phaser.Physics.Arcade.Image;
            sprite.setVelocityX(-speed);
            if (sprite.x < -100) sprite.destroy();
        });
    }

    private pickSpawnLane() {
        const occupied = [...this.coins.getChildren(), ...this.bags.getChildren(), ...this.birds.getChildren()]
            .filter(item => (item as Phaser.Physics.Arcade.Image).x > 1180)
            .map(item => (item as Phaser.Physics.Arcade.Image).y);
        const available = this.lanes.filter(lane => !occupied.some(y => Math.abs(y - lane) < 72));
        return Phaser.Utils.Array.GetRandom(available.length ? available : this.lanes);
    }

    private updateTimer() {
        const seconds = Math.ceil(this.remainingMs / 1000);
        this.timerText.setText(`${Math.floor(seconds / 60).toString().padStart(2, '0')}:${(seconds % 60).toString().padStart(2, '0')}`);
    }

    private updateMoney() {
        this.moneyText.setText(`${(this.coinMoney + this.quizMoney).toLocaleString()}원`);
        // A collision can create a pending penalty before the player has any
        // earnings. Keep the HUD at zero instead of displaying a negative sum.
        const displayedTotal = Math.max(0, this.coinMoney + this.quizMoney);
        this.moneyText.setText(`${displayedTotal.toLocaleString()}\uC6D0`);
    }

    private async finishGame() {
        if (this.ended) return;
        this.ended = true;
        this.physics.pause();

        let correctCount = this.answers.filter(answer => answer.isCorrect).length;
        const baseTotal = Math.max(0, this.coinMoney + this.quizMoney);
        // Economy mode awards its separate completion bonus; entertainment keeps its HUD total.
        let total = this.category === 'economy'
            ? Math.floor(baseTotal * ECONOMY_MULTIPLIER)
            : baseTotal;
        let wrongAnswers = this.answers.filter(answer => !answer.isCorrect);
        const saved = this.gameSessionId === null && this.category === 'economy';

        if (this.gameSessionId !== null) {
            try {
                const finished = await finishRunningQuiz(this.gameSessionId, {
                    collectedCoinCount: this.collectedCoinCount,
                    collectedMoneyBagCount: this.bagCollectCount,
                    collisionCount: this.collisionCount,
                });
                // The server is the single source of truth for reward and quiz
                // outcomes. It also returns only questions answered before the
                // time limit, which is exactly what the result popup should show.
                correctCount = finished.correctCount;
                total = finished.totalReward;
                this.answers = finished.quizResults.map(result => ({
                    gameQuizId: result.gameQuizId,
                    questionOrder: result.questionOrder,
                    selectedChoiceNo: result.selectedChoiceNo,
                    question: result.question,
                    explanation: result.explanation,
                    correct: result.correctChoice,
                    selected: result.selectedChoice,
                    isCorrect: result.isCorrect,
                }));
                wrongAnswers = this.answers.filter(answer => !answer.isCorrect);
            } catch (error) {
                console.error('Failed to finish running quiz session', error);
            }
        }

        trackEvent('game_complete', {
            game_category: this.category,
            duration_seconds: Math.round((performance.now() - this.gameStartedAt) / 1000),
            correct_count: correctCount,
            question_count: this.answers.length,
            coin_collect_count: this.coinCollectCount,
            bag_collect_count: this.bagCollectCount,
            obstacle_collision_count: this.obstacleCollisionCount,
            reward_value: total,
        });
        if (saved) {
            appendWrongNotes(wrongAnswers.map(answer => ({
                category: QUIZ_CATEGORIES[this.category].noteCategory, question: answer.question,
                selectedAnswer: answer.selected, correctAnswer: answer.correct,
                explanation: answer.explanation, createdAt: new Date().toISOString()
            })));
        }
        const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
        if (this.category === 'entertainment') {
            this.showEntertainmentResult(correctCount, total, reducedMotion);
            return;
        }
        this.showEconomyResult(correctCount, total, wrongAnswers.length, reducedMotion);
        return;
        const overlay = this.add.container(0, 0).setDepth(100);
        overlay.add(this.add.rectangle(640, 360, 1280, 720, 0x020b24, 0.8).setInteractive());
        this.createCelebration(overlay, reducedMotion);
        overlay.add(this.createPopupFrame(640, 365, 760, 650));
        const banner = this.add.image(640, 103, 'game-clear-ui').setDisplaySize(340, 166);
        overlay.add(banner);
        if (!reducedMotion) {
            this.tweens.add({ targets: banner, y: 97, duration: 1500, yoyo: true, repeat: -1, ease: 'Sine.InOut' });
            overlay.setAlpha(0);
            this.tweens.add({ targets: overlay, alpha: 1, duration: 350 });
        }
        const completed = this.answers.length === this.questions.length;
        overlay.add(this.text(640, 185, completed ? '모든 문제를 완료했어요!' : '비행 시간이 종료됐어요!', 18).setOrigin(0.5));

        overlay.add(this.createPopupFrame(640, 280, 650, 150));
        overlay.add(this.text(640, 228, '총 획득 금액', 20).setOrigin(0.5));
        overlay.add(this.add.image(399, 280, this.category === 'entertainment' ? 'ent-moneybag' : 'reward').setDisplaySize(86, 86));
        const totalText = this.text(675, 271, `${total.toLocaleString()}원`, 40, '#ffe777').setOrigin(0.5).setStroke('#102951', 6);
        overlay.add(totalText);
        if (!reducedMotion) {
            this.tweens.addCounter({ from: 0, to: total, duration: 1100, ease: 'Cubic.Out',
                onUpdate: tween => totalText.setText(`${Math.round(tween.getValue() ?? total).toLocaleString()}원`) });
        }
        overlay.add(this.text(640, 319,
            `코인 ${this.coinMoney.toLocaleString()}원   ·   퀴즈 ${this.quizMoney.toLocaleString()}원`,
            15, '#b7f0ff').setOrigin(0.5));
        overlay.add(this.text(640, 340, '경제게임 완료 보너스 ×1.5가 적용되었어요.', 12, '#8fe8c1').setOrigin(0.5));

        overlay.add(this.createPopupFrame(640, 477, 650, 218));
        overlay.add(this.createPopupFrame(640, 370, 280, 38));
        overlay.add(this.text(640, 370, `문제 결과 · 정답 ${correctCount}/${this.questions.length}`, 20, '#ffe777').setOrigin(0.5));
        this.questions.forEach((question, index) => {
            const answer = this.answers[index];
            const y = 409 + index * 33;
            overlay.add(this.add.rectangle(640, y, 604, 29, index % 2 ? 0x133a72 : 0x0b2857));
            const result = answer ? answer.isCorrect ? '정답' : '오답' : '미응답';
            const questionLabel = this.text(350, y, `${index + 1}번 문제. ${answer?.question ?? question.question}`, 16);
            questionLabel.setScale(Math.min(1, 490 / Math.max(1, questionLabel.width)));
            overlay.add(questionLabel);
            overlay.add(this.text(896, y, result, 18,
                answer ? answer.isCorrect ? '#83efbb' : '#ff829b' : '#a9bfd8').setOrigin(0.5));
        });
        const notice = wrongAnswers.length === 0 ? (completed ? '틀린 문제 없이 완주했어요! 다음 비행에도 도전해 보세요.' : '저장할 오답이 없어요. 다음 비행에도 도전해 보세요.')
            : saved ? `오답 ${wrongAnswers.length}개를 마이페이지 - 오답노트에 저장했어요!`
            : '오답을 저장하지 못했어요. 브라우저 저장 공간을 확인해 주세요.';
        const displayNotice = this.category === 'entertainment' ? '오락 퀴즈 결과입니다. 다음 문제도 즐겁게 도전해 보세요!' : notice;
        overlay.add(this.text(640, 578, displayNotice, 14, saved ? '#b7f0ff' : '#ff829b').setOrigin(0.5));
        if (this.category === 'entertainment') {
            overlay.add(this.add.rectangle(640, 477, 660, 230, 0xfaf1ff, 1));
            overlay.add(this.createEntertainmentFrame(640, 477, 650, 218));
            overlay.add(this.text(640, 450, '오락 퀴즈 완료!', 25, '#743783').setOrigin(0.5));
            overlay.add(this.text(640, 493, `정답 ${correctCount}/${this.questions.length}`, 22, '#4d2a66').setOrigin(0.5));
            overlay.add(this.text(640, 535, '틀린 문제와 오답노트는 저장하지 않아요.', 17, '#743783').setOrigin(0.5));
        }
        // One button component and a 160px grid keep all four controls inside
        // the 760px popup, with identical height, frame and hit area.
        const actions = [
            { x: 340, label: '다시하기', action: () => this.scene.restart({ category: this.category }) },
            { x: 540, label: '오답노트 확인', action: () => { window.location.href = '/mypage?tab=notes'; } },
            { x: 740, label: '카테고리 선택', action: () => this.scene.start('CategoryScene') },
            { x: 940, label: '투자하러 가기', action: () => { window.location.href = '/stock'; } },
        ];
        const actionButtons = actions.map(({ x, label, action }) => {
            overlay.add(this.createHudFrame(x, 646, 160, 46));
            overlay.add(this.text(x, 646, label, 15, '#dffaff').setOrigin(0.5));
            const hit = this.add.rectangle(x, 646, 160, 46, 0xffffff, 0).setInteractive({ useHandCursor: true });
            hit.on('pointerdown', action);
            overlay.add(hit);
            return hit;
        });
        for (const button of actionButtons) {
            button.on('pointerover', () => button.setAlpha(0.8));
            button.on('pointerout', () => button.setAlpha(1));
        }
        if (this.category === 'entertainment') {
            // Entertainment mode has no wrong-note feature, so mask and intercept its legacy button.
            overlay.add(this.add.rectangle(540, 646, 174, 54, 0x44345f, 1).setInteractive());
        }
    }

    private showEconomyResult(correctCount: number, total: number, wrongCount: number, reducedMotion: boolean) {
        const overlay = this.add.container(0, 0).setDepth(100);
        const resultBackgroundKey = 'economy-result-' + this.getTimeBasedBackgroundKey();
        overlay.add(this.add.rectangle(640, 360, 1280, 720, 0xf2f7ff));
        overlay.add(this.add.image(640, 360, resultBackgroundKey).setDisplaySize(1280, 720).setAlpha(0.75));
        overlay.add(this.add.rectangle(640, 360, 1280, 720, 0xffffff, 0).setInteractive());
        const content = this.add.container(0, 30);
        overlay.add(content);

        const title = this.add.image(640, 78, 'economy-clear-title').setDisplaySize(700, 233);
        content.add(title);

        const earnedStars = Phaser.Math.Clamp(correctCount, 0, 5);
        const activeStars: Phaser.GameObjects.Image[] = [];
        for (let index = 0; index < 5; index++) {
            const starX = 520 + index * 60;
            content.add(this.add.image(starX, 162, 'economy-star-gray').setDisplaySize(72, 72));
            if (index < earnedStars) {
                const star = this.add.image(starX, 162, 'economy-star-yellow').setDisplaySize(72, 72);
                if (!reducedMotion) star.setAlpha(0).setDisplaySize(32, 32);
                activeStars.push(star);
                content.add(star);
            }
        }

        const scoreText = this.text(640, 215, `${correctCount}문제 맞혔어요!`, 20, '#102d71')
            .setOrigin(0.5).setStroke('#ffffff', 4);
        if (!reducedMotion) scoreText.setAlpha(0).setY(221);
        content.add(scoreText);

        const rewardCard = this.add.graphics();
        rewardCard.fillStyle(0xfffdf7, 0.98);
        rewardCard.fillRoundedRect(340, 242, 600, 164, 20);
        rewardCard.lineStyle(4, 0x4f82d8, 0.95);
        rewardCard.strokeRoundedRect(340, 242, 600, 164, 20);
        rewardCard.lineStyle(2, 0xa8c8f2, 0.95);
        rewardCard.lineBetween(380, 351, 900, 351);
        content.add(rewardCard);

        content.add(this.text(390, 267, '퀴즈 보상', 16, '#173571'));
        content.add(this.text(885, 267, `+${this.quizMoney.toLocaleString()}원`, 19, '#173571').setOrigin(1, 0.5));
        content.add(this.text(390, 305, '코인 보상', 16, '#173571'));
        content.add(this.text(885, 305, `+${Math.max(0, this.coinMoney).toLocaleString()}원`, 19, '#173571').setOrigin(1, 0.5));
        content.add(this.text(640, 334, '경제게임 보너스  ×1.5', 13, '#4f72a6').setOrigin(0.5));
        content.add(this.text(390, 379, '총 획득 금액', 20, '#102d71'));
        const totalText = this.text(885, 379, reducedMotion ? `${total.toLocaleString()}원` : '0원', 31, '#123b91')
            .setOrigin(1, 0.5).setStroke('#ffe47a', 3);
        content.add(totalText);

        const wrongAnswers = this.answers.filter(answer => !answer.isCorrect);
        const detailMessage = this.text(340, 438,
            wrongCount ? `오답노트에 ${wrongCount}문제가 저장됐어요` : '모든 문제를 맞혔어요!',
            14, '#14346e').setStroke('#ffffff', 3);
        content.add(detailMessage);

        const detailPanel = this.add.graphics();
        content.add(detailPanel);
        const { rows, scrollHeight } = this.createScrollableResultRows(content, wrongAnswers);

        const toggleLabel = this.text(875, 438, wrongCount ? '오답 문제 보기  ▼' : '', 14, '#2254a5')
            .setOrigin(0.5).setStroke('#ffffff', 3);
        content.add(toggleLabel);
        const toggleHit = this.add.rectangle(875, 438, 220, 36, 0xffffff, 0);
        if (wrongCount) toggleHit.setInteractive({ useHandCursor: true });
        content.add(toggleHit);

        const actionButtons = this.createResultActionButtons(content, [
            { label: '오답노트 확인', action: () => { window.location.href = '/mypage?tab=notes'; } },
            { label: '다시하기', action: () => this.scene.restart({ category: this.category }) },
            { label: '투자하러 가기', action: () => { window.location.href = '/stock'; } },
            { label: '카테고리 선택', action: () => this.scene.start('CategoryScene') },
        ]);

        let detailsExpanded = false;
        const renderDetails = () => {
            detailPanel.clear();
            rows.setVisible(detailsExpanded);
            toggleLabel.setText(wrongCount ? (detailsExpanded ? '오답 문제 접기  ▲' : '오답 문제 보기  ▼') : '');
            const actionY = detailsExpanded ? 528 + wrongAnswers.length * 23 + scrollHeight : 510;
            for (const { button, label } of actionButtons) {
                button.setY(actionY);
                label.setY(actionY);
            }
            if (!detailsExpanded) return;
            const panelHeight = 18 + wrongAnswers.length * 23 + scrollHeight;
            detailPanel.fillStyle(0xfafdff, 0.97);
            detailPanel.fillRoundedRect(350, 462, 580, panelHeight, 12);
            detailPanel.lineStyle(2, 0x74a2df, 0.95);
            detailPanel.strokeRoundedRect(350, 462, 580, panelHeight, 12);
        };
        toggleHit.on('pointerdown', () => {
            detailsExpanded = !detailsExpanded;
            renderDetails();
        });
        toggleHit.on('pointerover', () => toggleLabel.setColor('#2f6fd5'));
        toggleHit.on('pointerout', () => toggleLabel.setColor('#2254a5'));
        renderDetails();

        if (!reducedMotion) {
            overlay.setAlpha(0);
            this.tweens.add({ targets: overlay, alpha: 1, duration: 180, ease: 'Cubic.Out' });
            activeStars.forEach((star, index) => {
                this.tweens.add({ targets: star, alpha: 1, displayWidth: 72, displayHeight: 72, duration: 180,
                    delay: 180 + index * 200, ease: 'Back.Out' });
            });
            const scoreDelay = 180 + earnedStars * 200;
            this.tweens.add({ targets: scoreText, alpha: 1, y: 215, duration: 180, delay: scoreDelay, ease: 'Cubic.Out' });
            this.tweens.addCounter({
                from: 0,
                to: total,
                duration: 650,
                delay: scoreDelay + 120,
                ease: 'Cubic.Out',
                onUpdate: tween => totalText.setText(`${Math.round(tween.getValue() ?? total).toLocaleString()}원`),
            });
        }
    }

    showEconomyResultOverlappingDeprecated(correctCount: number, total: number, wrongCount: number, reducedMotion: boolean) {
        const overlay = this.add.container(0, 0).setDepth(100);
        overlay.add(this.add.rectangle(640, 360, 1280, 720, 0x020817, 0.78).setInteractive());

        // Match the entertainment result popup footprint exactly.
        const popup = this.add.image(640, 360, 'economy-result-full').setDisplaySize(750, 507);
        overlay.add(popup);

        // Map source-art coordinates into the 750×507 popup. The sample copy is
        // covered only inside its designated content areas, then replaced by this
        // run's live reward and answer data.
        const scaleX = 750 / 1448;
        const scaleY = 507 / 1086;
        const x = (sourceX: number) => 265 + sourceX * scaleX;
        const y = (sourceY: number) => 106.5 + sourceY * scaleY;

        overlay.add(this.add.rectangle(x(837), y(370), 260, 98, 0x0b2857, 0.96));
        overlay.add(this.text(x(837), y(300), '총 획득 금액', 13, '#ffffff').setOrigin(0.5));
        overlay.add(this.text(x(837), y(358), `${total.toLocaleString()}원`, 27, '#ffe777').setOrigin(0.5)
            .setStroke('#102951', 4));
        overlay.add(this.text(x(837), y(415),
            `코인 ${this.coinMoney.toLocaleString()}원  ·  퀴즈 ${this.quizMoney.toLocaleString()}원`,
            10, '#d8ecff').setOrigin(0.5));
        overlay.add(this.text(x(837), y(448), '경제게임 완료 보너스 ×1.5', 10, '#8fe8c1').setOrigin(0.5));

        overlay.add(this.add.rectangle(x(724), y(542), 285, 25, 0x0b2857, 0.95));
        overlay.add(this.text(x(724), y(542), `문제 결과 · 정답 ${correctCount}/${this.questions.length}`, 13, '#ffffff').setOrigin(0.5));
        overlay.add(this.add.rectangle(x(720), y(720), 505, 171, 0x061d4a, 0.86));
        this.questions.forEach((question, index) => {
            const answer = this.answers[index];
            const rowY = y(607 + index * 55);
            const label = this.text(x(230), rowY, `${index + 1}번 문제 · ${answer?.question ?? question.question}`, 10, '#ffffff')
                .setOrigin(0, 0.5);
            label.setScale(Math.min(1, 390 / Math.max(1, label.width)));
            const correct = Boolean(answer?.isCorrect);
            overlay.add(label);
            overlay.add(this.add.rectangle(x(1215), rowY, 72, 22, correct ? 0x176f5a : 0x6b2942)
                .setStrokeStyle(1.5, correct ? 0x8ff0bd : 0xff829b));
            overlay.add(this.text(x(1215), rowY, correct ? '정답 ○' : answer ? '오답 ×' : '미응답', 10,
                correct ? '#a9ffd0' : '#ffb4be').setOrigin(0.5));
        });
        overlay.add(this.add.rectangle(x(724), y(876), 300, 20, 0x0b2857, 0.94));
        overlay.add(this.text(x(724), y(876),
            wrongCount ? `오답 ${wrongCount}개를 오답노트에 저장했어요!` : '모든 문제를 맞혔어요!',
            10, wrongCount ? '#b7f0ff' : '#a9ffd0').setOrigin(0.5));

        // Button hit areas map to the visible artwork without rescaling it.
        const buttonY = y(972);
        const actions = [
            { x: x(275), action: () => this.scene.restart({ category: this.category }) },
            { x: x(590), action: () => { window.location.href = '/mypage?tab=notes'; } },
            { x: x(905), action: () => this.scene.start('CategoryScene') },
            { x: x(1210), action: () => { window.location.href = '/stock'; } },
        ];
        actions.forEach(({ x, action }) => {
            const hit = this.add.rectangle(x, buttonY, 148, 44, 0xffffff, 0).setInteractive({ useHandCursor: true });
            hit.on('pointerdown', action);
            hit.on('pointerover', () => hit.setFillStyle(0xffffff, 0.08));
            hit.on('pointerout', () => hit.setFillStyle(0xffffff, 0));
            overlay.add(hit);
        });

        if (!reducedMotion) {
            overlay.setAlpha(0);
            this.tweens.add({ targets: overlay, alpha: 1, duration: 240, ease: 'Cubic.Out' });
        }
    }

    showEconomyResultReferencePopup(correctCount: number, total: number, wrongCount: number, reducedMotion: boolean) {
        const overlay = this.add.container(0, 0).setDepth(100);
        overlay.add(this.add.rectangle(640, 360, 1280, 720, 0x020b24, 0.82).setInteractive());
        overlay.add(this.createHudFrame(640, 360, 1000, 670));

        const title = this.add.image(640, 82, 'game-clear-ui').setDisplaySize(260, 127);
        overlay.add(title);

        // Reward card: independent from the result table, so neither section can
        // cover the other at any viewport scale.
        overlay.add(this.createHudFrame(640, 210, 700, 104));
        overlay.add(this.add.image(420, 210, 'reward').setDisplaySize(70, 70));
        overlay.add(this.text(650, 181, '총 획득 금액', 19, '#ffffff').setOrigin(0.5));
        const amount = this.text(650, 216, `${total.toLocaleString()}원`, 34, '#ffe777').setOrigin(0.5)
            .setStroke('#102951', 6);
        overlay.add(amount);
        overlay.add(this.text(650, 243,
            `코인 ${this.coinMoney.toLocaleString()}원  ·  퀴즈 ${this.quizMoney.toLocaleString()}원`,
            14, '#b7f0ff').setOrigin(0.5));
        overlay.add(this.text(650, 258, '경제게임 완료 보너스 ×1.5가 적용되었어요.', 12, '#8fe8c1').setOrigin(0.5));

        overlay.add(this.createHudFrame(640, 430, 850, 240));
        overlay.add(this.add.image(640, 296, 'economy-context').setDisplaySize(390, 38));
        overlay.add(this.text(640, 296, `문제 결과 · 정답 ${correctCount}/${this.questions.length}`, 19, '#ffffff').setOrigin(0.5));

        this.questions.forEach((question, index) => {
            const answer = this.answers[index];
            const rowY = 335 + index * 37;
            overlay.add(this.add.rectangle(640, rowY, 800, 32, index % 2 ? 0x133a72 : 0x0b2857));
            overlay.add(this.add.rectangle(272, rowY, 37, 26, answer?.isCorrect ? 0x1b9e9a : 0x245cff));
            overlay.add(this.text(272, rowY, String(index + 1), 16, '#ffffff').setOrigin(0.5));
            const questionText = this.text(300, rowY, `${index + 1}번 문제 · ${answer?.question ?? question.question}`, 15, '#ffffff')
                .setOrigin(0, 0.5);
            questionText.setScale(Math.min(1, 515 / Math.max(1, questionText.width)));
            overlay.add(questionText);
            const correct = Boolean(answer?.isCorrect);
            const statusColor = correct ? 0x176f5a : 0x6b2942;
            overlay.add(this.add.rectangle(940, rowY, 112, 28, statusColor).setStrokeStyle(2, correct ? 0x8ff0bd : 0xff829b));
            overlay.add(this.text(940, rowY, correct ? '정답  ○' : answer ? '오답  ×' : '미응답', 14,
                correct ? '#a9ffd0' : '#ffb4be').setOrigin(0.5));
        });
        overlay.add(this.text(640, 530,
            wrongCount ? `오답 ${wrongCount}개를 마이페이지 · 오답노트에 저장했어요!` : '모든 문제를 맞혔어요!',
            13, wrongCount ? '#b7f0ff' : '#a9ffd0').setOrigin(0.5));

        const actions = [
            { x: 310, key: 'economy-retry', action: () => this.scene.restart({ category: this.category }) },
            { x: 530, key: 'economy-notes', action: () => { window.location.href = '/mypage?tab=notes'; } },
            { x: 750, key: 'economy-category', action: () => this.scene.start('CategoryScene') },
            { x: 970, key: 'economy-invest', action: () => { window.location.href = '/stock'; } },
        ];
        actions.forEach(({ x, key, action }) => {
            const button = this.add.image(x, 625, key).setDisplaySize(210, 64).setInteractive({ useHandCursor: true });
            button.on('pointerdown', action);
            button.on('pointerover', () => button.setAlpha(0.86));
            button.on('pointerout', () => button.setAlpha(1));
            overlay.add(button);
        });

        if (!reducedMotion) {
            overlay.setAlpha(0);
            this.tweens.add({ targets: overlay, alpha: 1, duration: 260, ease: 'Cubic.Out' });
            this.tweens.add({ targets: title, y: 97, duration: 1200, yoyo: true, repeat: -1, ease: 'Sine.InOut' });
        }
    }

    showEconomyBackdropDeprecated(_correctCount: number, total: number, wrongCount: number, reducedMotion: boolean) {
        const overlay = this.add.container(0, 0).setDepth(100);
        overlay.add(this.add.rectangle(640, 360, 1280, 720, 0x02081c, 0.7).setInteractive());

        // This artwork is a complete 4:3 result composition. Displaying it at
        // 960×720 preserves every edge, including the lower action row.
        const backdrop = this.add.image(640, 360, 'economy-result-full').setDisplaySize(960, 720);
        overlay.add(backdrop);
        const scale = 960 / 1448;
        const x = (sourceX: number) => 160 + sourceX * scale;
        const y = (sourceY: number) => sourceY * scale;

        // Replace the sample reward copy in the artwork with the live game result.
        const amountCover = this.add.rectangle(x(807), y(365), 350, 126, 0x0a2860, 0.9);
        const amountLabel = this.text(x(807), y(304), '총 획득 금액', 17, '#ffffff').setOrigin(0.5);
        const amount = this.text(x(807), y(358), `${total.toLocaleString()}원`, 34, '#ffe777').setOrigin(0.5)
            .setStroke('#102951', 5);
        const breakdown = this.text(x(807), y(408),
            `코인 ${this.coinMoney.toLocaleString()}원  ·  퀴즈 ${this.quizMoney.toLocaleString()}원`,
            13, '#d8ecff').setOrigin(0.5);
        const bonus = this.text(x(807), y(442), '경제게임 완료 보너스 ×1.5가 적용되었어요.', 12, '#8fe8c1').setOrigin(0.5);
        overlay.add([amountCover, amountLabel, amount, breakdown, bonus]);

        // Keep the illustrated number badges and result boxes; only replace their
        // text with this run's answers so the artwork remains clean and legible.
        const rowsCover = this.add.rectangle(x(710), y(703), 610, 224, 0x061d4a, 0.77);
        overlay.add(rowsCover);
        this.questions.forEach((question, index) => {
            const answer = this.answers[index];
            const rowY = y(605 + index * 79);
            const label = this.text(x(236), rowY, `${index + 1}번 문제 · ${answer?.question ?? question.question}`, 13, '#ffffff')
                .setOrigin(0, 0.5);
            label.setScale(Math.min(1, 565 / Math.max(1, label.width)));
            const correct = Boolean(answer?.isCorrect);
            const status = this.text(x(1218), rowY, correct ? '정답  ○' : answer ? '오답  ×' : '미응답', 14,
                correct ? '#a9ffd0' : '#ff9dab').setOrigin(0.5);
            overlay.add([label, status]);
        });
        const note = this.text(640, y(875),
            wrongCount ? `오답 ${wrongCount}개를 마이페이지 · 오답노트에 저장했어요!` : '모든 문제를 맞혔어요!',
            13, wrongCount ? '#b7f0ff' : '#a9ffd0').setOrigin(0.5);
        overlay.add(note);

        const actions = [
            { x: x(275), action: () => this.scene.restart({ category: this.category }) },
            { x: x(590), action: () => { window.location.href = '/mypage?tab=notes'; } },
            { x: x(905), action: () => this.scene.start('CategoryScene') },
            { x: x(1210), action: () => { window.location.href = '/stock'; } },
        ];
        actions.forEach(({ x: buttonX, action }) => {
            const hit = this.add.rectangle(buttonX, y(972), 184, 62, 0xffffff, 0).setInteractive({ useHandCursor: true });
            hit.on('pointerdown', action);
            hit.on('pointerover', () => hit.setFillStyle(0xffffff, 0.12));
            hit.on('pointerout', () => hit.setFillStyle(0xffffff, 0));
            overlay.add(hit);
        });

        if (!reducedMotion) {
            overlay.setAlpha(0);
            this.tweens.add({ targets: overlay, alpha: 1, duration: 280, ease: 'Cubic.Out' });
        }
    }

    showEconomyResultLegacy(_correctCount: number, total: number, wrongCount: number, reducedMotion: boolean) {
        const overlay = this.add.container(0, 0).setDepth(100);
        overlay.add(this.add.rectangle(640, 360, 1280, 720, 0x030a24, 0.84).setInteractive());

        // The new result panel is supplied as a single artwork. Crop its central
        // record area so the reward card and the action buttons retain breathing room.
        const cropKey = 'economy-result-record';
        if (!this.textures.exists(cropKey)) {
            const source = this.textures.get('economy-result').getSourceImage() as HTMLImageElement;
            const canvas = this.textures.createCanvas(cropKey, 1448, 800)!;
            canvas.context.drawImage(source, 0, 125, 1448, 800, 0, 0, 1448, 800);
            canvas.refresh();
        }

        const title = this.add.image(640, 72, 'game-clear-ui').setDisplaySize(286, 140);
        const summary = this.createHudFrame(640, 166, 690, 118);
        const reward = this.add.image(408, 166, 'reward').setDisplaySize(82, 82);
        const amountLabel = this.text(615, 132, '총 획득 금액', 20, '#ffffff').setOrigin(0.5);
        const amount = this.text(650, 170, `${total.toLocaleString()}원`, 38, '#ffe777').setOrigin(0.5)
            .setStroke('#102951', 6);
        const breakdown = this.text(650, 203,
            `코인 ${this.coinMoney.toLocaleString()}원  ·  퀴즈 ${this.quizMoney.toLocaleString()}원`,
            15, '#b7f0ff').setOrigin(0.5);
        const bonus = this.text(650, 225, '경제게임 완료 보너스 ×1.5가 적용되었어요.', 13, '#8fe8c1').setOrigin(0.5);
        overlay.add([title, summary, reward, amountLabel, amount, breakdown, bonus]);

        const record = this.add.image(640, 442, cropKey).setDisplaySize(850, 470);
        overlay.add(record);
        this.questions.forEach((question, index) => {
            const answer = this.answers[index];
            const y = 351 + index * 54;
            const questionText = this.text(343, y, `${index + 1}번 문제 · ${answer?.question ?? question.question}`, 14, '#ffffff')
                .setOrigin(0, 0.5);
            questionText.setScale(Math.min(1, 500 / Math.max(1, questionText.width)));
            const correct = Boolean(answer?.isCorrect);
            const status = this.text(902, y, correct ? '정답  ○' : answer ? '오답  ×' : '미응답', 15,
                correct ? '#a9ffd0' : '#ff9dab').setOrigin(0.5);
            overlay.add([questionText, status]);
        });
        const noteMessage = this.text(640, 604,
            wrongCount ? `오답 ${wrongCount}개를 마이페이지 · 오답노트에 저장했어요!` : '모든 문제를 맞혔어요!',
            14, wrongCount ? '#b7f0ff' : '#a9ffd0').setOrigin(0.5);
        overlay.add(noteMessage);

        const actions = [
            { x: 320, key: 'economy-retry', action: () => this.scene.restart({ category: this.category }) },
            { x: 535, key: 'economy-notes', action: () => { window.location.href = '/mypage?tab=notes'; } },
            { x: 745, key: 'economy-category', action: () => this.scene.start('CategoryScene') },
            { x: 960, key: 'economy-invest', action: () => { window.location.href = '/stock'; } },
        ];
        actions.forEach(({ x, key, action }) => {
            const button = this.add.image(x, 675, key).setDisplaySize(190, 63).setInteractive({ useHandCursor: true });
            button.on('pointerdown', action);
            button.on('pointerover', () => button.setScale(1.04));
            button.on('pointerout', () => button.setDisplaySize(190, 63));
            overlay.add(button);
        });

        if (!reducedMotion) {
            overlay.setAlpha(0);
            this.tweens.add({ targets: overlay, alpha: 1, duration: 280, ease: 'Cubic.Out' });
            this.tweens.add({ targets: title, y: 66, duration: 1200, yoyo: true, repeat: -1, ease: 'Sine.InOut' });
        }
    }

    private showEntertainmentResult(correctCount: number, total: number, reducedMotion: boolean) {
        const overlay = this.add.container(0, 0).setDepth(100);
        overlay.add(this.add.rectangle(640, 360, 1280, 720, 0xf2f7ff));
        overlay.add(this.add.image(640, 360, 'entertainment-background').setDisplaySize(1280, 720).setAlpha(0.75));
        overlay.add(this.add.rectangle(640, 360, 1280, 720, 0xffffff, 0).setInteractive());
        const content = this.add.container(0, 30);
        overlay.add(content);

        const title = this.add.image(640, 78, 'economy-clear-title').setDisplaySize(700, 233);
        content.add(title);

        const earnedStars = Phaser.Math.Clamp(correctCount, 0, 5);
        const activeStars: Phaser.GameObjects.Image[] = [];
        for (let index = 0; index < 5; index++) {
            const starX = 520 + index * 60;
            content.add(this.add.image(starX, 162, 'economy-star-gray').setDisplaySize(72, 72));
            if (index < earnedStars) {
                const star = this.add.image(starX, 162, 'economy-star-yellow').setDisplaySize(72, 72);
                if (!reducedMotion) star.setAlpha(0).setDisplaySize(32, 32);
                activeStars.push(star);
                content.add(star);
            }
        }

        const scoreText = this.text(640, 215, `${correctCount}문제 맞혔어요!`, 20, '#102d71')
            .setOrigin(0.5).setStroke('#ffffff', 4);
        if (!reducedMotion) scoreText.setAlpha(0).setY(221);
        content.add(scoreText);

        const rewardCard = this.add.graphics();
        rewardCard.fillStyle(0xfffdf7, 0.98);
        rewardCard.fillRoundedRect(340, 242, 600, 164, 20);
        rewardCard.lineStyle(4, 0x4f82d8, 0.95);
        rewardCard.strokeRoundedRect(340, 242, 600, 164, 20);
        rewardCard.lineStyle(2, 0xa8c8f2, 0.95);
        rewardCard.lineBetween(380, 351, 900, 351);
        content.add(rewardCard);

        content.add(this.text(390, 267, '퀴즈 보상', 16, '#173571'));
        content.add(this.text(885, 267, `+${this.quizMoney.toLocaleString()}원`, 19, '#173571').setOrigin(1, 0.5));
        content.add(this.text(390, 305, '코인 보상', 16, '#173571'));
        content.add(this.text(885, 305, `+${Math.max(0, this.coinMoney).toLocaleString()}원`, 19, '#173571').setOrigin(1, 0.5));
        content.add(this.text(640, 334, '오락게임 보너스  ×1.0', 13, '#4f72a6').setOrigin(0.5));
        content.add(this.text(390, 379, '총 획득 금액', 20, '#102d71'));
        const totalText = this.text(885, 379, reducedMotion ? `${total.toLocaleString()}원` : '0원', 31, '#123b91')
            .setOrigin(1, 0.5).setStroke('#ffe47a', 3);
        content.add(totalText);

        const wrongAnswers = this.answers.filter(answer => !answer.isCorrect);
        const detailMessage = this.text(340, 438,
            wrongAnswers.length ? `틀린 문제 ${wrongAnswers.length}개를 확인해 보세요` : '모든 문제를 맞혔어요!',
            14, '#14346e').setStroke('#ffffff', 3);
        content.add(detailMessage);

        const detailPanel = this.add.graphics();
        content.add(detailPanel);
        const { rows, scrollHeight } = this.createScrollableResultRows(content, wrongAnswers);

        const toggleLabel = this.text(875, 438, wrongAnswers.length ? '문제 보기  ▼' : '', 14, '#2254a5')
            .setOrigin(0.5).setStroke('#ffffff', 3);
        content.add(toggleLabel);
        const toggleHit = this.add.rectangle(875, 438, 220, 36, 0xffffff, 0);
        if (wrongAnswers.length) toggleHit.setInteractive({ useHandCursor: true });
        content.add(toggleHit);

        const actionButtons = this.createResultActionButtons(content, [
            { label: '오답노트 확인', action: () => { window.location.href = '/mypage?tab=notes'; } },
            { label: '다시하기', action: () => this.scene.restart({ category: this.category }) },
            { label: '투자하러 가기', action: () => { window.location.href = '/stock'; } },
            { label: '카테고리 선택', action: () => this.scene.start('CategoryScene') },
        ]);

        let detailsExpanded = false;
        const renderDetails = () => {
            detailPanel.clear();
            rows.setVisible(detailsExpanded);
            toggleLabel.setText(wrongAnswers.length ? (detailsExpanded ? '문제 접기  ▲' : '문제 보기  ▼') : '');
            const actionY = detailsExpanded ? 528 + wrongAnswers.length * 23 + scrollHeight : 510;
            for (const { button, label } of actionButtons) {
                button.setY(actionY);
                label.setY(actionY);
            }
            if (!detailsExpanded) return;
            const panelHeight = 18 + wrongAnswers.length * 23 + scrollHeight;
            detailPanel.fillStyle(0xfafdff, 0.97);
            detailPanel.fillRoundedRect(350, 462, 580, panelHeight, 12);
            detailPanel.lineStyle(2, 0x74a2df, 0.95);
            detailPanel.strokeRoundedRect(350, 462, 580, panelHeight, 12);
        };
        toggleHit.on('pointerdown', () => {
            detailsExpanded = !detailsExpanded;
            renderDetails();
        });
        toggleHit.on('pointerover', () => toggleLabel.setColor('#2f6fd5'));
        toggleHit.on('pointerout', () => toggleLabel.setColor('#2254a5'));
        renderDetails();

        if (!reducedMotion) {
            overlay.setAlpha(0);
            this.tweens.add({ targets: overlay, alpha: 1, duration: 180, ease: 'Cubic.Out' });
            activeStars.forEach((star, index) => {
                this.tweens.add({ targets: star, alpha: 1, displayWidth: 72, displayHeight: 72, duration: 180,
                    delay: 180 + index * 200, ease: 'Back.Out' });
            });
            const scoreDelay = 180 + earnedStars * 200;
            this.tweens.add({ targets: scoreText, alpha: 1, y: 215, duration: 180, delay: scoreDelay, ease: 'Cubic.Out' });
            this.tweens.addCounter({
                from: 0,
                to: total,
                duration: 650,
                delay: scoreDelay + 120,
                ease: 'Cubic.Out',
                onUpdate: tween => totalText.setText(`${Math.round(tween.getValue() ?? total).toLocaleString()}원`),
            });
        }
    }

    showEntertainmentResultOverlappingDeprecated(correctCount: number, total: number, reducedMotion: boolean) {
        const depth = 100;
        const overlay = this.add.rectangle(640, 360, 1280, 720, 0x1d1830, 0.78).setDepth(depth).setInteractive();
        const result = this.add.container(0, 0).setDepth(depth + 1);
        // quiz-wan has a 3:2 composition, so keep the outer frame in the same proportion.
        const frameShadow = this.add.rectangle(646, 366, 756, 513, 0x321b45, 0.72);
        const frame = this.createEntertainmentFrame(640, 360, 750, 507);
        // Keep this image unmasked: geometry masks can stall the result transition on some renderers.
        const background = this.add.image(640, 360, 'quiz-wan').setDisplaySize(730, 487);
        result.add([frameShadow, frame, background]);

        // quiz-wan already supplies the complete theme-park result layout; these values populate its blank cards.
        const score = this.text(642, 317, `정답 ${correctCount}/${this.questions.length}`, 16, '#69304b').setOrigin(0.5);
        const rewardLabel = this.text(657, 358, '획득 포인트', 14, '#875131').setOrigin(0.5);
        const reward = this.text(657, 386, `${total.toLocaleString()}P`, 24, '#d76b1e').setOrigin(0.5)
            .setStroke('#fff1bd', 4);
        // Keep the note within the lightbulb card's text area, away from the bulb illustration.
        const message = this.text(676, 449, '오락게임은 오답노트가 저장되지 않습니다.', 10, '#865036')
            .setOrigin(0.5).setFixedSize(266, 24).setAlign('center');
        result.add([score, rewardLabel, reward, message]);

        // The retry/invest buttons are baked into quiz-wan, so only transparent hit areas are needed.
        const retry = this.add.rectangle(548, 521, 160, 52, 0xffffff, 0).setInteractive({ useHandCursor: true });
        const invest = this.add.rectangle(712, 521, 170, 52, 0xffffff, 0).setInteractive({ useHandCursor: true });
        const categoryFrame = this.createEntertainmentFrame(640, 574, 180, 34);
        const categoryLabel = this.text(640, 574, '카테고리 선택', 13, '#fff2fa').setOrigin(0.5);
        const category = this.add.rectangle(640, 574, 180, 34, 0xffffff, 0).setInteractive({ useHandCursor: true });
        retry.on('pointerdown', () => this.scene.restart({ category: this.category }));
        invest.on('pointerdown', () => { window.location.href = '/stock'; });
        category.on('pointerdown', () => this.scene.start('CategoryScene'));
        for (const button of [retry, invest, category]) {
            button.on('pointerover', () => button.setFillStyle(0xffffff, 0.12));
            button.on('pointerout', () => button.setFillStyle(0xffffff, 0));
        }
        result.add([retry, invest, categoryFrame, categoryLabel, category]);
        if (!reducedMotion) {
            result.setAlpha(0);
            this.tweens.add({ targets: result, alpha: 1, duration: 280, ease: 'Cubic.Out' });
            // Scaling a rasterized text object makes the point digits visibly blurry.
            this.tweens.add({ targets: reward, y: 383, duration: 720, yoyo: true, repeat: -1, ease: 'Sine.InOut' });
        }
        void overlay;
    }

    showEntertainmentResultLegacy(correctCount: number, total: number, reducedMotion: boolean) {
        const depth = 100;
        const overlay = this.add.rectangle(640, 360, 1280, 720, 0x1d1830, 0.78).setDepth(depth).setInteractive();
        const panel = this.createEntertainmentFrame(640, 360, 700, 470).setDepth(depth + 1);
        const scorePanel = this.createEntertainmentFrame(640, 315, 560, 120).setDepth(depth + 2);
        const title = this.text(640, 185, '오락 퀴즈 완료!', 30, '#fff2fa').setOrigin(0.5).setDepth(depth + 3);
        const subtitle = this.text(640, 228, `정답 ${correctCount}/${this.questions.length}`, 20, '#fff2fa').setOrigin(0.5).setDepth(depth + 3);
        const bag = this.add.image(445, 315, 'ent-moneybag').setDisplaySize(74, 74).setDepth(depth + 3);
        const reward = this.text(610, 300, `${total.toLocaleString()}P`, 38, '#fff2fa').setOrigin(0.5).setDepth(depth + 3);
        const rewardLabel = this.text(610, 346, '획득 포인트', 17, '#fff2fa').setOrigin(0.5).setDepth(depth + 3);
        const message = this.text(640, 435, '오락게임은 오답노트가 제공되지 않습니다.', 18, '#fff2fa').setOrigin(0.5).setDepth(depth + 3);
        const retry = this.add.image(520, 540, 'retry-ui').setDisplaySize(190, 53).setDepth(depth + 3).setInteractive({ useHandCursor: true });
        const invest = this.add.image(760, 540, 'invest-ui').setDisplaySize(190, 62).setDepth(depth + 3).setInteractive({ useHandCursor: true });
        retry.on('pointerdown', () => this.scene.restart({ category: this.category }));
        invest.on('pointerdown', () => { window.location.href = '/stock'; });
        for (const button of [retry, invest]) {
            button.on('pointerover', () => button.setAlpha(0.82));
            button.on('pointerout', () => button.setAlpha(1));
        }
        if (!reducedMotion) {
            this.tweens.add({ targets: [panel, scorePanel, title, subtitle, bag, reward, rewardLabel, message, retry, invest], alpha: { from: 0, to: 1 }, duration: 220, ease: 'Cubic.Out' });
        }
        void overlay;
    }

    private createCelebration(overlay: Phaser.GameObjects.Container, reducedMotion: boolean) {
        for (let i = 0; i < 3; i++) {
            const halo = this.add.circle(640, 140, 120 + i * 55, 0xffce58, 0.045)
                .setStrokeStyle(2, 0xffd66b, 0.16);
            overlay.add(halo);
            if (!reducedMotion) this.tweens.add({ targets: halo, scale: 1.18, alpha: 0.3,
                duration: 1900 + i * 250, yoyo: true, repeat: -1, ease: 'Sine.InOut' });
        }
        const colors = [0xffdc65, 0x89e7ff, 0xffffff, 0x9da6ff];
        for (let i = 0; i < 36; i++) {
            const x = i % 2 === 0 ? Phaser.Math.Between(55, 240) : Phaser.Math.Between(1040, 1225);
            const y = Phaser.Math.Between(40, 670);
            const spark = this.add.star(x, y, 4, 2, Phaser.Math.Between(5, 10), colors[i % colors.length], 0.8);
            overlay.add(spark);
            if (!reducedMotion) this.tweens.add({ targets: spark, y: y - 45, angle: 90, alpha: 0.15,
                duration: Phaser.Math.Between(1800, 3200), delay: i * 30,
                yoyo: true, repeat: -1, ease: 'Sine.InOut' });
        }
    }

    private createHitEffect(x: number, y: number) {
        const flash = this.add.circle(x, y, 36, 0xff5f78, 0.36).setDepth(70);
        this.tweens.add({ targets: flash, scale: 2.4, alpha: 0, duration: 420, ease: 'Cubic.Out', onComplete: () => flash.destroy() });
        this.burst(x, y, 0xff9bb0, 16);
    }

    private burst(x: number, y: number, color: number, count: number) {
        for (let i = 0; i < count; i++) {
            const spark = this.add.rectangle(x, y, Phaser.Math.Between(5, 11), 5, color).setDepth(70);
            const angle = Math.random() * Math.PI * 2;
            const distance = Phaser.Math.Between(35, 110);
            this.tweens.add({
                targets: spark,
                x: x + Math.cos(angle) * distance,
                y: y + Math.sin(angle) * distance,
                alpha: 0,
                duration: Phaser.Math.Between(300, 620),
                onComplete: () => spark.destroy()
            });
        }
    }

    private floatText(x: number, y: number, label: string, color: string) {
        const message = this.text(x, y, label, 22, color).setOrigin(0.5).setStroke('#102951', 5).setDepth(70);
        this.tweens.add({ targets: message, y: y - 34, alpha: 0, duration: 900, onComplete: () => message.destroy() });
    }

    private text(x: number, y: number, text: string, size = 22, color = '#ffffff') {
        return this.add.text(x, y, text, {
            fontFamily: FONT,
            fontSize: `${size}px`,
            fontStyle: 'normal',
            color
        }).setOrigin(0, 0.5);
    }
}
