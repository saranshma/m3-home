// Picking a screenshot re-seeds the page's colours from it, as the launcher does with artwork.
const root = document.documentElement;
const shot = document.getElementById('shot');
const tabs = [...document.querySelectorAll('[role=tab]')];
let hue = 24, asked = 0;

function pick(tab) {
  for (const t of tabs) {
    t.setAttribute('aria-selected', t === tab);
    t.tabIndex = t === tab ? 0 : -1;
  }
  document.getElementById('screen').setAttribute('aria-labelledby', tab.id);
  const { img, h, alt, say } = tab.dataset;
  const next = new Image(), turn = ++asked;
  next.sizes = shot.sizes;
  next.srcset = `img/${img}-800.jpg 800w, img/${img}.jpg 1600w`;
  next.src = `img/${img}.jpg`;
  next.decode().catch(() => {}).then(() => {
    if (turn !== asked) return;               // another one was picked while this loaded
    shot.srcset = next.srcset;
    shot.src = next.src;
    shot.alt = alt;
    document.getElementById('say').textContent = say;
    hue += ((h - hue) % 360 + 540) % 360 - 180;   // the short way round the colour wheel
    root.style.setProperty('--h', hue);
  });
}

tabs.forEach((tab, i) => {
  tab.addEventListener('click', () => pick(tab));
  tab.addEventListener('keydown', e => {
    const to = { ArrowRight: i + 1, ArrowLeft: i - 1, Home: 0, End: tabs.length - 1 }[e.key];
    if (to === undefined || !tabs[to]) return;
    e.preventDefault();
    tabs[to].focus();
    pick(tabs[to]);
  });
});

document.getElementById('copy').addEventListener('click', async () => {
  const pre = document.getElementById('prompt'), said = document.getElementById('copied');
  try {
    await navigator.clipboard.writeText(pre.textContent);
    said.textContent = 'Copied';
  } catch {
    getSelection().selectAllChildren(pre);
    said.textContent = 'Selected. Copy it with your keyboard.';
  }
});

const tip = document.querySelector('[data-tip]').dataset.tip;
if (tip.startsWith('https://')) {
  const button = document.getElementById('tipbtn');
  button.href = tip;
  button.hidden = false;
}
