import * as Phaser from 'phaser';
import { QUIZ_CATEGORIES, type QuizCategory } from '../questions';

const PORTALS: { category: QuizCategory; x: number; color: number }[] = [
    { category: 'economy', x: 467, color: 0x6eeaff },
    { category: 'entertainment', x: 814, color: 0xe4a2ff }
];
const START_Y = 648;
const DOOR_Y = 515;
const WALK_HALF_WIDTH = 90;

export class CategoryScene extends Phaser.Scene {
    private player!: Phaser.GameObjects.Sprite;
    private dog!: Phaser.GameObjects.Sprite;
    private shadow!: Phaser.GameObjects.Ellipse;
    private cursors!: Phaser.Types.Input.Keyboard.CursorKeys;
    private wasd!: { up: Phaser.Input.Keyboard.Key; down: Phaser.Input.Keyboard.Key; left: Phaser.Input.Keyboard.Key; right: Phaser.Input.Keyboard.Key };
    private hint!: Phaser.GameObjects.Text;
    private entering = false;
    private destination: number | null = null;
    private reducedMotion = false;
    private playerTexture = 'category-character-h';
    private playerAnimation = 'category-character-h-walk';
    private readonly dogAnimation = 'category-dog-walk';
    private readonly pressedKeys = new Set<string>();
    private readonly movementKeyCodes = new Set(['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight', 'KeyW', 'KeyA', 'KeyS', 'KeyD']);

    constructor() { super('CategoryScene'); }

    preload() {
        this.load.image('category-room-wide', '/assets/backgrounds/choose-wide.png');
        this.load.spritesheet('category-character-h', '/assets/home/sprite_hwang.png', { frameWidth: 443, frameHeight: 887 });
        this.load.spritesheet('category-character-l', '/assets/home/sprite_yong.png', { frameWidth: 443, frameHeight: 887 });
        this.load.spritesheet('category-character-t', '/assets/home/sprite_trump.png', { frameWidth: 443, frameHeight: 887 });
        this.load.spritesheet('category-dog', '/assets/home/dog.png', { frameWidth: 543, frameHeight: 724 });
    }

