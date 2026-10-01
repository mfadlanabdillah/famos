import { after, before, beforeEach, describe, test } from 'node:test';
import { readFileSync } from 'node:fs';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { arrayUnion, doc, getDoc, getDocs, collection, query, where, setDoc, updateDoc, writeBatch, Timestamp } from 'firebase/firestore';

const DAY = 24 * 60 * 60 * 1000;
let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-famos',
    firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8'), host: '127.0.0.1', port: 8085 },
  });
});

after(async () => env?.cleanup());

beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, 'households/h1'), { name: 'Rumah', ownerUid: 'alice', members: ['alice'], memberNames: { alice: 'Alice' } });
    await setDoc(doc(db, 'households/h1/bills/b1'), { name: 'Listrik', amount: 350000 });
    await setDoc(doc(db, 'invites/GOODAA'), { householdId: 'h1', householdName: 'Rumah', memberCount: 1, createdBy: 'alice', expiresAt: Timestamp.fromMillis(Date.now() + 7 * DAY) });
    await setDoc(doc(db, 'invites/OLDAAA'), { householdId: 'h1', householdName: 'Rumah', memberCount: 1, createdBy: 'alice', expiresAt: Timestamp.fromMillis(Date.now() - DAY) });
  });
});

const user = (uid, verified = true) => env.authenticatedContext(uid, { email_verified: verified }).firestore();

function joinBatch(db, uid, code) {
  return writeBatch(db)
    .update(doc(db, `invites/${code}`), { usedBy: uid })
    .update(doc(db, 'households/h1'), { members: arrayUnion(uid), [`memberNames.${uid}`]: uid.toUpperCase(), joinCode: code });
}

describe('household data', () => {
  test('member can read and write household data', async () => {
    const alice = user('alice');
    await assertSucceeds(getDoc(doc(alice, 'households/h1')));
    await assertSucceeds(getDoc(doc(alice, 'households/h1/bills/b1')));
    await assertSucceeds(setDoc(doc(alice, 'households/h1/stock/s1'), { name: 'Gas' }));
    await assertSucceeds(setDoc(doc(alice, 'households/h1/transactions/t1'), { type: 'EXPENSE', lines: [] }));
    await assertSucceeds(setDoc(doc(alice, 'households/h1/budget_limits/b1'), { categoryId: 'cat-food', amount: 2000000 }));
    await assertFails(setDoc(doc(user('eve'), 'households/h1/budget_limits/b2'), { amount: 1 }));
    await assertSucceeds(setDoc(doc(alice, 'households/h1/month_reviews/2026-09'), { discussedBy: 'Rina' }));
    await assertSucceeds(setDoc(doc(alice, 'households/h1/month_notes/n1'), { month: '2026-09', text: 'Nabung' }));
    await assertFails(setDoc(doc(user('eve'), 'households/h1/month_notes/n2'), { text: 'x' }));
    await assertFails(getDoc(doc(user('eve'), 'households/h1/month_reviews/2026-09')));
  });

  test('outsider cannot read or write', async () => {
    const eve = user('eve');
    await assertFails(getDoc(doc(eve, 'households/h1')));
    await assertFails(getDoc(doc(eve, 'households/h1/bills/b1')));
    await assertFails(setDoc(doc(eve, 'households/h1/bills/b2'), { name: 'x' }));
    await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), 'households/h1/bills/b1')));
  });

  test('member finds own household by query; others cannot query it', async () => {
    const alice = user('alice');
    const snap = await assertSucceeds(getDocs(query(collection(alice, 'households'), where('members', 'array-contains', 'alice'))));
    if (snap.size !== 1) throw new Error(`expected 1 household, got ${snap.size}`);
    await assertFails(getDocs(query(collection(user('eve'), 'households'), where('members', 'array-contains', 'alice'))));
  });

  test('unknown subcollection is denied even for members', async () => {
    await assertFails(setDoc(doc(user('alice'), 'households/h1/secrets/x'), { a: 1 }));
  });
});

describe('create household', () => {
  test('verified user creates own household', async () => {
    await assertSucceeds(setDoc(doc(user('bob'), 'households/h2'), { name: 'B', ownerUid: 'bob', members: ['bob'], memberNames: { bob: 'Bob' } }));
  });

  test('unverified user cannot create', async () => {
    await assertFails(setDoc(doc(user('uv', false), 'households/h3'), { name: 'U', ownerUid: 'uv', members: ['uv'], memberNames: {} }));
  });

  test('cannot create with someone else as member', async () => {
    await assertFails(setDoc(doc(user('bob'), 'households/h4'), { name: 'B', ownerUid: 'bob', members: ['bob', 'alice'], memberNames: {} }));
  });
});

describe('join', () => {
  test('valid invite lets a verified user join and then read data', async () => {
    const bob = user('bob');
    await assertSucceeds(joinBatch(bob, 'bob', 'GOODAA').commit());
    await assertSucceeds(getDoc(doc(bob, 'households/h1/bills/b1')));
  });

  test('expired invite is rejected', async () => {
    await assertFails(joinBatch(user('bob'), 'bob', 'OLDAAA').commit());
  });

  test('joining without an invite is rejected', async () => {
    const bob = user('bob');
    await assertFails(updateDoc(doc(bob, 'households/h1'), { members: arrayUnion('bob'), 'memberNames.bob': 'Bob' }));
  });

  test('unverified user cannot join', async () => {
    await assertFails(joinBatch(user('uv', false), 'uv', 'GOODAA').commit());
  });

  test('invite cannot be reused and household is capped at 2', async () => {
    await assertSucceeds(joinBatch(user('bob'), 'bob', 'GOODAA').commit());
    await assertFails(joinBatch(user('eve'), 'eve', 'GOODAA').commit());
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), 'invites/NEWAAA'), { householdId: 'h1', householdName: 'Rumah', memberCount: 2, createdBy: 'alice', expiresAt: Timestamp.fromMillis(Date.now() + DAY) });
    });
    await assertFails(joinBatch(user('eve'), 'eve', 'NEWAAA').commit());
  });

  test('joiner cannot rename another member', async () => {
    const bob = user('bob');
    const batch = writeBatch(bob)
      .update(doc(bob, 'invites/GOODAA'), { usedBy: 'bob' })
      .update(doc(bob, 'households/h1'), { members: arrayUnion('bob'), 'memberNames.bob': 'Bob', 'memberNames.alice': 'Hacked', joinCode: 'GOODAA' });
    await assertFails(batch.commit());
  });
});

describe('invites', () => {
  test('get by code allowed, list denied', async () => {
    const eve = user('eve');
    await assertSucceeds(getDoc(doc(eve, 'invites/GOODAA')));
    await assertFails(getDocs(collection(eve, 'invites')));
  });

  test('only members create invites for their household', async () => {
    const data = { householdId: 'h1', householdName: 'Rumah', memberCount: 1, createdBy: 'alice', expiresAt: Timestamp.fromMillis(Date.now() + DAY) };
    await assertSucceeds(setDoc(doc(user('alice'), 'invites/ALICE1'), data));
    await assertFails(setDoc(doc(user('eve'), 'invites/EVE111'), { ...data, createdBy: 'eve' }));
  });
});
