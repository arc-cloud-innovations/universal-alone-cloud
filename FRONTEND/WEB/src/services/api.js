/**
 * Central API Connector for ALONE Web Frontend -> Backend (/api/v1/rag/*).
 * Matches shared/data_contracts.json. Never talks directly to databases or neural_engine.
 */

const DEFAULT_BASE_URL =
  window.ALONE_API_BASE_URL ||
  (window.location.hostname === "localhost" || window.location.hostname === "127.0.0.1"
    ? "http://localhost:8000"
    : "https://aloneengine.vercel.app");

async function request(path, options = {}) {
  const res = await fetch(`${DEFAULT_BASE_URL}${path}`, {
    headers: { "Content-Type": "application/json", ...(options.headers || {}) },
    ...options,
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.detail || data.error || `HTTP ${res.status}`);
  }
  return data;
}

export const AloneRagApi = {
  health: () => request("/api/v1/rag/health"),

  ingest: ({ user_id, action_name, content, repository_full_name = null, category = "MOVEMENT", success_score = 1.0, metadata = {} }) =>
    request("/api/v1/rag/ingest", {
      method: "POST",
      body: JSON.stringify({ user_id, action_name, content, repository_full_name, category, success_score, metadata }),
    }),

  analyze: ({ user_id, query, repository_full_name = null, top_k = 5 }) =>
    request("/api/v1/rag/analyze", {
      method: "POST",
      body: JSON.stringify({ user_id, query, repository_full_name, top_k }),
    }),

  predict: ({ user_id, goal, repository_full_name = null, top_k = 5 }) =>
    request("/api/v1/rag/predict", {
      method: "POST",
      body: JSON.stringify({ user_id, goal, repository_full_name, top_k }),
    }),

  history: ({ user_id, query = "movement", repository_full_name = null, limit = 10 }) => {
    const params = new URLSearchParams({ user_id, query, limit: String(limit) });
    if (repository_full_name) params.set("repository_full_name", repository_full_name);
    return request(`/api/v1/rag/history?${params.toString()}`);
  },
};

