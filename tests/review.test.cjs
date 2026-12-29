// Run with node --test tests/review.test.cjs. Exercise the WebView's own
// chess and review code without starting a browser or downloading Stockfish.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const html = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/index.html'), 'utf8');
const script = html.split('<script>')[1].split('</script>')[0];
const app = { window: {} };
vm.runInNewContext(
  script.slice(0, script.indexOf('var boardEl')) +
  script.slice(script.indexOf('var REVIEW_VERSION'), script.indexOf('async function runReview')) +
  script.slice(script.indexOf('function currentReview'), script.indexOf('function saveCurrentGame')),
  app
);

function move(fen, san) {
  const board = app.importPosition(fen);
  return app.recordOf(board, board.moveFromSan(san));
}

test('book follows actual lines, including captures, and stops on a deviation', () => {
  const { moves } = app.parsePgn('1. e4 d5 2. exd5 Qxd5 3. Nc3 Qd8 4. h3');
  const scores = Array.from({ length: moves.length + 1 }, () => ({ wcp: 0 }));
  const review = app.classifyAll(moves, scores);
  assert.deepEqual(Array.from(review.classes.slice(0, 6)), Array(6).fill('book'));
  assert.notEqual(review.classes[6], 'book');
  assert.equal(review.eloW, null);
  assert.ok(app.currentReview(review, 7));
  assert.ok(!app.currentReview({ ...review, version: undefined }, 7));
});

test('grade by the mover’s chances and distinguish a lost advantage from a routine conversion', () => {
  for (const [color, sign] of [['w', 1], ['b', -1]]) {
    const grade = (before, after) => app.gradeMove(
      { color, uci: 'a2a3' }, null, { wcp: before * sign }, { wcp: after * sign }, false
    ).cls;
    assert.equal(grade(0, -25), 'good');
    assert.equal(grade(0, -75), 'inaccuracy');
    assert.equal(grade(0, -150), 'mistake');
    assert.equal(grade(0, -300), 'blunder');
    assert.equal(grade(1200, 900), 'good');
    assert.equal(grade(99990, 0), 'blunder');
    assert.equal(grade(0, -99990), 'blunder');
    assert.equal(grade(99990, 99950), 'good');
  }
});

test('same-search alternatives take precedence over a fluctuating reply score', () => {
  const position = { wcp: 10, best: 'e2e4', second: 'd2d4', secondCp: 4 };
  const grade = uci => app.gradeMove({ uci, color: 'w' }, null, position, { wcp: -350 }, false);
  assert.equal(grade('e2e4').loss, 0);
  assert.equal(grade('d2d4').cls, 'best');
  assert.equal(grade('g2g4').cls, 'blunder');
});

test('exceptional labels require a strong alternative gap and legal material loss for a sacrifice', () => {
  const sacrifice = move('r1bq1rk1/ppp2ppp/2np4/8/5B2/2nBPN2/P1P2PPP/R2Q1RK1 w - - 0 11', 'Bxh7+');
  const position = { wcp: 15, best: sacrifice.uci, second: 'd1d2', secondCp: -84 };
  assert.equal(app.gradeMove(sacrifice, null, position, { wcp: 11 }, false).cls, 'brilliant');
  assert.equal(app.gradeMove(sacrifice, null, position, { wcp: -274 }, false).cls, 'best');
  const pinned = move('4k3/4p3/8/1N6/8/8/8/K3R3 w - - 0 1', 'Nd6+');
  assert.equal(app.isSacrifice(pinned), false);
  const onlyGood = { wcp: 0, best: pinned.uci, second: 'b5a3', secondCp: -300 };
  assert.equal(app.gradeMove(pinned, null, onlyGood, { wcp: 0 }, false).cls, 'great');
  const forced = { wcp: 0, best: pinned.uci, forced: true };
  assert.equal(app.gradeMove(pinned, null, forced, { wcp: -500 }, false).cls, 'best');
});

test('terminal positions score checkmate for the winner and stalemate as a draw', async () => {
  const mate = await app.analyzeOnce('7k/6Q1/6K1/8/8/8/8/8 b - - 0 1');
  const draw = await app.analyzeOnce('7k/5Q2/6K1/8/8/8/8/8 b - - 0 1');
  assert.equal(mate.wcp, 100000);
  assert.equal(draw.wcp, 0);
});

test('rating requires meaningful decisions, uses the clock and bounds individual errors', () => {
  const game = app.parsePgn('[TimeControl "180+2"]\n[WhiteElo "2800"]\n1. e4');
  assert.equal(game.timeControl, 260);
  const clean = Array(20).fill({ before: 0, loss: 0 });
  const forced = Array(30).fill({ before: 0, loss: 0, forced: true });
  assert.equal(app.estimateElo(clean.slice(0, 7).concat(forced)), null);
  assert.equal(app.estimateElo(clean), app.estimateElo(clean.concat(forced)));
  assert.ok(app.estimateElo(clean, 60) > app.estimateElo(clean, 900));
  const poor = clean.map(() => ({ before: 0, loss: 20 }));
  const mixed = clean.concat({ before: 0, loss: 100 });
  assert.ok(app.estimateElo(clean) > app.estimateElo(mixed));
  assert.ok(app.estimateElo(mixed) > app.estimateElo(poor));
  assert.equal(app.estimateElo(mixed), app.estimateElo(clean.concat({ before: 0, loss: 40 })));
});

test('reject invalid imported positions before Stockfish 19 exits', () => {
  assert.throws(() => app.importPosition('4k3/8/8/8/8/8/8/4R2K w - - 0 1'), /in check/);
  assert.throws(() => app.importPosition('P3k3/8/8/8/8/8/8/7K w - - 0 1'), /Pawn/);
});
