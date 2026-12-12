import fs from "node:fs";
import { SeedError } from "./api.mjs";

const statePath = "/state/profiles-v1.json";
export const studentPath = (id) => "/api/v1/students/" + id;
export const profiles = JSON.parse(
  fs.readFileSync(new URL("students.json", import.meta.url)),
);

function readState(owner) {
  if (!fs.existsSync(statePath)) return { owner, profiles: {} };
  const state = JSON.parse(fs.readFileSync(statePath, "utf8"));
  if (state.owner !== owner || !state.profiles) {
    throw new SeedError(
      "The demo volume belongs to another teacher or has invalid state.",
    );
  }
  return state;
}

function save(state) {
  const temp = statePath + ".tmp";
  fs.writeFileSync(temp, JSON.stringify(state) + "\n", {
    mode: 0o600,
    flush: true,
  });
  fs.renameSync(temp, statePath);
}

async function roster(api) {
  const rows = [];
  for (let page = 0; ; page++) {
    const { data } = await api.get(
      `/api/v1/students?page=${page}&pageSize=50&includeArchived=true`,
    );
    rows.push(...data.items);
    if (rows.length >= data.total) return rows;
    if (!data.items.length)
      throw new SeedError("The roster changed while preparing demo data.");
  }
}

function matchesTemplate(student, spec) {
  return (
    student.alias === spec.alias &&
    student.avatarKey === spec.avatarKey &&
    Object.entries(spec.settings).every(
      ([key, value]) => student.settings[key] === value,
    ) &&
    (!student.archived || spec.archived === true)
  );
}

async function findOrCreate(api, spec, rows) {
  const found = rows.filter(({ alias }) => alias === spec.alias);
  if (
    found.length > 1 ||
    (found.length === 1 && !matchesTemplate(found[0], spec))
  ) {
    throw new SeedError(
      `Existing profile conflicts with ${spec.alias}. Review it before retrying.`,
    );
  }
  if (found.length) return found[0];
  return api.write("POST", "/api/v1/students", {
    alias: spec.alias,
    avatarKey: spec.avatarKey,
    settings: spec.settings,
  });
}

async function prepareProfile(api, spec, student, catalog) {
  const path = studentPath(student.id);
  const { data: plan, etag } = await api.get(path + "/plan");
  if (spec.packs.length && !plan.entries.length) {
    if (student.archived)
      throw new SeedError(
        `Cannot initialize an empty plan for archived ${spec.alias}.`,
      );
    const entries = spec.packs.map((id) => {
      const activity = catalog.get(id);
      if (!activity)
        throw new SeedError("The adopted activity catalog is incomplete.");
      return { activityId: activity.id, activityVersion: activity.version };
    });
    await api.write("PUT", path + "/plan", { entries }, etag);
  }
  if (spec.archived && !student.archived) {
    const latest = await api.get(path);
    if (!matchesTemplate(latest.data, spec)) {
      throw new SeedError(`The profile changed while preparing ${spec.alias}.`);
    }
    await api.write("PATCH", path, { archived: true }, latest.etag);
  }
}

export async function initializeProfiles(api, owner) {
  const state = readState(owner);
  const rows = await roster(api);
  const { data: catalog } = await api.get("/api/v1/activities");
  const activities = new Map(catalog.items.map((item) => [item.id, item]));
  const result = new Map();
  let created = 0;
  for (const spec of profiles) {
    let entry = state.profiles[spec.key];
    if (!entry) {
      const found = await findOrCreate(api, spec, rows);
      if (!rows.some(({ id }) => id === found.id)) created++;
      entry = { id: found.id, ready: false };
      state.profiles[spec.key] = entry;
      save(state);
    }
    const { data: student } = await api.get(studentPath(entry.id));
    if (student.ownerTeacherId !== owner)
      throw new SeedError("The saved demo profile has a different owner.");
    if (!entry.ready) {
      await prepareProfile(api, spec, student, activities);
      entry.ready = true;
      save(state);
    }
    result.set(spec.key, { student, spec });
  }
  return { profiles: result, created };
}
