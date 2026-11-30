/**
 * Home Goals card & Home Feed card controller + pure helpers.
 * Degrades gracefully (shows nothing extra, never crashes) when Sprite
 * returns 404/401/network error.
 */

import { createIcon, iconMarkup } from './icons.js';
import { isSafeHttpUrl } from './tools.js';
import { normalizeFeedTopics } from './settings.js';

/**
 * Clamp a goal progress value to an integer in 0..100.
 *
 * @param {unknown} value
 * @returns {number}
 */
export function clampGoalProgress(value) {
  const num = Number(value);
  if (!Number.isFinite(num)) return 0;
  return Math.max(0, Math.min(100, Math.round(num)));
}

/**
 * Normalize and sanitize `/v1/feed` sections, filtering unsafe URLs.
 *
 * @param {unknown} rawSections
 * @returns {Array<{ topic: string, results: Array<{ title: string, url: string, snippet: string, published: string | null }> }>}
 */
export function sanitizeFeedSections(rawSections) {
  if (!Array.isArray(rawSections)) return [];
  const out = [];
  for (const sec of rawSections) {
    if (!sec || typeof sec !== 'object') continue;
    const topic = String(sec.topic ?? '').trim();
    if (!topic) continue;
    const rawResults = Array.isArray(sec.results) ? sec.results : [];
    const results = [];
    for (const r of rawResults) {
      if (!r || !isSafeHttpUrl(r.url)) continue;
      results.push({
        title: String(r.title || r.url).trim(),
        url: r.url,
        snippet: String(r.snippet ?? '').trim(),
        published: r.published ? String(r.published) : null,
      });
    }
    out.push({ topic, results });
  }
  return out;
}

/**
 * Create the Home Goals & Feed controller.
 *
 * @param {{
 *   spriteApi: any,
 *   isSpriteOnline: () => boolean,
 *   getSettings: () => { feedTopics?: string[] },
 *   showToast: (opts: any) => void,
 *   refreshTimeline: () => Promise<void>,
 *   openSettingsFeed: () => void,
 *   openChatWithPrompt: (prompt: string) => void,
 *   onStateChange: () => void,
 * }} deps
 */
