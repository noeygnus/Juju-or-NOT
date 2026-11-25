const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const ts = require('typescript');

// Exercise scene logic without WebGL; rendering remains a browser check.
const phaser = { Scene: class {}, Math: { Clamp: (value, min, max) => Math.max(min, Math.min(max, value)) } };
function load(file, dependencies = {}) {
    const source = fs.readFileSync(path.join(__dirname, '../src/features/game', file), 'utf8');
    const code = ts.transpileModule(source, { compilerOptions: {
        module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
    } }).outputText;
    const context = { exports: {}, window: { matchMedia: () => ({ matches: true }) }, require: name => {
        if (name === 'phaser') return phaser;
        if (dependencies[name]) return dependencies[name];
        throw new Error(`Unexpected dependency: ${name}`);
    } };
    vm.runInNewContext(code, context);
    return context.exports;
}
const questions = load('questions.ts');
const { CategoryScene } = load('scenes/CategoryScene.ts', { '../questions': questions });
let savedNotes = [];
const { GameScene } = load('scenes/GameScene.ts', {
    '../questions': questions, '../../../shared/lib/wrongNotes': { appendWrongNotes: notes => { savedNotes = notes; return true; } }
});

test('economy result overlay keeps wrong notes and reward totals', () => {
    const scene = new GameScene();
    scene.init({ category: 'economy' });
    const question = scene.questions[0];
    scene.answers = [{ question: question.question, selected: question.choices[0],
        correct: question.choices[1], explanation: question.explanation, isCorrect: false }];
    scene.coinMoney = 1000;
    scene.quizMoney = 50000;
    scene.physics = { pause() {} };
    const labels = [];
    scene.add = { container: uiElement, image: uiElement, rectangle: uiElement };
    scene.createCelebration = () => {};
    scene.createHudFrame = uiElement;
    scene.text = (_x, _y, text) => { labels.push(text); return uiElement(); };
    scene.finishGame();
    assert.equal(scene.ended, true);
    assert.ok(labels.includes('76,500원'));
    assert.equal(savedNotes.length, 1);
    assert.equal(savedNotes[0].category, questions.QUIZ_CATEGORIES.economy.noteCategory);
    assert.equal(savedNotes[0].selectedAnswer, scene.questions[0].choices[0]);
    assert.equal(savedNotes[0].correctAnswer, scene.questions[0].choices[1]);
});

function uiElement() {
    const item = { width: 100 };
    for (const method of ['setDepth', 'setOrigin', 'setInteractive', 'setStrokeStyle', 'setStroke',
        'setFixedSize', 'setWordWrapWidth', 'setAlign', 'setDisplaySize', 'add', 'setText',
        'setScale', 'setFontSize', 'setTexture', 'setAlpha', 'on', 'setRotation', 'clearTint']) item[method] = () => item;
    return item;
}

test('Enter and click together dismiss feedback only once; repeat keys are ignored', () => {
    const scene = new GameScene();
    const handlers = {};
    let click, advances = 0, destroyed = 0;
    scene.add = {
        container: () => Object.assign(uiElement(), { destroy: () => destroyed++ }),
        rectangle: () => Object.assign(uiElement(), { once: (_event, fn) => click = fn }),
        zone: () => Object.assign(uiElement(), { once: (_event, fn) => click = fn })
    };
    scene.text = uiElement;
    scene.createHudFrame = uiElement;
    scene.fitQuizText = () => {};
    scene.input = { keyboard: { on: (key, fn) => handlers[key] = fn, off: key => delete handlers[key] } };
    scene.continueAfterFeedback = () => advances++;
    scene.showExplanation('Feedback');
    const enter = handlers['keydown-ENTER'];
    enter({ repeat: true });
    assert.equal(advances, 0);
    enter({ repeat: false });
    click();
    enter({ repeat: false });
    assert.equal(advances, 1);
    assert.equal(destroyed, 1);
    assert.equal(handlers['keydown-ENTER'], undefined);
});

