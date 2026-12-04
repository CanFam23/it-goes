"use client";

import { useState } from "react";
import { Check, Eye, EyeOff, KeyRound, X } from "lucide-react";
import { PASSWORD_REQUIREMENTS, changePassword, meetsPasswordRequirements } from "@/lib/password.mjs";

const EMPTY = { currentPassword: "", newPassword: "", confirmPassword: "" };

export default function ChangePasswordSection() {
  const [form, setForm] = useState(EMPTY);
  const [show, setShow] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [saving, setSaving] = useState(false);

  function change(field, value) {
    setForm((current) => ({ ...current, [field]: value }));
    setMessage("");
  }

  async function submit(event) {
    event.preventDefault();
    setError("");
    setMessage("");
    setSaving(true);
    try {
      const result = await changePassword(form);
      setForm(EMPTY);
      setMessage(result.message);
    } catch (err) {
      setError(err.message);
    } finally {
      setSaving(false);
    }
  }

  const { currentPassword, newPassword, confirmPassword } = form;
  const ready = currentPassword && meetsPasswordRequirements(newPassword) && newPassword === confirmPassword;
  const type = show ? "text" : "password";
  const input = "min-w-0 border-2 border-black bg-background p-2";
  const label = "font-anon text-sm font-bold uppercase tracking-normal";

  return (
    <section className="min-w-0 border-2 border-black bg-white p-5">
      <div className="flex items-center gap-3">
        <KeyRound size={26} strokeWidth={1.7} />
        <div className="min-w-0">
          <h2 className="text-2xl font-black">Change Password</h2>
          <p className="text-sm leading-6">This signs you out on every other device.</p>
        </div>
      </div>

      <form className="mt-6 grid max-w-xl gap-4" onSubmit={submit}>
        <div className="grid gap-2">
          <label htmlFor="currentPassword" className={label}>Current password</label>
          <input id="currentPassword" type={type} autoComplete="current-password" required
            value={currentPassword} onChange={(event) => change("currentPassword", event.target.value)}
            className={input} />
        </div>

        <div className="grid gap-2">
          <label htmlFor="newPassword" className={label}>New password</label>
          <input id="newPassword" type={type} autoComplete="new-password" required
            value={newPassword} onChange={(event) => change("newPassword", event.target.value)}
            className={input} />
          {newPassword && (
            <ul className="space-y-1">
              {PASSWORD_REQUIREMENTS.map((req) => {
                const met = req.test(newPassword);
                return (
                  <li key={req.label} className={`flex items-center gap-2 text-sm ${met ? "text-green-700" : "text-gray-600"}`}>
                    {met ? <Check size={16} aria-hidden="true" /> : <X size={16} className="text-red-600" aria-hidden="true" />}
                    {req.label}
                  </li>
                );
              })}
            </ul>
          )}
        </div>

        <div className="grid gap-2">
          <label htmlFor="confirmNewPassword" className={label}>Confirm new password</label>
          <input id="confirmNewPassword" type={type} autoComplete="new-password" required
            value={confirmPassword} onChange={(event) => change("confirmPassword", event.target.value)}
            className={input} />
          {confirmPassword && newPassword !== confirmPassword && (
            <p className="text-sm text-red-700">Passwords do not match.</p>
          )}
        </div>

        <button type="button" onClick={() => setShow((value) => !value)}
          className="flex w-fit items-center gap-2 text-sm underline hover:cursor-pointer">
          {show ? <EyeOff size={18} aria-hidden="true" /> : <Eye size={18} aria-hidden="true" />}
          {show ? "Hide passwords" : "Show passwords"}
        </button>

        <div className="flex flex-wrap items-center gap-3">
          <button type="submit" disabled={!ready || saving}
            className="btn hover:cursor-pointer disabled:cursor-not-allowed disabled:opacity-50">
            {saving ? "Saving..." : "Change Password"}
          </button>
          {message && <p className="text-sm" role="status">{message}</p>}
        </div>
        {error && <p className="text-sm text-red-700" role="alert">{error}</p>}
      </form>
    </section>
  );
}
