// Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved.
// Drishti Rachana. Proprietary: see the LICENSE file at the root of this repository.
//
// ViewModels of contract 1.13 for the painter's Node tests, written by hand in the shapes of viewmodel-1.13.schema.json (Dataset.job,
// ProgressData, FormField.upload, ViewModel.on.notice, AppView.notices) and of the level 1.13 view and fire cases (conformance/1/sutra/
// level-1-13/views.yaml, conformance/1/fire/level-1-13.yaml): the same runs, contracts and notices, in the shapes of the merged
// spec/1/viewmodel.schema.json (ProgressData.on, NoticeOn, EffectView.app, Dataset.key). Until the checked-in runtime bundles are rebuilt
// from the 1.13 compiler, these stand for its answers. Synthetic data only.

export const RUNS = Object.freeze([
  { id: 'r2', state: 'running', step: 2, of: 3, percent: 40, words: 'Checking 2 of 5 files', started: '2026-01-15T09:00:00Z', by: 'ana' },
  { id: 'r1', state: 'done', step: 3, of: 3, words: 'Loaded 1200 rows', started: '2026-01-14T09:00:00Z', ended: '2026-01-14T09:04:00Z', by: 'ana', result: { rows: 1200 } }
]);

/** The view of the case a-job-entry-and-its-progress-panel, with the end lists of a-run-that-ends-runs-its-list. */
export function progressView(runs) {
  return {
    contract: '1.13', title: { id: 'home' }, strip: [], keys: [], app: { name: 'ops', version: 1, page: 'home' },
    datasets: {
      runs: { job: { action: 'loads.run', scope: 'mine', last: 5 }, rows: JSON.parse(JSON.stringify(runs || RUNS)) },
      history: { fields: [{ name: 'ID' }], values: [], key: ['ID'] }
    },
    panels: [{
      id: 'load-progress', kind: 'progress', data: { dataset: 'runs', steps: ['Read', 'Check', 'Write'], cancel: true,
        on: {                                                                         // ProgressData.on: as written, evaluated over the run by the runtime
          done: [{ do: 'refresh', scope: 'data', names: ['history'] }, { do: 'notify', text: 'Loaded ${@.words}' }],
          failed: [{ do: 'notify', text: 'The load failed: ${@.words}', tone: 'bad' }]
        } }
    }]
  };
}

/** The upload field of the case an-upload-field (FormField.upload; accept defaults to the contract's). */
export const UPLOAD_FIELD = Object.freeze({ id: 'file', label: 'File', type: 'file', upload: { action: 'loads.file', multiple: 1 }, accept: ['.jsonl', '.gz', '.zip'] });
export const UPLOAD_FIELD_MANY = Object.freeze({ id: 'files', label: 'Files', type: 'file', upload: { action: 'loads.file', multiple: 3 }, accept: ['.jsonl', '.gz', '.zip'] });

/** The reply of the case an-upload-reply-fills-the-field, as a host's server might send it (with a hash the page must never hold). */
export const REPLY = Object.freeze({ handle: 'h-7f3a', name: 'trades.jsonl.gz', bytes: 1024, mediaType: 'application/gzip', checks: [], sha256: 'ab'.repeat(32) });

/** The view of the case a-notice-heard: the application's notice kinds and the page's on.notice. */
export function noticeView(contract) {
  return {
    contract: contract || '1.13', title: { id: 'home' }, strip: [], keys: [],
    app: { name: 'ops', version: 1, page: 'home', notices: [
      { kind: 'approvals.waiting', title: 'A request waits for you', fields: { request: 'text', user: 'text' } },
      { kind: 'loads.failed', title: 'A load failed', fields: { load: 'text', reason: 'text' } }] },
    datasets: { requests: { fields: [{ name: 'ID' }], values: [], key: ['ID'] } },
    panels: [{ id: 't', kind: 'table', data: { columns: ['Id'], rows: [] }, empty: true }],
    on: { notice: [
      { kind: 'approvals.waiting', do: [{ do: 'refresh', scope: 'data', names: ['requests'] }, { do: 'notify', text: 'A request waits for you: ana' }] },
      { kind: 'loads.failed', do: [{ do: 'notify', text: 'Failed' }] }] }
  };
}

export const BOARD = { id: 'tasks', kind: 'board', title: 'Tasks', data: { dataset: 'tasks', id: 'ID', column: 'STAGE', title: 'NAME', columns: [{ value: 'todo', label: 'To do' }, { value: 'doing', label: 'Doing' }, { value: 'done', label: 'Done' }] },
  drag: { as: 'task' }, on: { move: [{ do: 'host', action: 'tasks.move', withEvent: { id: 'key', stage: 'to' }, contract: { mode: 'write' } }, { do: 'refresh', scope: 'page' }] } };
export const LIST = { id: 'queue', kind: 'table', title: 'Queue', rowKey: 'ID', reorder: true, data: { dataset: 'tasks' },
  on: { reorder: [{ do: 'host', action: 'tasks.reorder', withEvent: { id: 'key', before: 'before' }, contract: { mode: 'write' } }] } };
export const BIN = { id: 'bin', kind: 'table', title: 'Bin', data: { dataset: 'bin' }, drop: { accepts: ['task'] }, on: { drop: [{ do: 'set', state: 'dropped', event: 'key' }] } };
export const TREE = { id: 'org', kind: 'tree', title: 'Org', reparent: true, data: { dataset: 'org', node: 'N', parent: 'P', label: 'NAME' }, on: { move: [{ do: 'host', action: 'org.move', withEvent: { node: 'key', parent: 'parent' }, contract: { mode: 'write' } }] } };
/** The view of the drag cases: a board whose cards are a task type, a reorderable list, a bin that takes tasks, a tree with reparent. */
export const dragView = () => ({
  contract: '1.13', title: { id: 'home' }, strip: [], keys: [], app: { name: 'ops', version: 1, page: 'home' },
  datasets: {
    tasks: { fields: [{ name: 'ID' }, { name: 'NAME' }, { name: 'STAGE' }], values: [['t1', 'Read', 'todo'], ['t2', 'Check', 'todo'], ['t3', 'Write', 'doing']], key: ['ID'] },
    bin: { fields: [{ name: 'ID' }], values: [] },
    org: { rows: [{ N: 'a', P: '', NAME: 'Top' }, { N: 'b', P: 'a', NAME: 'Desk' }, { N: 'c', P: 'b', NAME: 'Book' }] }
  },
  panels: [BOARD, LIST, BIN, TREE]
});
