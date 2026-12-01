const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_nuno_uid";
const ADMIN_EMAIL = "nuno.revez@gmail.com";
const ALICE_UID = "alice_user_uid";
const BOB_UID = "bob_user_uid";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 30 * 86400 * 1000) {
  return new Date(Date.now() + msAhead);
}

function adminDb() {
  return testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
}

function spoofedAdminDb() {
  return testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
}

function aliceDb() {
  return testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@example.com",
      email_verified: true,
    })
    .firestore();
}

function bobDb() {
  return testEnv
    .authenticatedContext(BOB_UID, {
      email: "bob@example.com",
      email_verified: true,
    })
    .firestore();
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").get());
  await assertFails(unauth.collection("license_keys").doc("BQ-30D-TEST-0001").get());
  await assertFails(unauth.collection("vip_tips").where("visibility", "==", "VIP").get());
  await assertFails(unauth.collection("chat_messages").where("visibility", "==", "VIP").get());
  await assertFails(unauth.collection("app_settings").doc("global").get());
  await assertFails(unauth.collection("admin_secrets").doc("telegram").get());
});

test("Email spoofing with unverified admin email is rejected", async () => {
  const spoof = spoofedAdminDb();
  const now = pastDate();

  // Cannot bootstrap ADMIN role without email_verified == true
  await assertFails(
    spoof.collection("users").doc("spoof_uid").set({
      uid: "spoof_uid",
      email: ADMIN_EMAIL,
      displayName: "Spoofer",
      role: "ADMIN",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cannot access admin_secrets or write app_settings
  await assertFails(spoof.collection("admin_secrets").doc("telegram").get());
  await assertFails(
    spoof.collection("app_settings").doc("global").set({
      globalAnnouncement: "Hacked",
      chatEnabled: true,
      telegramJoinUrl: "https://t.me/evil",
      supportContact: "evil",
      updatedAt: now,
    })
  );
});

test("User registration enforces role isolation, no self-licensed creation, and PII isolation", async () => {
  const alice = aliceDb();
  const bob = bobDb();
  const admin = adminDb();
  const now = pastDate();

  // Regular user cannot self-assign ADMIN or licenseExpiresAt or ghost field
  await assertFails(
    alice.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "ADMIN",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "USER",
      status: "ACTIVE",
      licenseExpiresAt: futureDate(),
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "USER",
      status: "ACTIVE",
      ghostField: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid regular user profile creation succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "USER",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bootstrap admin creates own ADMIN doc
  await assertSucceeds(
    admin.collection("users").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: ADMIN_EMAIL,
      displayName: "Nuno Admin",
      role: "ADMIN",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // PII isolation: Bob cannot read Alice's profile or list /users
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").get());

  // Admin can list and read all users
  await assertSucceeds(admin.collection("users").get());
  await assertSucceeds(admin.collection("users").doc(ALICE_UID).get());

  // Alice can update her own displayName, but cannot self-extend license or escalate role
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Pro",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      licenseExpiresAt: futureDate(),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      role: "ADMIN",
      updatedAt: pastDate(1000),
    })
  );
});

test("Atomic license key generation and single-use redemption enforces duration bounds", async () => {
  const admin = adminDb();
  const alice = aliceDb();
  const bob = bobDb();
  const now = pastDate(10000);
  const code = "BQ-30D-ABCD-1234";

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "USER",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bob.collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      displayName: "Bob",
      role: "USER",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular user cannot create or list license keys
  await assertFails(alice.collection("license_keys").get());
  await assertFails(
    alice.collection("license_keys").doc("BQ-99D-HACK-0001").set({
      code: "BQ-99D-HACK-0001",
      durationDays: 99,
      planLabel: "HACK",
      redeemed: false,
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin creates a valid 30-day key
  await assertSucceeds(
    admin.collection("license_keys").doc(code).set({
      code,
      durationDays: 30,
      planLabel: "VIP 30D",
      redeemed: false,
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice cannot grant herself 365 days using a 30-day key
  const badBatch = alice.batch();
  badBatch.update(alice.collection("license_keys").doc(code), {
    redeemed: true,
    redeemedByUid: ALICE_UID,
    redeemedByEmail: "alice@example.com",
    redeemedAt: pastDate(1000),
    updatedAt: pastDate(1000),
  });
  badBatch.update(alice.collection("users").doc(ALICE_UID), {
    licenseExpiresAt: futureDate(365 * 86400 * 1000),
    lastRedeemedCode: code,
    updatedAt: pastDate(1000),
  });
  await assertFails(badBatch.commit());

  // Valid atomic 30-day redemption succeeds
  const validBatch = alice.batch();
  validBatch.update(alice.collection("license_keys").doc(code), {
    redeemed: true,
    redeemedByUid: ALICE_UID,
    redeemedByEmail: "alice@example.com",
    redeemedAt: pastDate(1000),
    updatedAt: pastDate(1000),
  });
  validBatch.update(alice.collection("users").doc(ALICE_UID), {
    licenseExpiresAt: futureDate(30 * 86400 * 1000),
    lastRedeemedCode: code,
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(validBatch.commit());

  // Re-using the already-redeemed key by Bob fails (terminal state lock)
  const reuseBatch = bob.batch();
  reuseBatch.update(bob.collection("license_keys").doc(code), {
    redeemed: true,
    redeemedByUid: BOB_UID,
    redeemedByEmail: "bob@example.com",
    redeemedAt: pastDate(500),
    updatedAt: pastDate(500),
  });
  reuseBatch.update(bob.collection("users").doc(BOB_UID), {
    licenseExpiresAt: futureDate(30 * 86400 * 1000),
    lastRedeemedCode: code,
    updatedAt: pastDate(500),
  });
  await assertFails(reuseBatch.commit());
});

test("VIP tips and chat enforce active license, query filters, and global chat toggle", async () => {
  const admin = adminDb();
  const alice = aliceDb();
  const bob = bobDb();
  const now = pastDate(10000);

  // Seed users: Alice has active license, Bob has no license
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "USER",
      status: "ACTIVE",
      licenseExpiresAt: futureDate(15 * 86400 * 1000),
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      displayName: "Bob",
      role: "USER",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    });
  });

  // Admin publishes VIP tip
  await assertSucceeds(
    admin.collection("vip_tips").doc("tip_1").set({
      visibility: "VIP",
      sport: "FOOTBALL",
      title: "Boletim Seguro #1",
      selectionsText: "Benfica vs Porto • Mais 1.5 @1.32",
      combinedOdd: 1.85,
      confidenceLabel: "Grau A+",
      note: "BetQuant AI Official",
      status: "OPEN",
      sentToTelegram: true,
      authorUid: ADMIN_UID,
      authorName: "Nuno Admin",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Licensed Alice can query with visibility == VIP, but unfiltered query fails
  await assertSucceeds(
    alice.collection("vip_tips").where("visibility", "==", "VIP").get()
  );
  await assertFails(alice.collection("vip_tips").get());

  // Unlicensed Bob cannot read VIP tips
  await assertFails(
    bob.collection("vip_tips").where("visibility", "==", "VIP").get()
  );

  // Alice cannot publish VIP tips
  await assertFails(
    alice.collection("vip_tips").doc("tip_fake").set({
      visibility: "VIP",
      sport: "FOOTBALL",
      title: "Fake Tip",
      selectionsText: "Test",
      combinedOdd: 2.0,
      confidenceLabel: "A",
      note: "",
      status: "OPEN",
      sentToTelegram: false,
      authorUid: ALICE_UID,
      authorName: "Alice",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Licensed Alice can post in VIP chat as USER, not ADMIN
  await assertSucceeds(
    alice.collection("chat_messages").doc("msg_1").set({
      visibility: "VIP",
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorRole: "USER",
      message: "Boa tip malta!",
      createdAt: now,
    })
  );
  await assertFails(
    alice.collection("chat_messages").doc("msg_spoof").set({
      visibility: "VIP",
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorRole: "ADMIN",
      message: "Sou admin falso",
      createdAt: now,
    })
  );

  // Admin disables chat globally via app_settings/global
  await assertSucceeds(
    admin.collection("app_settings").doc("global").set({
      globalAnnouncement: "Manutenção do chat",
      chatEnabled: false,
      telegramJoinUrl: "https://t.me/betquantvip",
      supportContact: "@nunorevez",
      updatedAt: pastDate(1000),
    })
  );

  // Unlicensed Bob CAN still read app_settings/global (to open Telegram URL on lock screen)
  await assertSucceeds(bob.collection("app_settings").doc("global").get());

  // Alice can no longer post in chat when disabled, while Admin still can
  await assertFails(
    alice.collection("chat_messages").doc("msg_blocked").set({
      visibility: "VIP",
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorRole: "USER",
      message: "Mensagem bloqueada",
      createdAt: pastDate(500),
    })
  );
  await assertSucceeds(
    admin.collection("chat_messages").doc("msg_admin").set({
      visibility: "VIP",
      authorUid: ADMIN_UID,
      authorName: "Nuno Admin",
      authorRole: "ADMIN",
      message: "Chat temporariamente fechado pelo Admin.",
      createdAt: pastDate(500),
    })
  );
});

test("Admin Telegram secrets are strictly isolated from regular users", async () => {
  const admin = adminDb();
  const alice = aliceDb();
  const now = pastDate(1000);

  await assertSucceeds(
    admin.collection("admin_secrets").doc("telegram").set({
      botToken: "123456:ABCDEF_SECRET_TOKEN",
      channelId: "@betquant_vip",
      updatedAt: now,
    })
  );
  await assertSucceeds(admin.collection("admin_secrets").doc("telegram").get());

  // Even a licensed regular user cannot read or write Telegram bot secrets
  await assertFails(alice.collection("admin_secrets").doc("telegram").get());
  await assertFails(
    alice.collection("admin_secrets").doc("telegram").set({
      botToken: "hacked",
      channelId: "@hacked",
      updatedAt: now,
    })
  );
});
