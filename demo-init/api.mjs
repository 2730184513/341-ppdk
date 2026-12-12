import { setTimeout as pause } from "node:timers/promises";

const service = "http://backend:8091";
const publicOrigin = process.env.PPDK_SITE;
const sessionCookie = "__Host-ppdk-session";

export class SeedError extends Error {}

class HttpError extends SeedError {
  constructor(method, path, response, body) {
    const code = /^[A-Z_]+$/.test(body?.code ?? "") ? body.code : "UNKNOWN";
    super(`${method} ${path} returned HTTP ${response.status} (${code}).`);
    this.status = response.status;
  }
}

export async function waitUntilReady() {
  let url;
  try {
    url = new URL(publicOrigin);
  } catch {
    throw new SeedError("Set PPDK_SITE to the public HTTPS origin.");
  }
  if (url.protocol !== "https:" || url.origin !== publicOrigin) {
    throw new SeedError(
      "PPDK_SITE must be an HTTPS origin without a trailing slash.",
    );
  }
  for (let check = 0; check < 60; check++) {
    try {
      const response = await fetch(service + "/actuator/health/readiness", {
        signal: AbortSignal.timeout(2000),
        redirect: "error",
      });
      if ((await response.json()).status === "UP" && response.ok) return;
    } catch {
      // The backend may still be applying migrations and creating demo teachers.
    }
    await pause(1000);
  }
  throw new SeedError(
    "The backend is not ready. Check the backend Compose logs.",
  );
}

export class DemoApi {
  #cookie;

  async request(method, path, body, etag, csrf) {
    if (!path.startsWith("/api/v1/"))
      throw new SeedError("Invalid demo API path.");
    const headers = { Accept: "application/json", Origin: publicOrigin };
    if (this.#cookie) headers.Cookie = this.#cookie;
    if (body !== undefined) headers["Content-Type"] = "application/json";
    if (csrf) headers["X-CSRF-TOKEN"] = csrf;
    if (etag) headers["If-Match"] = etag;
    const response = await fetch(service + path, {
      method,
      headers,
      body: JSON.stringify(body),
      redirect: "error",
      signal: AbortSignal.timeout(15000),
    });
    for (const value of response.headers.getSetCookie()) {
      const pair = value.split(";", 1)[0];
      if (pair.startsWith(sessionCookie + "=")) {
        this.#cookie = pair === sessionCookie + "=" ? undefined : pair;
      }
    }
    const data = response.status === 204 ? undefined : await response.json();
    if (!response.ok) throw new HttpError(method, path, response, data);
    return { data, etag: response.headers.get("etag") };
  }

  get(path) {
    return this.request("GET", path);
  }

  async find(path) {
    try {
      return (await this.get(path)).data;
    } catch (error) {
      if (error instanceof HttpError && error.status === 404) return undefined;
      throw error;
    }
  }

  async write(method, path, body, etag) {
    const { data } = await this.get("/api/v1/auth/csrf");
    if (data.headerName !== "X-CSRF-TOKEN" || !data.token) {
      throw new SeedError("The backend returned an invalid CSRF response.");
    }
    return (await this.request(method, path, body, etag, data.token)).data;
  }

  async login(username = "341-ppdK", password = process.env.PPDK_DEMO_PASSWORD_A) {
    if (!password)
      throw new SeedError("The demo teacher password is missing.");
    const session = await this.write("POST", "/api/v1/auth/login", {
      username,
      password,
    });
    if (session.mode !== "TEACHER" || !session.teacherId) {
      throw new SeedError(
        "Demo teacher sign-in did not return a teacher session.",
      );
    }
    return session;
  }

  logout() {
    return this.write("POST", "/api/v1/auth/logout");
  }
}
