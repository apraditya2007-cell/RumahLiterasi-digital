const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_1";
const ADMIN_EMAIL = "apraditya2007@gmail.com";
const MEMBER_UID = "member_uid_2";
const MEMBER_EMAIL = "anggota@example.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

function adminContext(emailVerified = true) {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: emailVerified,
  });
}

function memberContext() {
  return testEnv.authenticatedContext(MEMBER_UID, {
    email: MEMBER_EMAIL,
    email_verified: true,
  });
}

test("Public reads allowed on folders and books; unauthenticated denied on loans/blocks and all writes", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("folders").doc("folder_novel").set({
      nama: "Novel",
      urutan: 0,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("books").doc("book_1").set({
      judul: "Laskar Pelangi",
      penulis: "Andrea Hirata",
      kategori: "Novel",
      stok: 3,
      createdAt: past,
      updatedAt: past,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("folders").get());
  await assertSucceeds(unauthDb.collection("books").get());
  await assertFails(unauthDb.collection("loans").get());
  await assertFails(unauthDb.collection("blocks").get());
  await assertFails(unauthDb.collection("books").doc("book_1").update({ stok: 2 }));
  await assertFails(unauthDb.collection("folders").doc("f2").set({ nama: "Baru", urutan: 1, createdAt: past, updatedAt: past }));
});

test("Admin email must be verified; non-admin cannot create/update/delete folders or books directly", async () => {
  const past = new Date(Date.now() - 5000);
  const verifiedAdminDb = adminContext(true).firestore();
  const spoofAdminDb = adminContext(false).firestore();
  const memberDb = memberContext().firestore();

  await assertFails(
    spoofAdminDb.collection("folders").doc("folder_novel").set({
      nama: "Novel",
      urutan: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    memberDb.collection("folders").doc("folder_novel").set({
      nama: "Novel",
      urutan: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    verifiedAdminDb.collection("folders").doc("folder_novel").set({
      nama: "Novel",
      urutan: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    verifiedAdminDb.collection("books").doc("book_1").set({
      judul: "Laskar Pelangi",
      penulis: "Andrea Hirata",
      kategori: "Novel",
      stok: 2,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Member cannot delete book or inject ghost field
  await assertFails(memberDb.collection("books").doc("book_1").delete());
  await assertFails(
    verifiedAdminDb.collection("books").doc("book_ghost").set({
      judul: "Ghost",
      penulis: "Anon",
      kategori: "Novel",
      stok: 1,
      extraField: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Verified admin can delete book
  await assertSucceeds(verifiedAdminDb.collection("books").doc("book_1").delete());
});

test("Member cannot tamper with book stock directly without a matching loan/return batch", async () => {
  const past = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("books").doc("book_1").set({
      judul: "Sapiens",
      penulis: "Yuval Noah Harari",
      kategori: "Sejarah",
      stok: 1,
      createdAt: past,
      updatedAt: past,
    });
  });

  const memberDb = memberContext().firestore();
  await assertFails(
    memberDb.collection("books").doc("book_1").update({
      stok: 0,
      lastLoanId: "nonexistent_loan",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    memberDb.collection("books").doc("book_1").update({
      stok: 99,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Member borrow and return atomic batches succeed and enforce terminal return locking", async () => {
  const past = new Date(Date.now() - 10000);
  const due = new Date(Date.now() + 30 * 86400 * 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("books").doc("book_1").set({
      judul: "Atomic Habits",
      penulis: "James Clear",
      kategori: "Pengembangan Diri",
      stok: 1,
      createdAt: past,
      updatedAt: past,
    });
  });

  const memberDb = memberContext().firestore();

  // Borrow batch (stok 1 -> 0 + create loan_1)
  const borrowBatch = memberDb.batch();
  borrowBatch.set(memberDb.collection("loans").doc("loan_1"), {
    bookId: "book_1",
    bookTitle: "Atomic Habits",
    anggota: "Budi",
    anggotaKey: "budi",
    createdByUid: MEMBER_UID,
    pinjam: new Date(Date.now() - 2000),
    jatuhTempo: due,
    updatedAt: new Date(Date.now() - 2000),
  });
  borrowBatch.update(memberDb.collection("books").doc("book_1"), {
    stok: 0,
    lastLoanId: "loan_1",
    updatedAt: new Date(Date.now() - 2000),
  });
  await assertSucceeds(borrowBatch.commit());

  // Second borrow when stok is 0 must fail
  const failBorrowBatch = memberDb.batch();
  failBorrowBatch.set(memberDb.collection("loans").doc("loan_2"), {
    bookId: "book_1",
    bookTitle: "Atomic Habits",
    anggota: "Sari",
    anggotaKey: "sari",
    createdByUid: MEMBER_UID,
    pinjam: new Date(Date.now() - 1500),
    jatuhTempo: due,
    updatedAt: new Date(Date.now() - 1500),
  });
  failBorrowBatch.update(memberDb.collection("books").doc("book_1"), {
    stok: -1,
    lastLoanId: "loan_2",
    updatedAt: new Date(Date.now() - 1500),
  });
  await assertFails(failBorrowBatch.commit());

  // Return batch (stok 0 -> 1 + set kembali on loan_1 + optional block)
  const returnBatch = memberDb.batch();
  returnBatch.update(memberDb.collection("loans").doc("loan_1"), {
    kembali: new Date(Date.now() - 500),
    updatedAt: new Date(Date.now() - 500),
  });
  returnBatch.update(memberDb.collection("books").doc("book_1"), {
    stok: 1,
    lastLoanId: "loan_1",
    updatedAt: new Date(Date.now() - 500),
  });
  returnBatch.set(memberDb.collection("blocks").doc("m_budi"), {
    anggotaKey: "budi",
    anggota: "Budi",
    blockedUntilMillis: Date.now() + 30 * 86400 * 1000,
    updatedByUid: MEMBER_UID,
    updatedAt: new Date(Date.now() - 500),
  });
  await assertSucceeds(returnBatch.commit());

  // Re-returning an already returned loan must fail (terminal state lock)
  const doubleReturnBatch = memberDb.batch();
  doubleReturnBatch.update(memberDb.collection("loans").doc("loan_1"), {
    kembali: new Date(Date.now() - 200),
    updatedAt: new Date(Date.now() - 200),
  });
  doubleReturnBatch.update(memberDb.collection("books").doc("book_1"), {
    stok: 2,
    lastLoanId: "loan_1",
    updatedAt: new Date(Date.now() - 200),
  });
  await assertFails(doubleReturnBatch.commit());
});
