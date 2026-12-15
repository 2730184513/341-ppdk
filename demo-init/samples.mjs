import { createHash } from "node:crypto";
import { DemoApi, SeedError } from "./api.mjs";
import { studentPath } from "./profiles.mjs";

const contexts = "/api/v1/learning-contexts";
const attemptPath = (id) => "/api/v1/attempts/" + id;

const example = [{ kind: "DEMO_REVEALED" }, { kind: "DEMO_COMPLETED" }];
const choice = (selectedChoiceId) => ({
  kind: "ANSWER",
  answer: { type: "SELECT_ONE", selectedChoiceId },
});
const order = (orderedCardIds) => ({
  kind: "ANSWER",
  answer: { type: "ORDER_STEPS", orderedCardIds },
});

function stableId(...identity) {
  const bytes = createHash("sha256")
    .update(JSON.stringify(["ppdk-deployment-samples-v1", ...identity]))
    .digest()
    .subarray(0, 16);
  bytes[6] = (bytes[6] & 0x0f) | 0x80;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const value = bytes.toString("hex");
  return [
    value.slice(0, 8),
    value.slice(8, 12),
    value.slice(12, 16),
    value.slice(16, 20),
    value.slice(20),
  ].join("-");
}

function choiceEvents(item, index) {
  const correct = choice(item.correctChoiceId);
  if (index === 1) {
    const wrong = item.choices.find(({ id }) => id !== item.correctChoiceId);
    return [choice(wrong.id), correct];
  }
  if (index === 2) return [{ kind: "HINT_REVEALED" }, correct];
  return [correct];
}

const recipes = {
  report: [
    {
      id: "object-recognition",
      events: choiceEvents,
      state: "completed",
      reward: "STAR",
    },
    {
      id: "daily-sequences",
      events: (item, index) =>
        [[{ kind: "SKIP" }], example, [order(item.correctOrder)]][index],
      state: "finished_with_skips",
      reward: null,
    },
    {
      id: "quantity-one-five",
      events: () => [],
      state: "ended_early",
      reward: null,
    },
  ],
  leaf: [
    {
      id: "daily-sequences",
      events: (item, index) =>
        index === 1 ? example : [order(item.correctOrder)],
      state: "completed",
      reward: "LEAF",
    },
  ],
};

function sampleInput(recipe, activity, context, deviceId) {
  const stopped = recipe.state === "ended_early";
  return {
    attemptId: stableId(context.contextId, recipe.id),
    contextId: context.contextId,
    activityId: activity.id,
    activityVersion: activity.version,
    payloadVersion: 1,
    deviceId,
    startedAt: context.activatedAt,
    endedAt: context.activatedAt,
    activeMs: 0,
    endReason: stopped ? "STOPPED" : "FINISHED",
    items: activity.items.map((item, index) => ({
      itemId: item.id,
      visited: !stopped || index === 0,
      activeMs: 0,
      events: recipe
        .events(item, index)
        .map((event, n) => ({ ...event, seq: n + 1 })),
    })),
  };
}

async function loadOrPrepare(api, spec, student, contextId, deviceId) {
  const found = await api.find(contexts + "/" + contextId);
  if (found) {
    if (
      found.studentId !== student.id ||
      found.ownerTeacherId !== student.ownerTeacherId
    ) {
      throw new SeedError(
        "The existing sample context has an unexpected identity.",
      );
    }
    return found;
  }
  const { data: plan } = await api.get(studentPath(student.id) + "/plan");
  if (
    JSON.stringify(plan.entries.map((entry) => entry.activityId)) !==
    JSON.stringify(spec.packs)
  ) {
    throw new SeedError(
      `Review the existing plan for ${spec.alias}. The initializer preserves edited plans.`,
    );
  }
  return api.write("POST", contexts, {
    contextId,
    studentId: student.id,
    planRevisionId: plan.revisionId,
    expectedProfileVersion: student.version,
    deviceId,
  });
}

async function activate(samplePath, bundle) {
  const learner = new DemoApi();
  await learner.login();
  try {
    await learner.write("POST", samplePath + "/activate", {
      bundleDigest: bundle.bundleDigest,
    });
  } finally {
    await learner.logout().catch(() => {});
  }
}

function verifyDetail(detail, recipe, studentId, contextId) {
  const receipt = detail.receipt;
  if (
    receipt.studentId !== studentId ||
    receipt.contextId !== contextId ||
    detail.activityId !== recipe.id ||
    receipt.state !== recipe.state ||
    receipt.rewardKind !== recipe.reward
  ) {
    throw new SeedError(
      "A stored sample report does not match its expected identity, state or reward.",
    );
  }
  return detail;
}

async function confirmSample(api, recipe, context, bundle, deviceId) {
  const activity = bundle.activities.find(({ id }) => id === recipe.id);
  if (!activity || !context.activatedAt)
    throw new SeedError("The sample bundle is missing an activated activity.");
  const evidence = sampleInput(recipe, activity, context, deviceId);
  const path = attemptPath(evidence.attemptId);
  let detail = await api.find(path);
  if (!detail) {
    if (context.status === "CLOSED")
      throw new SeedError(
        "A closed sample context is missing its confirmed report.",
      );
    await api.write("PUT", path, evidence);
    detail = (await api.get(path)).data;
  }
  return verifyDetail(detail, recipe, context.studentId, context.contextId);
}

export async function initializeSamples(api, { spec, student }) {
  const contextId = stableId(student.id, "context");
  const deviceId = stableId(student.id, "device");
  const path = contexts + "/" + contextId;
  let context = await loadOrPrepare(api, spec, student, contextId, deviceId);
  const { data: bundle } = await api.get(path + "/bundle");
  if (context.status === "PREPARED") {
    await activate(path, bundle);
    context = (await api.get(path)).data;
  }
  const details = [];
  for (const recipe of recipes[spec.key]) {
    details.push(await confirmSample(api, recipe, context, bundle, deviceId));
  }
  if (context.status !== "CLOSED") {
    const closed = await api.write("POST", path + "/close");
    if (closed.status !== "CLOSED")
      throw new SeedError("Sample context closure was not confirmed.");
  }
  return details;
}
