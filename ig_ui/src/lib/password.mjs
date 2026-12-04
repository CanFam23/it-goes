import { requestJson } from "./requestJson.mjs";

/** Mirrors UserService.validatePassword on the API. */
export const PASSWORD_REQUIREMENTS = [
  { label: "At least 8 characters", test: (pw) => pw.length >= 8 },
  { label: "One uppercase letter", test: (pw) => /[A-Z]/.test(pw) },
  { label: "One lowercase letter", test: (pw) => /[a-z]/.test(pw) },
  { label: "One number", test: (pw) => /\d/.test(pw) },
  { label: "One special character", test: (pw) => /[!@#$%^&*(),.?":{}|<>]/.test(pw) },
];

export const meetsPasswordRequirements = (pw) => PASSWORD_REQUIREMENTS.every((req) => req.test(pw));

/** The API ends every other session and sends this browser a fresh sign-in cookie. */
export function changePassword({ currentPassword, newPassword, confirmPassword }, fetcher = fetch) {
  return requestJson("/api/me/password", {
    method: "PUT", credentials: "include", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ currentPassword, newPassword, confirmPassword }),
  }, fetcher);
}