    create() {
        this.entering = false;
        this.destination = null;
        this.reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
        this.add.image(640, 360, 'category-room-wide').setDisplaySize(1280, 720);
        const avatarId = window.localStorage.getItem('profileAvatarId') || 'h';
        this.playerTexture = `category-character-${['h', 'l', 't'].includes(avatarId) ? avatarId : 'h'}`;
        this.playerAnimation = `${this.playerTexture}-walk`;
        if (!this.anims.exists(this.playerAnimation)) this.anims.create({
            key: this.playerAnimation,
            frames: this.anims.generateFrameNumbers(this.playerTexture, { start: 0, end: 3 }),
            frameRate: 8,
            repeat: -1,
        });
        if (!this.anims.exists(this.dogAnimation)) this.anims.create({
            key: this.dogAnimation,
            frames: this.anims.generateFrameNumbers('category-dog', { start: 0, end: 3 }),
            frameRate: 8,
            repeat: -1,
        });
        this.shadow = this.add.ellipse(682, START_Y - 2, 220, 18, 0x132552, 0.25).setDepth(5);
        this.player = this.add.sprite(640, START_Y, this.playerTexture, 0).setOrigin(0.5, 1)
            .setDisplaySize(146, 219).setDepth(10);
        this.dog = this.add.sprite(736, START_Y, 'category-dog', 0).setOrigin(0.5, 1)
            .setDisplaySize(120, 160).setDepth(9);

        const backLabel = this.add.text(58, 55, '←', {
            fontFamily: '"DungGeunMo", "Malgun Gothic", sans-serif', fontSize: '64px',
            color: '#8ff6ff', stroke: '#102951', strokeThickness: 8,
        }).setOrigin(0.5).setDepth(30);
        const backHitbox = this.add.rectangle(58, 55, 110, 90, 0xffffff, 0)
            .setDepth(31).setInteractive({ useHandCursor: true });
        backHitbox.on('pointerdown', () => { window.location.href = '/main'; });
        backHitbox.on('pointerover', () => backLabel.setScale(1.12));
        backHitbox.on('pointerout', () => backLabel.setScale(1));

        this.hint = this.add.text(640, 689, '방향키로 이동해 원하는 포탈 안으로 들어가세요  ·  클릭 / 터치로도 이동해요', {
            fontFamily: '"DungGeunMo", "Malgun Gothic", sans-serif', fontSize: '17px',
            fontStyle: 'normal', color: '#ffffff', stroke: '#243b78', strokeThickness: 5
        }).setOrigin(0.5).setDepth(20);

        for (const [index, portal] of PORTALS.entries()) {
            const door = this.add.zone(portal.x, 396, 248, 272).setDepth(4)
                .setInteractive({ useHandCursor: true });
            door.on('pointerdown', () => { if (!this.entering) this.destination = index; });
            this.createPortalEffect(portal, door);
        }

        this.cursors = this.input.keyboard!.createCursorKeys();
        this.wasd = this.input.keyboard!.addKeys({
            up: Phaser.Input.Keyboard.KeyCodes.W,
            down: Phaser.Input.Keyboard.KeyCodes.S,
            left: Phaser.Input.Keyboard.KeyCodes.A,
            right: Phaser.Input.Keyboard.KeyCodes.D
        }) as typeof this.wasd;
        this.input.keyboard!.addCapture(['UP', 'DOWN', 'LEFT', 'RIGHT', 'W', 'A', 'S', 'D']);

        // Keep movement responsive even when the Phaser canvas itself has not received focus.
        const onKeyDown = (event: KeyboardEvent) => {
            if (!this.movementKeyCodes.has(event.code)) return;
            this.pressedKeys.add(event.code);
            event.preventDefault();
        };
        const onKeyUp = (event: KeyboardEvent) => this.pressedKeys.delete(event.code);
        const clearPressedKeys = () => this.pressedKeys.clear();
        window.addEventListener('keydown', onKeyDown);
        window.addEventListener('keyup', onKeyUp);
        window.addEventListener('blur', clearPressedKeys);
        this.events.once('shutdown', () => {
            window.removeEventListener('keydown', onKeyDown);
            window.removeEventListener('keyup', onKeyUp);
            window.removeEventListener('blur', clearPressedKeys);
            clearPressedKeys();
        });
    }

    private createPortalEffect(portal: typeof PORTALS[number], door: Phaser.GameObjects.Zone) {
        const aura = this.add.container(portal.x, 396).setDepth(6);
        const outer = this.add.rectangle(0, 0, 228, 270).setStrokeStyle(3, portal.color, 0.68);
        const inner = this.add.rectangle(0, 0, 207, 250).setStrokeStyle(2, 0xffffff, 0.48);
        const floorGlow = this.add.ellipse(0, 135, 214, 13, portal.color, 0.3);
        aura.add([floorGlow, outer, inner]);

        // Transparent frame echoes expand out of the door, creating depth without covering its artwork.
        for (let index = 0; index < 3; index++) {
            const echo = this.add.rectangle(0, 0, 206, 250).setStrokeStyle(2.5, portal.color, 0.7);
            echo.setScale(0.9).setAlpha(0);
            aura.add(echo);
            if (!this.reducedMotion) this.tweens.add({ targets: echo, scaleX: 1.14, scaleY: 1.1, alpha: 0,
                duration: 760, delay: index * 250, repeat: -1, ease: 'Sine.Out' });
        }

        // Light climbs the two vertical edges like energy passing through the frame.
        for (const side of [-1, 1]) {
            for (let index = 0; index < 3; index++) {
                const spark = this.add.circle(side * 106, 118, 3.2, index === 1 ? 0xffffff : portal.color, 0.95);
                aura.add(spark);
                if (!this.reducedMotion) this.tweens.add({ targets: spark, y: -118, alpha: 0.15,
                    duration: 620, delay: index * 190 + (side === 1 ? 90 : 0), repeat: -1, ease: 'Cubic.Out' });
            }
        }
        const setHover = (active: boolean) => {
            this.tweens.add({ targets: aura, scaleX: active ? 1.08 : 1, scaleY: active ? 1.04 : 1,
                alpha: active ? 1 : 0.78, duration: 160, ease: 'Sine.Out' });
        };
        door.on('pointerover', () => setHover(true));
        door.on('pointerout', () => setHover(false));
        if (!this.reducedMotion) {
            this.tweens.add({ targets: floorGlow, alpha: 0.08, scaleX: 0.78,
                duration: 560, yoyo: true, repeat: -1, ease: 'Sine.InOut' });
            this.tweens.add({ targets: aura, y: 390, scaleY: 1.025,
                duration: 680, yoyo: true, repeat: -1, ease: 'Sine.InOut' });
        }
    }

