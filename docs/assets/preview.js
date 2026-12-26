/* Constructed example only. The preview never saves or transmits entries. */
(() => {
  'use strict';

  const one = selector => document.querySelector(selector);
  const all = selector => document.querySelectorAll(selector);
  const goal = 2000;
  const drinks = all('.drinks button');
  const entries = [
    { drink: drinks[0], ml: 340, time: '13:40' },
    { drink: drinks[1], ml: 200, time: '11:30' },
    { drink: drinks[2], ml: 400, time: '09:10' },
    { drink: drinks[0], ml: 350, time: '07:50' }
  ];

  function select(button) {
    button.parentElement.querySelectorAll('button').forEach(item => {
      item.setAttribute('aria-pressed', String(item === button));
    });
  }

  all('[data-view]').forEach(button => {
    button.onclick = () => {
      const view = button.dataset.view;
      const control = one('.switcher [data-view="' + view + '"]');
      select(control);
      all('.app-page').forEach(page => { page.hidden = page.id !== view; });
      if (view === 'history') renderHistory();
      if (button !== control) control.focus({ preventScroll: true });
    };
  });

  all('[data-story]').forEach(button => {
    button.onclick = () => {
      select(button);
      const gallery = button.closest('.album');
      const name = (button.querySelector('b') || button).textContent;
      const src = button.querySelector('img').src;
      const image = one(gallery ? '.aquarium img' : '.reef img');
      image.src = src;
      image.alt = name;
      if (gallery) {
        one('#bay .app-row b').textContent = name;
        one('#bay p').textContent = button.dataset.story;
        one('.lagoon img').src = src;
        one('#today .app-tile img').src = src;
      } else {
        one('.story').textContent = name + ' · ' + button.dataset.story;
      }
    };
  });

  drinks.forEach(button => {
    button.onclick = () => {
      select(button);
      one('.cups').style.setProperty('--liquid', button.dataset.color);
    };
  });

  // Match the app's hundredths-of-a-millilitre accumulation before truncation.
  function total() {
    return Math.floor(entries.reduce((sum, e) => sum + e.ml * e.drink.dataset.ratio, 0) / 100);
  }

  function refresh() {
    const ml = total();
    const display = one('.amount strong');
    display.textContent = ml.toLocaleString('en-US');
    one('.progress b').textContent = Math.min(100, Math.floor(ml * 100 / goal)) + '%';
    one('.progress span').textContent = ml >= goal ? '今日已达标' : '还差 ' + (goal - ml) + ' ml';
    one('.track div').style.width = Math.min(100, ml * 100 / goal) + '%';
    if (!matchMedia('(prefers-reduced-motion: reduce)').matches) {
      display.animate([{ transform: 'translateY(.15em)', opacity: .4 }, { transform: 'none', opacity: 1 }], 250);
    }
  }

  const toast = one('.toast');
  let dismiss;
  function record(ml) {
    const drink = one('.drinks [aria-pressed="true"]');
    entries.unshift({ drink, ml, time: '14:20' });
    refresh();
    toast.hidden = false;
    toast.querySelector('span').textContent = '已记录' + drink.textContent + ' ' + ml + ' ml';
    clearTimeout(dismiss);
    dismiss = setTimeout(() => { toast.hidden = true; }, 5000);
  }

  one('.toast button').onclick = () => {
    entries.shift();
    toast.hidden = true;
    refresh();
  };
  all('[data-ml]').forEach(cup => { cup.onclick = () => record(Number(cup.dataset.ml)); });

  const dialog = one('dialog');
  one('.custom').onclick = () => {
    one('dialog form').reset();
    dialog.showModal();
  };
  one('dialog .secondary').onclick = () => dialog.close();
  one('dialog form').onsubmit = event => {
    event.preventDefault();
    record(one('dialog input').valueAsNumber);
    dialog.close();
  };

  function renderHistory() {
    const bars = all('.bars div');
    const ml = total();
    bars[6].dataset.total = ml;
    const week = Array.from(bars, bar => Number(bar.dataset.total));
    const max = Math.max(...week, goal) * 1.15;
    one('.bars').style.setProperty('--goal', (1 - goal / max) * 34 + 'cqw');
    bars.forEach((bar, i) => {
      bar.style.setProperty('--level', week[i] / max * 100 + '%');
      bar.style.setProperty('--tone', week[i] >= goal ? '#008776' : 'var(--blue)');
    });
    const sum = week.reduce((a, b) => a + b);
    one('.week strong').textContent = Math.floor(sum / 7) + ' ml';
    one('.week .app-row small').textContent = '达标 ' + week.filter(day => day >= goal).length + '/7 天';
    one('.sum').textContent = '合计 ' + sum + ' ml · 记录 7 天';
    one('.streak').textContent = '按当前目标 2000 ml 回算 · 连续达标 ' + (ml >= goal ? 1 : 0) + ' 天';
    one('.day-total').textContent = '折算补水 ' + ml + ' ml';
    const list = one('.records');
    list.replaceChildren();
    for (const { drink, ml, time } of entries) {
      const row = one('#entry').content.cloneNode(true);
      row.querySelector('i').append(drink.querySelector('svg').cloneNode(true));
      row.querySelector('i').style.setProperty('--drink', drink.dataset.color);
      row.querySelector('b').textContent = ml + ' ml';
      row.querySelector('small').textContent = drink.textContent + ' · ' + time;
      list.append(row);
    }
    list.scrollTop = 0;
  }
})();