test('new question resets both player and physics body away from answer contact', () => {
    const scene = new GameScene();
    scene.init({ category: 'entertainment' });
    scene.questionIndex = 1;
    scene.selectedLane = 2;
    scene.player = Object.assign(uiElement(), {
        x: 1510, y: 806,
        setPosition(x, y) { this.x = x; this.y = y; return this; },
        body: { reset(x, y) { this.x = x; this.y = y; } }
    });
    scene.coins = scene.bags = scene.birds = { getChildren: () => [] };
    let showCount = 0;
    scene.showQuestion = () => showCount++;
    scene.physics = { resume() {} };
    scene.time = { delayedCall: (_delay, callback) => callback() };
    scene.answering = true;
    scene.contactArmed = false;
    scene.continueAfterFeedback(0);
    assert.equal(scene.selectedLane, 1);
    assert.equal(scene.player.x, 200);
    assert.equal(scene.player.body.x, 200);
    assert.equal(scene.player.y, scene.player.body.y);
    assert.equal(scene.contactArmed, true);
    assert.equal(scene.answering, false);
    assert.equal(showCount, 1);
});

function lobby() {
    const scene = new CategoryScene();
    scene.player = { x: 640, y: 648,
        play() { return this; }, stop() { return this; },
        setTexture() { return this; }, setFlipX() { return this; } };
    scene.shadow = { setPosition() {} };
    scene.hint = { setText() {} };
    scene.cursors = Object.fromEntries(['up', 'down', 'left', 'right'].map(key => [key, { isDown: false }]));
    scene.wasd = Object.fromEntries(['up', 'down', 'left', 'right'].map(key => [key, { isDown: false }]));
    scene.reducedMotion = true;
    const starts = [];
    scene.scene = { start: (name, data) => starts.push({ name, category: data.category }) };
    return { scene, starts };
}
function frames(scene, count = 100) {
    for (let i = 0; i < count; i++) scene.update(i * 16, 16);
}

test('waiting or walking into the wall between portals never starts a game', () => {
    const { scene, starts } = lobby();
    frames(scene, 1000);
    assert.equal(starts.length, 0);
    scene.cursors.up.isDown = true;
    frames(scene);
    assert.equal(scene.player.y, 570);
    assert.equal(starts.length, 0);
});

for (const [index, category] of ['economy', 'entertainment'].entries()) {
    test(`click route enters ${category} exactly once`, () => {
        const { scene, starts } = lobby();
        scene.destination = index;
        frames(scene, 200);
        assert.deepEqual(starts, [{ name: 'GameScene', category }]);
    });
    test(`arrow keys enter ${category}`, () => {
        const { scene, starts } = lobby();
        const key = index === 0 ? 'left' : 'right';
        scene.cursors[key].isDown = true;
        frames(scene, 36);
        scene.cursors[key].isDown = false;
        scene.cursors.up.isDown = true;
        frames(scene);
        assert.deepEqual(starts, [{ name: 'GameScene', category }]);
    });
}

for (const [index, category] of ['economy', 'entertainment'].entries()) {
    test(`WASD keys enter ${category}`, () => {
        const { scene, starts } = lobby();
        const key = index === 0 ? 'left' : 'right';
        scene.wasd[key].isDown = true;
        frames(scene, 36);
        scene.wasd[key].isDown = false;
        scene.wasd.up.isDown = true;
        frames(scene);
        assert.deepEqual(starts, [{ name: 'GameScene', category }]);
    });
}

test('keyboard input cancels automatic movement', () => {
    const { scene, starts } = lobby();
    scene.destination = 0;
    scene.cursors.down.isDown = true;
    frames(scene);
    assert.equal(scene.destination, null);
    assert.equal(starts.length, 0);
});

test('switching portals from inside a doorway returns through the aisle', () => {
    const { scene, starts } = lobby();
    scene.player.x = 488;
    scene.player.y = 540;
    scene.destination = 1;
    frames(scene, 200);
    assert.deepEqual(starts, [{ name: 'GameScene', category: 'entertainment' }]);
});

test('scene initialization and retry data select distinct complete question banks', () => {
    const scene = new GameScene();
    for (const category of ['entertainment', 'economy', 'entertainment']) {
        scene.init({ category });
        assert.equal(scene.questions, questions.QUIZ_CATEGORIES[category].questions);
        assert.equal(scene.questions.length, 5);
        for (const question of scene.questions) {
            assert.equal(question.choices.length, 3);
            assert.ok(question.choices[question.answer]);
            assert.ok(question.explanation.length > 10);
            assert.ok(!question.question.includes('??'));
        }
    }
    assert.notDeepEqual(questions.QUIZ_CATEGORIES.economy.questions,
        questions.QUIZ_CATEGORIES.entertainment.questions);
});
