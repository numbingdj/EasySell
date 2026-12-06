const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const FIREBASE_DIR = path.resolve(__dirname, '..');
const rulesText = fs.readFileSync(path.join(FIREBASE_DIR, 'firestore.rules'), 'utf8');
const indexesJson = JSON.parse(fs.readFileSync(path.join(FIREBASE_DIR, 'firestore.indexes.json'), 'utf8'));
const firebaseJson = JSON.parse(fs.readFileSync(path.join(FIREBASE_DIR, 'firebase.json'), 'utf8'));

function extractMatchBlock(source, matchHeader) {
  const idx = source.indexOf(matchHeader);
  assert.notEqual(idx, -1, `Expected rule block not found: ${matchHeader}`);
  const headerEnd = source.indexOf('\n', idx);
  const openIdx = headerEnd !== -1
    ? source.lastIndexOf('{', headerEnd)
    : source.indexOf('{', idx + matchHeader.length);
  assert.notEqual(openIdx, -1, `Opening brace missing for: ${matchHeader}`);

  let depth = 0;
  for (let i = openIdx; i < source.length; i += 1) {
    if (source[i] === '{') depth += 1;
    else if (source[i] === '}') {
      depth -= 1;
      if (depth === 0) {
        return source.slice(openIdx + 1, i);
      }
    }
  }
  throw new Error(`Unclosed brace in block: ${matchHeader}`);
}

test('firestore.rules has balanced braces and rules_version 2', () => {
  assert.match(rulesText, /rules_version\s*=\s*'2'/);
  let depth = 0;
  for (const ch of rulesText) {
    if (ch === '{') depth += 1;
    if (ch === '}') depth -= 1;
    assert.ok(depth >= 0, 'Unexpected closing brace in firestore.rules');
  }
  assert.equal(depth, 0, 'Unbalanced braces in firestore.rules');
});

test('sameStore helper reads JWT claims only without profile lookup', () => {
  const tokenHelper = extractMatchBlock(rulesText, 'function tokenStoreHandle()');
  assert.match(tokenHelper, /request\.auth\.token\.storeHandle/);
  assert.doesNotMatch(tokenHelper, /\bget\(/);
  assert.doesNotMatch(tokenHelper, /\/users\//);
});

test('users collection blocks world listing and prevents self-escalation', () => {
  const usersBlock = extractMatchBlock(rulesText, 'match /users/{userId}');
  assert.match(usersBlock, /allow list:\s*if false;/);
  assert.match(usersBlock, /allow delete:\s*if false;/);
  assert.match(usersBlock, /!request\.resource\.data\.keys\(\)\.hasAny\(\["role",\s*"storeHandle",\s*"claimsSyncedAt"\]\)/);
  assert.match(usersBlock, /affectedKeys\(\)\s*\n?\s*\.hasAny\(\["role",\s*"userType",\s*"storeHandle",\s*"claimsSyncedAt"\]\)/);
});

test('backend-managed collections deny direct client writes', () => {
  for (const header of [
    'match /stores/{storeHandle}',
    'match /orders/{orderId}',
    'match /buckets/{bucketId}',
    'match /analytics/{storeHandle}',
    'match /analytics/{storeHandle}/{subcol}/{docId}',
    'match /buyer_points/{docId}',
  ]) {
    const block = extractMatchBlock(rulesText, header);
    assert.match(block, /allow write:\s*if false;/, `${header} must deny direct writes`);
  }

  for (const header of ['match /suffixIndex/{docId}', 'match /utrIndex/{docId}']) {
    const block = extractMatchBlock(rulesText, header);
    assert.match(block, /allow read, write:\s*if false;/, `${header} must deny all client access`);
  }

  for (const header of [
    'match /catalogues/{catalogueId}/orders/{orderId}',
    'match /{path=**}/orders/{orderId}',
  ]) {
    const block = extractMatchBlock(rulesText, header);
    assert.match(block, /allow create, delete:\s*if false;/, `${header} must deny client create/delete`);
  }
});

test('access and reward claims enforce non-anonymous buyer ownership and pending initial status', () => {
  for (const header of ['match /store_access_requests/{requestId}', 'match /reward_claim_requests/{claimId}']) {
    const block = extractMatchBlock(rulesText, header);
    assert.match(block, /allow create:\s*if isNonAnonAuth\(\)/);
    assert.match(block, /request\.resource\.data\.buyerUid == request\.auth\.uid/);
    assert.match(block, /request\.resource\.data\.status == "pending"/);
    assert.match(block, /allow delete:\s*if false;/);
  }
});

test('catch-all rule denies unrecognized document paths', () => {
  const catchAll = extractMatchBlock(rulesText, 'match /{document=**}');
  assert.match(catchAll, /allow read, write:\s*if false;/);
});

test('firestore.indexes.json and firebase.json match deployment constraints', () => {
  assert.equal(Boolean(firebaseJson.projects), false, 'firebase.json must not embed a projects block');
  assert.ok(firebaseJson.firestore?.rules, 'firebase.json must point to firestore rules');
  assert.ok(Array.isArray(indexesJson.indexes), 'firestore.indexes.json must define indexes array');
  for (const entry of indexesJson.indexes) {
    if (entry.collectionGroup) {
      assert.equal(
        entry.queryScope,
        'COLLECTION_GROUP',
        `collectionGroup index for ${entry.collectionGroup} must use COLLECTION_GROUP scope`
      );
    }
  }
});
