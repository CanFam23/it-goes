export class PublicNotFoundError extends Error {}

// Runs on the Next.js server only, so these logs go to the server's output, never a visitor's console.
// The API's X-Request-Id ties each line to the matching API log line.
function logFailure(path, detail, response) {
  const requestId = response?.headers?.get?.("x-request-id") ?? "none";
  console.error(`[publicApi] GET /api/${path} failed: ${detail} (requestId ${requestId})`);
}

export async function getPublicJson(path, fetcher = fetch) {
  const backendUrl = process.env.BACKEND_URL || "http://localhost:8080";
  let response;
  try {
    response = await fetcher(`${backendUrl}/api/${path}`, { cache: "no-store" });
  } catch (error) {
    logFailure(path, `network error: ${error?.message ?? error}`);
    throw new Error("The server is unavailable. Please try again shortly.");
  }
  if (response.status === 404) {
    throw new PublicNotFoundError("The requested page was not found.");
  }
  if (!response.ok) {
    logFailure(path, `status ${response.status}`, response);
    throw new Error("The server is unavailable. Please try again shortly.");
  }
  try {
    return await response.json();
  } catch (error) {
    logFailure(path, `invalid JSON: ${error?.message ?? error}`, response);
    throw new Error("The server returned an invalid response.");
  }
}
