import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, writeFileSync, mkdirSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { readProjectText, makeRequest, requestApi } from './deepseek.mjs';

test('Only explicitly selected project text and AGENTS.md are included', () => {
  const root = mkdtempSync(path.join(tmpdir(), 'wok-deepseek-'));
  try {
    writeFileSync(path.join(root, 'AGENTS.md'), 'WOK 与 WOK步战不同。');
    writeFileSync(path.join(root, 'Example.java'), 'class Example {}');
    writeFileSync(path.join(root, 'unselected.txt'), 'Do not send me.');
    const request = makeRequest({ root, prompt: '审查代码', files: ['Example.java'] });
    const content = JSON.parse(request.messages[1].content);
    assert.deepEqual(content.files.map(file => file.name), ['AGENTS.md', 'Example.java']);
    assert.equal(content.task, '审查代码');
    assert.equal(request.max_tokens, 4096);
    assert.throws(() => makeRequest({ root, prompt: 'x', maxTokens: NaN }));
    assert.throws(() => makeRequest({ root, prompt: 'x'.repeat(200001) }), /exceeds/);
  } finally { rmSync(root, { recursive: true }); }
});

test('Private storage, outside-project paths, binary data and recognizable credentials are rejected', () => {
  const outer = mkdtempSync(path.join(tmpdir(), 'wok-deepseek-'));
  const root = path.join(outer, 'project');
  mkdirSync(root);
  try {
    writeFileSync(path.join(outer, 'outside.txt'), 'private');
    writeFileSync(path.join(root, '.env'), 'private');
    writeFileSync(path.join(root, 'Example.java'), 'sk-0123456789abcdef0123456789abcdef');
    writeFileSync(path.join(root, 'binary.txt'), Buffer.from([0, 1, 2]));
    mkdirSync(path.join(root, '.local'));
    writeFileSync(path.join(root, '.local/key.dpapi'), 'encrypted');
    assert.throws(() => readProjectText('../outside.txt', root), /inside/);
    assert.throws(() => readProjectText('.env', root), /private/);
    assert.throws(() => readProjectText('.local/key.dpapi', root), /private/);
    assert.throws(() => readProjectText('Example.java', root), /credentials/);
    assert.throws(() => readProjectText('binary.txt', root), /text/);
  } finally { rmSync(outer, { recursive: true }); }
});

test('API calls pin the official endpoint, disable redirects, and preserve Chinese', async () => {
  await requestApi('/chat/completions', 'fake-test-key', { text: '创伤治疗' }, async (url, init) => {
    assert.equal(url, 'https://api.deepseek.com/chat/completions');
    assert.equal(init.redirect, 'error');
    assert.equal(init.headers.Authorization, 'Bearer fake-test-key');
    assert.equal(JSON.parse(init.body).text, '创伤治疗');
    return { ok: true, json: async () => ({}) };
  });
});

test('Provider errors do not echo response bodies or credentials', async () => {
  await assert.rejects(requestApi('/models', 'fake-test-key', undefined, async () => ({ ok: false, status: 401, json: () => { throw new Error('MUST NOT READ BODY'); } })), /^Error: DeepSeek HTTP 401\. API key rejected\.$/);
  await assert.rejects(requestApi('/models', 'fake-test-key', undefined, async () => { throw new Error('private transport details'); }), /network request failed/);
});
