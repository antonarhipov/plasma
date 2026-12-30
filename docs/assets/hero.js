// The hero illustration: lesson blocks fly from a pile, through the globe, into the week.
(function () {
  var stage = document.getElementById('stage');
  var pile = document.getElementById('pile');
  var globe = document.getElementById('globe');
  var scoreEl = document.getElementById('score');
  var button = document.getElementById('scramble');
  var blocks = Array.prototype.slice.call(document.querySelectorAll('#slots .blk'));
  var copy = document.getElementById('copy');

  copy.addEventListener('click', function () {
    var text = document.getElementById('cmd').textContent;
    var done = function () { copy.textContent = 'copied'; setTimeout(function () { copy.textContent = 'copy'; }, 1500); };
    if (navigator.clipboard) navigator.clipboard.writeText(text).then(done, function () {});
  });

  // Where each block sits in the pile: left, top (px inside the pile) and tilt (degrees).
  var SPOTS = [[14, 44, -11], [150, 30, 8], [70, 104, 4], [190, 118, -16], [6, 170, 13], [132, 190, -5], [40, 232, 9], [176, 54, 15]];
  var SCORES = ['-9hard/-31soft', '-7hard/-27soft', '-6hard/-22soft', '-4hard/-18soft', '-3hard/-12soft', '-2hard/-9soft', '-1hard/-5soft', '0hard/-2soft', '0hard/0soft'];
  var reduce = window.matchMedia('(prefers-reduced-motion: reduce)');
  var wide = window.matchMedia('(min-width: 901px)');
  var busy = false;
  var messy = false;

  function canPlay() { return wide.matches && !reduce.matches && typeof blocks[0].animate === 'function'; }

  function pileTransform(el, i) {
    var p = pile.getBoundingClientRect();
    var r = el.parentElement.getBoundingClientRect();
    var s = SPOTS[i % SPOTS.length];
    var scale = Math.min(1, (p.width - 20) / 310);
    return 'translate(' + (p.left + s[0] * scale - r.left) + 'px,' + (p.top + s[1] - r.top) + 'px) rotate(' + s[2] + 'deg)';
  }

  function globeTransform(el) {
    var g = globe.getBoundingClientRect();
    var r = el.parentElement.getBoundingClientRect();
    return 'translate(' + (g.left + g.width / 2 - r.left - r.width / 2) + 'px,' + (g.top + g.height / 2 - r.top - r.height / 2) + 'px) scale(.4) rotate(180deg)';
  }

  function settle() {
    blocks.forEach(function (b) { b.style.transform = ''; });
    scoreEl.textContent = SCORES[SCORES.length - 1];
    messy = false;
  }

  function scatter(animated) {
    messy = true;
    scoreEl.textContent = SCORES[0];
    return Promise.all(blocks.map(function (b, i) {
      var to = pileTransform(b, i);
      if (!animated) { b.style.transform = to; return null; }
      var a = b.animate([{ transform: 'none' }, { transform: to }], { duration: 500, delay: i * 40, easing: 'ease-in-out', fill: 'backwards' });
      return a.finished.then(function () { b.style.transform = to; });
    }));
  }

  function solve() {
    stage.classList.add('solving');
    var order = blocks.map(function (_, i) { return i; }).reverse();
    return order.reduce(function (chain, i, n) {
      return chain.then(function () {
        var b = blocks[i];
        var a = b.animate([{ transform: b.style.transform }, { transform: globeTransform(b), offset: 0.55 }, { transform: 'none' }], { duration: 620, easing: 'ease-in-out' });
        return a.finished.then(function () { b.style.transform = ''; scoreEl.textContent = SCORES[n + 1]; });
      });
    }, Promise.resolve()).then(function () { stage.classList.remove('solving'); messy = false; });
  }

  function run(animatedScatter) {
    if (busy) return;
    if (!canPlay()) { settle(); return; }
    busy = true; button.disabled = true;
    Promise.resolve(scatter(animatedScatter))
      .then(function () { return new Promise(function (ok) { setTimeout(ok, 700); }); })
      .then(solve)
      .then(function () { busy = false; button.disabled = false; });
  }

  button.addEventListener('click', function () { run(true); });
  window.addEventListener('resize', function () { if (!busy && messy) settle(); });
  reduce.addEventListener && reduce.addEventListener('change', function () { if (reduce.matches && !busy) settle(); });

  // First visit: start in the mess, then solve.
  if (document.fonts && document.fonts.ready) document.fonts.ready.then(function () { run(false); });
  else run(false);
})();
