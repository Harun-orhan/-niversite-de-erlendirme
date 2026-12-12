const {initializeApp} = require("firebase-admin/app");
const {getFirestore} = require("firebase-admin/firestore");
const {getMessaging} = require("firebase-admin/messaging");
const {onDocumentCreated, onDocumentUpdated} = require("firebase-functions/v2/firestore");
const {logger} = require("firebase-functions");

initializeApp();

async function sendToUser(uid, title, body, type) {
  if (!uid) return;
  const tokenDocument = await getFirestore().collection("notificationTokens").doc(uid).get();
  const token = tokenDocument.get("token");
  if (!token) return;
  try {
    await getMessaging().send({
      token,
      notification: {title, body},
      data: {type},
      android: {priority: "high"},
    });
  } catch (error) {
    logger.error("Notification delivery failed", {uid, type, error});
  }
}

exports.notifyVerificationApproved = onDocumentUpdated(
    "studentVerificationDocuments/{documentId}",
    async (event) => {
      const before = event.data.before.data();
      const after = event.data.after.data();
      if (before.status !== "approved" && after.status === "approved") {
        await sendToUser(
            after.authorUid,
            "PusulAkademi",
            "Öğrenci belgen onaylandı.",
            "verification_approved",
        );
      }
    },
);

exports.notifyReviewPublished = onDocumentCreated("reviews/{reviewId}", async (event) => {
  const review = event.data.data();
  await sendToUser(
      review.authorUid,
      "PusulAkademi",
      `${review.courseTitle || "Ders"} değerlendirmen yayınlandı.`,
      "review_published",
  );
});

exports.notifyUniversityReviewPublished = onDocumentCreated(
    "universityReviews/{reviewId}",
    async (event) => {
      const review = event.data.data();
      await sendToUser(
          review.authorUid,
          "PusulAkademi",
          `${review.university || "Üniversite"} değerlendirmen yayınlandı.`,
          "university_review_published",
      );
    },
);
