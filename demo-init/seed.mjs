import { DemoApi, SeedError, waitUntilReady } from "./api.mjs";
import { initializeProfiles } from "./profiles.mjs";
import { initializeSamples } from "./samples.mjs";

async function initialize() {
  await waitUntilReady();
  const api = new DemoApi();
  const { teacherId } = await api.login();
  try {
    const { profiles, created } = await initializeProfiles(api, teacherId);
    const mixed = await initializeSamples(api, profiles.get("report"));
    const leaf = await initializeSamples(api, profiles.get("leaf"));
    const details = [...mixed, ...leaf];
    const states = new Set(details.map((detail) => detail.receipt.state));
    const outcomes = new Set(
      details.flatMap((detail) => detail.items.map(({ outcome }) => outcome)),
    );
    if (
      profiles.size !== 16 ||
      details.length !== 4 ||
      states.size !== 3 ||
      outcomes.size !== 7
    ) {
      throw new SeedError(
        "The deployment dataset does not cover the expected demo cases.",
      );
    }
    console.log(
      JSON.stringify({
        status: "ready",
        students: profiles.size,
        created,
        reused: profiles.size - created,
        confirmedPractices: details.length,
        practiceStates: [...states].sort(),
        questionOutcomes: [...outcomes].sort(),
        rewards: [
          ...new Set(
            details.map((detail) => detail.receipt.rewardKind).filter(Boolean),
          ),
        ].sort(),
      }),
    );
  } finally {
    await api.logout().catch(() => {});
  }
}

try {
  await initialize();
} catch (error) {
  console.error(
    error instanceof SeedError
      ? error.message
      : "Demo initialization could not complete. Check the backend and the demo-state volume, then run the same command again.",
  );
  process.exitCode = 1;
}
