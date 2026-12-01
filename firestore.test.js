const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const crypto = require("node:crypto");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "ajantaagro1@gmail.com";
const SECOND_ADMIN_UID = "admin_uid_002";
const SECOND_ADMIN_EMAIL = "principal@mazhishala.in";
const TEACHER_UID = "teacher_uid_001";
const TEACHER_EMAIL = "deshmukh.sir@mazhishala.in";
const PARENT_UID = "parent_uid_001";
const PARENT_EMAIL = "patil.parent@mazhishala.in";
const STRANGER_UID = "stranger_uid_999";
const STRANGER_EMAIL = "stranger@example.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function sha256(input) {
  return crypto.createHash("sha256").update(input).digest("hex");
}

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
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

test("Unauthenticated user: denied across all school collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("teachers").get());
  await assertFails(unauthDb.collection("students").get());
  await assertFails(unauthDb.collection("timetables").get());
  await assertFails(unauthDb.collection("attendance_records").get());
  await assertFails(unauthDb.collection("homeworks").get());
  await assertFails(unauthDb.collection("parent_notifications").get());
  await assertFails(unauthDb.collection("school_config").doc("admin_pin").get());
});

test("Spoofed unverified bootstrap admin email is rejected", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  await assertFails(
    spoofDb.collection("teachers").doc("tch_spoof").set({
      ownerUid: "spoof_uid",
      name: "बनावट शिक्षक",
      email: "fake@mazhishala.in",
      phone: "9999999999",
      subject: "गणित",
      teacherCode: "TCH99",
      assignedClasses: ["5-अ"],
      active: true,
      memberUids: ["spoof_uid"],
      allowedEmails: [ADMIN_EMAIL],
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Admin PIN security: default 9784 claim, non-admin read blocked, password change enforced", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  const defaultPinHash = sha256("9784");
  const newPinHash = sha256("Shala@2026");

  // Bootstrap admin initializes admin_pin with default 9784 hash
  await assertSucceeds(
    adminDb.collection("school_config").doc("admin_pin").set({
      configType: "PIN",
      pinHash: defaultPinHash,
      updatedByUid: ADMIN_UID,
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );

  // Parent/Stranger cannot read admin_pin hash
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID, {
    email: STRANGER_EMAIL,
    email_verified: true,
  }).firestore();
  await assertFails(strangerDb.collection("school_config").doc("admin_pin").get());

  // Wrong PIN fails to create admin record
  const secondAdminDb = testEnv.authenticatedContext(SECOND_ADMIN_UID, {
    email: SECOND_ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  await assertFails(
    secondAdminDb.collection("admins").doc(SECOND_ADMIN_UID).set({
      uid: SECOND_ADMIN_UID,
      email: SECOND_ADMIN_EMAIL,
      displayName: "मुख्याध्यापक",
      pinHash: sha256("0000"),
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Correct default PIN 9784 succeeds
  await assertSucceeds(
    secondAdminDb.collection("admins").doc(SECOND_ADMIN_UID).set({
      uid: SECOND_ADMIN_UID,
      email: SECOND_ADMIN_EMAIL,
      displayName: "मुख्याध्यापक",
      pinHash: defaultPinHash,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Admin changes password after logging in
  await assertSucceeds(
    secondAdminDb.collection("school_config").doc("admin_pin").update({
      pinHash: newPinHash,
      updatedByUid: SECOND_ADMIN_UID,
      updatedAt: pastDate(500),
    })
  );

  // Old PIN 9784 no longer works for a new user
  await assertFails(
    strangerDb.collection("admins").doc(STRANGER_UID).set({
      uid: STRANGER_UID,
      email: STRANGER_EMAIL,
      displayName: "Stranger",
      pinHash: defaultPinHash,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Admin manages teachers and students (Class 1 to 12); Teacher claims independent login", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  // Admin creates teacher record
  await assertSucceeds(
    adminDb.collection("teachers").doc("tch_1").set({
      ownerUid: ADMIN_UID,
      name: "सौ. सुवर्णा देशमुख",
      email: TEACHER_EMAIL,
      phone: "9876543210",
      subject: "मराठी व गणित",
      teacherCode: "TCH101",
      assignedClasses: ["1-अ", "5-अ", "12-अ"],
      active: true,
      memberUids: [ADMIN_UID],
      allowedEmails: [ADMIN_EMAIL, TEACHER_EMAIL],
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );

  // Admin creates student in Grade 12
  await assertSucceeds(
    adminDb.collection("students").doc("stu_1").set({
      ownerUid: ADMIN_UID,
      name: "आदित्य पाटील",
      rollNumber: 1,
      grade: 12,
      division: "अ",
      classKey: "12-अ",
      studentCode: "MS1201",
      parentName: "राजेश पाटील",
      parentPhone: "9822001122",
      parentEmail: PARENT_EMAIL,
      memberUids: [ADMIN_UID],
      allowedEmails: [ADMIN_EMAIL, TEACHER_EMAIL, PARENT_EMAIL],
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );

  // Out-of-bounds grade (13) must fail
  await assertFails(
    adminDb.collection("students").doc("stu_bad").set({
      ownerUid: ADMIN_UID,
      name: "अवैध विद्यार्थी",
      rollNumber: 2,
      grade: 13,
      division: "अ",
      classKey: "13-अ",
      studentCode: "MS1302",
      parentName: "पालक",
      parentPhone: "9822001122",
      parentEmail: PARENT_EMAIL,
      memberUids: [ADMIN_UID],
      allowedEmails: [ADMIN_EMAIL],
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Teacher signs in with independent Google email & claims teacher_accounts/{uid}
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID, {
    email: TEACHER_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    teacherDb.collection("teachers").where("allowedEmails", "array-contains", TEACHER_EMAIL).get()
  );

  await assertSucceeds(
    teacherDb.collection("teacher_accounts").doc(TEACHER_UID).set({
      uid: TEACHER_UID,
      teacherId: "tch_1",
      email: TEACHER_EMAIL,
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );

  // Unrelated stranger cannot claim teacher_accounts
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID, {
    email: STRANGER_EMAIL,
    email_verified: true,
  }).firestore();
  await assertFails(
    strangerDb.collection("teacher_accounts").doc(STRANGER_UID).set({
      uid: STRANGER_UID,
      teacherId: "tch_1",
      email: STRANGER_EMAIL,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("Teacher records timetable, attendance, homework & one-click parent notification; Parent reads only theirs", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID, {
    email: TEACHER_EMAIL,
    email_verified: true,
  }).firestore();
  const parentDb = testEnv.authenticatedContext(PARENT_UID, {
    email: PARENT_EMAIL,
    email_verified: true,
  }).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID, {
    email: STRANGER_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    adminDb.collection("teachers").doc("tch_1").set({
      ownerUid: ADMIN_UID,
      name: "सौ. सुवर्णा देशमुख",
      email: TEACHER_EMAIL,
      phone: "9876543210",
      subject: "मराठी",
      teacherCode: "TCH101",
      assignedClasses: ["5-अ"],
      active: true,
      memberUids: [ADMIN_UID, TEACHER_UID],
      allowedEmails: [ADMIN_EMAIL, TEACHER_EMAIL],
      createdAt: pastDate(6000),
      updatedAt: pastDate(6000),
    })
  );

  await assertSucceeds(
    teacherDb.collection("teacher_accounts").doc(TEACHER_UID).set({
      uid: TEACHER_UID,
      teacherId: "tch_1",
      email: TEACHER_EMAIL,
      createdAt: pastDate(5500),
      updatedAt: pastDate(5500),
    })
  );

  await assertSucceeds(
    adminDb.collection("students").doc("stu_5a_1").set({
      ownerUid: ADMIN_UID,
      name: "आरोही कुलकर्णी",
      rollNumber: 5,
      grade: 5,
      division: "अ",
      classKey: "5-अ",
      studentCode: "MS0505",
      parentName: "प्रशांत कुलकर्णी",
      parentPhone: "9890123456",
      parentEmail: PARENT_EMAIL,
      memberUids: [ADMIN_UID, TEACHER_UID],
      allowedEmails: [ADMIN_EMAIL, TEACHER_EMAIL, PARENT_EMAIL],
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );

  // Teacher records own timetable slot
  await assertSucceeds(
    teacherDb.collection("timetables").doc("slot_1").set({
      ownerUid: TEACHER_UID,
      teacherUid: TEACHER_UID,
      teacherName: "सौ. सुवर्णा देशमुख",
      teacherEmail: TEACHER_EMAIL,
      grade: 5,
      division: "अ",
      classKey: "5-अ",
      dayOfWeek: 1,
      dayLabel: "सोमवार",
      periodNumber: 1,
      timeSlot: "०९:०० - ०९:४५",
      subject: "मराठी",
      room: "खोली १०२",
      memberUids: [ADMIN_UID, TEACHER_UID],
      allowedEmails: [ADMIN_EMAIL, TEACHER_EMAIL, PARENT_EMAIL],
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );

  // Teacher marks student ABSENT
  await assertSucceeds(
    teacherDb.collection("attendance_records").doc("att_20261130_stu_5a_1").set({
      ownerUid: TEACHER_UID,
      studentId: "stu_5a_1",
      studentName: "आरोही कुलकर्णी",
      rollNumber: 5,
      grade: 5,
      division: "अ",
      classKey: "5-अ",
      dateKey: "2026-11-30",
      status: "ABSENT",
      markedByUid: TEACHER_UID,
      markedByName: "सौ. सुवर्णा देशमुख",
      parentNotified: false,
      parentPhone: "9890123456",
      parentEmail: PARENT_EMAIL,
      memberUids: [ADMIN_UID, TEACHER_UID],
      allowedEmails: [ADMIN_EMAIL, TEACHER_EMAIL, PARENT_EMAIL],
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );

  // Teacher sends 1-click absent alert notification & updates parentNotified
  await assertSucceeds(
    teacherDb.collection("parent_notifications").doc("notif_1").set({
      ownerUid: TEACHER_UID,
      senderUid: TEACHER_UID,
      senderName: "सौ. सुवर्णा देशमुख",
      type: "ABSENT_ALERT",
      title: "अनुपस्थिती सूचना - इयत्ता ५ वी अ",
      message: "प्रिय पालक, आपला पाल्य आरोही कुलकर्णी आज शाळेत अनुपस्थित आहे.",
      grade: 5,
      division: "अ",
      classKey: "5-अ",
      studentId: "stu_5a_1",
      studentName: "आरोही कुलकर्णी",
      parentPhone: "9890123456",
      readByUids: [],
      memberUids: [ADMIN_UID, TEACHER_UID],
      allowedEmails: [ADMIN_EMAIL, TEACHER_EMAIL, PARENT_EMAIL],
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  await assertSucceeds(
    teacherDb.collection("attendance_records").doc("att_20261130_stu_5a_1").update({
      parentNotified: true,
      updatedAt: pastDate(1500),
    })
  );

  // Teacher posts homework + notification
  await assertSucceeds(
    teacherDb.collection("homeworks").doc("hw_1").set({
      ownerUid: TEACHER_UID,
      teacherUid: TEACHER_UID,
      teacherName: "सौ. सुवर्णा देशमुख",
      grade: 5,
      division: "अ",
      classKey: "5-अ",
      subject: "मराठी",
      title: "धडा ३ - प्रश्नोत्तरे लिहा",
      description: "स्वाध्याय वहीत सर्व प्रश्नांची उत्तरे सुवाच्य अक्षरात लिहून आणावीत.",
      dueDate: "2026-12-01",
      memberUids: [ADMIN_UID, TEACHER_UID],
      allowedEmails: [ADMIN_EMAIL, TEACHER_EMAIL, PARENT_EMAIL],
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Parent can list their class homeworks & notifications, and mark notification read
  await assertSucceeds(
    parentDb.collection("homeworks").where("allowedEmails", "array-contains", PARENT_EMAIL).get()
  );
  await assertSucceeds(
    parentDb.collection("parent_notifications").where("allowedEmails", "array-contains", PARENT_EMAIL).get()
  );
  await assertSucceeds(
    parentDb.collection("parent_notifications").doc("notif_1").update({
      readByUids: [PARENT_UID],
      updatedAt: pastDate(500),
    })
  );

  // Parent CANNOT create homework or overwrite notification message
  await assertFails(
    parentDb.collection("homeworks").doc("hw_fake").set({
      ownerUid: PARENT_UID,
      teacherUid: PARENT_UID,
      teacherName: "Parent",
      grade: 5,
      division: "अ",
      classKey: "5-अ",
      subject: "मराठी",
      title: "Fake HW",
      description: "Test",
      dueDate: "2026-12-01",
      memberUids: [PARENT_UID],
      allowedEmails: [PARENT_EMAIL],
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
  await assertFails(
    parentDb.collection("parent_notifications").doc("notif_1").update({
      message: "Tampered message",
      updatedAt: pastDate(100),
    })
  );

  // Stranger cannot list or get any records
  await assertFails(strangerDb.collection("homeworks").get());
  await assertFails(strangerDb.collection("homeworks").doc("hw_1").get());
  await assertFails(strangerDb.collection("parent_notifications").doc("notif_1").get());
  await assertFails(strangerDb.collection("attendance_records").doc("att_20261130_stu_5a_1").get());

  // Shadow update (ghost field) & future timestamp rejected
  await assertFails(
    teacherDb.collection("homeworks").doc("hw_1").update({
      ghostField: true,
      updatedAt: pastDate(100),
    })
  );
  await assertFails(
    teacherDb.collection("homeworks").doc("hw_future").set({
      ownerUid: TEACHER_UID,
      teacherUid: TEACHER_UID,
      teacherName: "सौ. सुवर्णा देशमुख",
      grade: 5,
      division: "अ",
      classKey: "5-अ",
      subject: "मराठी",
      title: "Future HW",
      description: "Test",
      dueDate: "2026-12-01",
      memberUids: [TEACHER_UID],
      allowedEmails: [TEACHER_EMAIL],
      createdAt: new Date(Date.now() + 120000),
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});