    update(_time: number, delta: number) {
        if (this.entering) return;
        const step = 296 * Math.min(delta, 50) / 1000;
        let dx = Number(this.cursors.right.isDown || this.wasd.right.isDown || this.pressedKeys.has('ArrowRight') || this.pressedKeys.has('KeyD'))
            - Number(this.cursors.left.isDown || this.wasd.left.isDown || this.pressedKeys.has('ArrowLeft') || this.pressedKeys.has('KeyA'));
        let dy = Number(this.cursors.down.isDown || this.wasd.down.isDown || this.pressedKeys.has('ArrowDown') || this.pressedKeys.has('KeyS'))
            - Number(this.cursors.up.isDown || this.wasd.up.isDown || this.pressedKeys.has('ArrowUp') || this.pressedKeys.has('KeyW'));
        if (dx || dy) this.destination = null;
        if (this.destination !== null) {
            const target = PORTALS[this.destination];
            if (Math.abs(this.player.x - target.x) > step) {
                // Return to the aisle before switching doors.
                if (this.player.y < 570) dy = 1;
                else dx = Math.sign(target.x - this.player.x);
            } else {
                this.player.x = target.x;
                dy = -1;
            }
        }
        const distance = step / Math.max(1, Math.hypot(dx, dy));
        let nextX = Phaser.Math.Clamp(this.player.x + dx * distance, 390, 890);
        if (this.player.y < 570) {
            const door = PORTALS.find(portal => Math.abs(this.player.x - portal.x) <= WALK_HALF_WIDTH);
            if (door) nextX = Phaser.Math.Clamp(nextX, door.x - WALK_HALF_WIDTH, door.x + WALK_HALF_WIDTH);
        }
        const oldX = this.player.x;
        const oldY = this.player.y;
        this.player.x = nextX;
        const nearby = PORTALS.find(portal => Math.abs(this.player.x - portal.x) <= WALK_HALF_WIDTH);
        this.player.y = Phaser.Math.Clamp(this.player.y + dy * distance, nearby ? 470 : 570, 662);
        this.dog.setPosition(this.player.x + 96, this.player.y);
        const walking = this.player.x !== oldX || this.player.y !== oldY;
        if (walking && !this.reducedMotion) {
            this.player.play(this.playerAnimation, true);
            this.dog.play(this.dogAnimation, true);
        } else {
            this.player.stop();
            this.dog.stop();
        }
        this.shadow.setPosition(this.player.x + 42, this.player.y - 2);
        if (nearby && this.player.y <= DOOR_Y) this.enterPortal(nearby);
    }

    private enterPortal(portal: typeof PORTALS[number]) {
        if (this.entering) return;
        this.entering = true;
        this.player.stop().setTexture(this.playerTexture);
        this.dog.stop().setTexture('category-dog');
        this.hint.setText(`${QUIZ_CATEGORIES[portal.category].label} 출발!`);
        const start = () => this.scene.start('GameScene', { category: portal.category });
        if (this.reducedMotion) { start(); return; }
        this.tweens.add({ targets: this.shadow, alpha: 0, duration: 350 });
        this.tweens.add({ targets: this.dog, x: portal.x + 22, y: 440,
            displayWidth: 34, displayHeight: 46, alpha: 0, rotation: 0,
            duration: 480, ease: 'Cubic.In' });
        this.tweens.add({ targets: this.player, x: portal.x, y: 440,
            displayWidth: 43, displayHeight: 63, alpha: 0, rotation: 0,
            duration: 480, ease: 'Cubic.In', onComplete: start });
    }
}