export function createGoalsFeedController(deps) {
  const {
    spriteApi,
    isSpriteOnline,
    getSettings,
    showToast,
    refreshTimeline,
    openSettingsFeed,
    openChatWithPrompt,
    onStateChange,
  } = deps;

  let goalsState = {
    loaded: false,
    unavailable: false,
    goals: [],
    addOpen: false,
  };

  let feedState = {
    loaded: false,
    loading: false,
    unavailable: false,
    sections: [],
  };

  async function refreshGoals() {
    if (!isSpriteOnline()) {
      goalsState.loaded = false;
      onStateChange();
      return;
    }
    try {
      const goals = await spriteApi.listGoals();
      goalsState = {
        ...goalsState,
        loaded: true,
        unavailable: false,
        goals: Array.isArray(goals) ? goals : [],
      };
    } catch {
      goalsState = {
        ...goalsState,
        loaded: false,
        unavailable: true,
        goals: [],
      };
    }
    onStateChange();
  }

  async function refreshFeed() {
    if (!isSpriteOnline()) {
      feedState.loading = false;
      feedState.loaded = false;
      onStateChange();
      return;
    }
    const topics = normalizeFeedTopics(getSettings()?.feedTopics);
    feedState.loading = true;
    onStateChange();
    try {
      const data = await spriteApi.getFeed(topics);
      feedState = {
        loaded: true,
        loading: false,
        unavailable: false,
        sections: sanitizeFeedSections(data?.sections),
      };
    } catch {
      feedState = {
        loaded: false,
        loading: false,
        unavailable: true,
        sections: [],
      };
    }
    onStateChange();
  }

  function buildGoalsCard() {
    if (goalsState.unavailable || (!isSpriteOnline() && !goalsState.loaded)) {
      return null;
    }

    const article = document.createElement('article');
    article.className = 'home-card';
    article.id = 'home-card-goals';

    const header = document.createElement('header');
    header.className = 'home-card-header';

    const iconBox = document.createElement('span');
    iconBox.className = 'home-card-icon';
    iconBox.append(createIcon('activity', 19));

    const heading = document.createElement('h2');
    heading.textContent = 'Goals';

    const addToggleBtn = document.createElement('button');
    addToggleBtn.type = 'button';
    addToggleBtn.className = 'btn-secondary btn-sm goal-add-toggle';
    addToggleBtn.innerHTML = `${iconMarkup('plus', 14)}<span>${
      goalsState.addOpen ? 'Close' : 'Add goal'
    }</span>`;
    addToggleBtn.addEventListener('click', () => {
      goalsState.addOpen = !goalsState.addOpen;
      onStateChange();
    });

    header.append(iconBox, heading, addToggleBtn);

    const body = document.createElement('div');
    body.className = 'home-card-body';

    if (goalsState.addOpen) {
      const form = document.createElement('form');
      form.className = 'goal-add-form';
      form.innerHTML = `
        <label class="field-group">
          <span>Goal title</span>
          <input type="text" name="title" placeholder="e.g. Emergency kit ready" maxlength="160" required />
        </label>
        <div class="form-row">
          <label class="field-group">
            <span>Target date</span>
            <input type="date" name="target_date" />
          </label>
          <label class="field-group">
            <span>Progress (%)</span>
            <input type="number" name="progress" min="0" max="100" value="0" />
          </label>
        </div>
        <label class="field-group">
          <span>Notes</span>
          <input type="text" name="notes" placeholder="Optional next step" maxlength="400" />
        </label>
        <div class="form-footer form-footer--end">
          <button type="button" class="btn-ghost btn-sm" data-cancel-goal>Cancel</button>
          <button type="submit" class="btn-primary btn-sm">Save goal</button>
        </div>
      `;

      form.querySelector('[data-cancel-goal]')?.addEventListener('click', () => {
        goalsState.addOpen = false;
        onStateChange();
      });

      form.addEventListener('submit', async (e) => {
        e.preventDefault();
        const fd = new FormData(form);
        const title = String(fd.get('title') ?? '').trim();
        const targetDate = String(fd.get('target_date') ?? '').trim() || null;
        const progress = clampGoalProgress(fd.get('progress'));
        const notes = String(fd.get('notes') ?? '').trim();
        if (!title) return;

        const submitBtn = form.querySelector('button[type="submit"]');
        if (submitBtn) submitBtn.disabled = true;
        try {
          const created = await spriteApi.createGoal({
            title,
            target_date: targetDate,
            progress,
            notes,
          });
          goalsState.addOpen = false;
          await Promise.all([refreshGoals(), refreshTimeline()]);
          showToast({
            message: `Added goal "${title}"`,
            checkpointId: created?.checkpoint_id || null,
            onUndone: () => refreshGoals(),
          });
        } catch {
          if (submitBtn) submitBtn.disabled = false;
        }
      });

      body.append(form);
    }

    if (goalsState.goals.length === 0) {
      const empty = document.createElement('p');
      empty.className = 'home-meta';
      empty.textContent = 'No household goals yet. Add a goal to track progress together.';
      body.append(empty);
    } else {
      const list = document.createElement('div');
      list.className = 'goals-list';

      for (const goal of goalsState.goals) {
        const pct = clampGoalProgress(goal.progress);
        const row = document.createElement('div');
        row.className = `goal-item${goal.done ? ' goal-item--done' : ''}`;

        const top = document.createElement('div');
        top.className = 'goal-item__top';

        const titleSpan = document.createElement('span');
        titleSpan.className = 'goal-item__title';
        titleSpan.textContent = goal.title;

        const pctBadge = document.createElement('span');
        pctBadge.className = `badge badge--compact ${goal.done ? 'badge--on-device' : 'badge--private'}`;
        pctBadge.textContent = goal.done ? 'Done' : `${pct}%`;

        top.append(titleSpan, pctBadge);

        const bar = document.createElement('progress');
        bar.className = 'goal-progress';
        bar.max = 100;
        bar.value = goal.done ? 100 : pct;
        bar.setAttribute('aria-label', `Progress for ${goal.title}`);

        row.append(top, bar);

        if (goal.target_date || goal.notes) {
          const meta = document.createElement('p');
          meta.className = 'home-meta goal-item__meta';
          const parts = [];
          if (goal.target_date) parts.push(`Target ${goal.target_date}`);
          if (goal.notes) parts.push(goal.notes);
          meta.textContent = parts.join(' · ');
          row.append(meta);
        }

        const controls = document.createElement('div');
        controls.className = 'goal-item__controls';

        const range = document.createElement('input');
        range.type = 'range';
        range.min = '0';
        range.max = '100';
        range.step = '5';
        range.value = String(goal.done ? 100 : pct);
        range.className = 'goal-range';
        range.setAttribute('aria-label', `Update progress for ${goal.title}`);
        range.disabled = Boolean(goal.done);

        range.addEventListener('input', () => {
          const nextPct = clampGoalProgress(range.value);
          bar.value = nextPct;
          if (!goal.done) pctBadge.textContent = `${nextPct}%`;
        });

        range.addEventListener('change', async () => {
          const nextPct = clampGoalProgress(range.value);
          range.disabled = true;
          try {
            const updated = await spriteApi.updateGoal(goal.id, {
              progress: nextPct,
              done: nextPct >= 100 ? true : Boolean(goal.done),
            });
            await Promise.all([refreshGoals(), refreshTimeline()]);
            showToast({
              message: `Updated "${goal.title}" to ${nextPct}%`,
              checkpointId: updated?.checkpoint_id || null,
              onUndone: () => refreshGoals(),
            });
          } catch {
            range.disabled = Boolean(goal.done);
          }
        });

        const doneBtn = document.createElement('button');
        doneBtn.type = 'button';
        doneBtn.className = 'btn-secondary btn-sm';
        doneBtn.innerHTML = `${iconMarkup('check', 13)}<span>${
          goal.done ? 'Reopen' : 'Mark done'
        }</span>`;
        doneBtn.addEventListener('click', async () => {
          doneBtn.disabled = true;
          const nextDone = !goal.done;
          try {
            const updated = await spriteApi.updateGoal(goal.id, {
              done: nextDone,
              progress: nextDone ? 100 : pct === 100 ? 50 : pct,
            });
            await Promise.all([refreshGoals(), refreshTimeline()]);
            showToast({
              message: nextDone ? `Marked "${goal.title}" done` : `Reopened "${goal.title}"`,
              checkpointId: updated?.checkpoint_id || null,
              onUndone: () => refreshGoals(),
            });
          } catch {
            doneBtn.disabled = false;
          }
        });

        const delBtn = document.createElement('button');
        delBtn.type = 'button';
        delBtn.className = 'icon-button goal-delete-btn';
        delBtn.title = `Delete ${goal.title}`;
        delBtn.setAttribute('aria-label', `Delete ${goal.title}`);
        delBtn.innerHTML = iconMarkup('trash', 15);
        delBtn.addEventListener('click', async () => {
          delBtn.disabled = true;
          try {
            const deleted = await spriteApi.deleteGoal(goal.id);
            await Promise.all([refreshGoals(), refreshTimeline()]);
            showToast({
              message: `Deleted goal "${goal.title}"`,
              checkpointId: deleted?.checkpoint_id || null,
              onUndone: () => refreshGoals(),
            });
          } catch {
            delBtn.disabled = false;
          }
        });

        controls.append(range, doneBtn, delBtn);
        row.append(controls);
        list.append(row);
      }

      body.append(list);
    }

    const footer = document.createElement('footer');
    footer.className = 'home-footer';
    const links = document.createElement('div');
    links.className = 'home-card-links';

    const refreshBtn = document.createElement('button');
    refreshBtn.type = 'button';
    refreshBtn.className = 'home-link';
    refreshBtn.textContent = 'Refresh goals';
    refreshBtn.addEventListener('click', () => refreshGoals());

    const askBtn = document.createElement('button');
    askBtn.type = 'button';
    askBtn.className = 'home-link';
    askBtn.innerHTML = `${iconMarkup('message', 14)}<span>Ask about goals</span>`;
    askBtn.addEventListener('click', () =>
      openChatWithPrompt('Help me break down our household goals into small weekly steps.')
    );

    links.append(refreshBtn, askBtn);
    footer.append(links);

    article.append(header, body, footer);
    return article;
  }

  function buildFeedCard() {
    if (feedState.unavailable || (!isSpriteOnline() && !feedState.loaded)) {
      return null;
    }

    const topics = normalizeFeedTopics(getSettings()?.feedTopics);
    const article = document.createElement('article');
    article.className = 'home-card';
    article.id = 'home-card-feed';

    const header = document.createElement('header');
    header.className = 'home-card-header';

    const iconBox = document.createElement('span');
    iconBox.className = 'home-card-icon';
    iconBox.append(createIcon('globe', 19));

    const heading = document.createElement('h2');
    heading.textContent = 'Feed';

    const refreshHeaderBtn = document.createElement('button');
    refreshHeaderBtn.type = 'button';
    refreshHeaderBtn.className = 'btn-secondary btn-sm feed-refresh-btn';
    refreshHeaderBtn.disabled = feedState.loading;
    refreshHeaderBtn.innerHTML = `${iconMarkup('refresh', 14)}<span>${
      feedState.loading ? 'Refreshing…' : 'Refresh'
    }</span>`;
    refreshHeaderBtn.addEventListener('click', () => refreshFeed());

    header.append(iconBox, heading, refreshHeaderBtn);

    const body = document.createElement('div');
    body.className = 'home-card-body';

    if (feedState.loading && feedState.sections.length === 0) {
      const loadingMsg = document.createElement('p');
      loadingMsg.className = 'home-meta';
      loadingMsg.textContent = 'Loading topic digest…';
      body.append(loadingMsg);
    } else if (feedState.sections.length === 0) {
      const emptyMsg = document.createElement('p');
      emptyMsg.className = 'home-meta';
      emptyMsg.textContent = `Topics: ${topics.join(' · ')}. Click Refresh to fetch the latest links.`;
      body.append(emptyMsg);
    } else {
      const sectionsWrap = document.createElement('div');
      sectionsWrap.className = 'feed-sections';

      for (const sec of feedState.sections) {
        const secEl = document.createElement('section');
        secEl.className = 'feed-section';

        const secTitle = document.createElement('h3');
        secTitle.className = 'feed-section__title';
        secTitle.textContent = sec.topic;
        secEl.append(secTitle);

        if (sec.results.length === 0) {
          const none = document.createElement('p');
          none.className = 'home-meta';
          none.textContent = 'No links available right now.';
          secEl.append(none);
        } else {
          const ul = document.createElement('ul');
          ul.className = 'feed-link-list';
          for (const item of sec.results) {
            const li = document.createElement('li');
            const a = document.createElement('a');
            a.className = 'feed-link';
            a.href = item.url;
            a.target = '_blank';
            a.rel = 'noopener noreferrer';

            const tSpan = document.createElement('span');
            tSpan.className = 'feed-link__title';
            tSpan.textContent = item.title;
            a.append(tSpan);

            a.insertAdjacentHTML('beforeend', iconMarkup('external', 12));
            li.append(a);

            if (item.snippet) {
              const snip = document.createElement('p');
              snip.className = 'feed-link__snippet';
              snip.textContent = item.snippet;
              li.append(snip);
            }
            ul.append(li);
          }
          secEl.append(ul);
        }
        sectionsWrap.append(secEl);
      }
      body.append(sectionsWrap);
    }

    const footer = document.createElement('footer');
    footer.className = 'home-footer';
    const links = document.createElement('div');
    links.className = 'home-card-links';

    const refreshLink = document.createElement('button');
    refreshLink.type = 'button';
    refreshLink.className = 'home-link';
    refreshLink.textContent = 'Refresh feed';
    refreshLink.addEventListener('click', () => refreshFeed());

    const settingsLink = document.createElement('button');
    settingsLink.type = 'button';
    settingsLink.className = 'home-link';
    settingsLink.innerHTML = `${iconMarkup('settings', 14)}<span>Edit topics</span>`;
    settingsLink.addEventListener('click', () => openSettingsFeed());

    links.append(refreshLink, settingsLink);
    footer.append(links);

    article.append(header, body, footer);
    return article;
  }

  return {
    refreshGoals,
    refreshFeed,
    buildGoalsCard,
    buildFeedCard,
  };
}
