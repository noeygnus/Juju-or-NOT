import * as Phaser from 'phaser';
import { GameScene } from './scenes/GameScene';
import { CategoryScene } from './scenes/CategoryScene';

const config: Phaser.Types.Core.GameConfig = {
    type: Phaser.AUTO,
    width: 1280,
    height: 720,
    parent: 'game-container',
    backgroundColor: '#168de8',
    pixelArt: false,
    antialias: true,
    render: {
        antialias: true,
        roundPixels: true
    },
    physics: {
        default: 'arcade',
        arcade: { debug: false }
    },
    scale: {
        mode: Phaser.Scale.FIT,
        autoCenter: Phaser.Scale.CENTER_BOTH
    },
    scene: [CategoryScene, GameScene]
};

export default function startGame(parent: string | HTMLElement) {
    return new Phaser.Game({ ...config, parent });
}
