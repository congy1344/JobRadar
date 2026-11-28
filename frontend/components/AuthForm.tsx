"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { ApiError, authenticate, errorText, type AuthMode } from "@/lib/api";
import { setToken } from "@/lib/auth";

export default function AuthForm({ mode }: { mode: AuthMode }) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const register = mode === "register";
  const title = register ? "Đăng ký" : "Đăng nhập";

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const password = String(form.get("password"));
    if (register && ([...password].length < 8 || new TextEncoder().encode(password).length > 72)) {
      setError("Mật khẩu cần ít nhất 8 ký tự và tối đa 72 byte."); return;
    }
    setBusy(true);
    setError("");
    try {
      const { token } = await authenticate(mode, String(form.get("email")).trim(), password);
      setToken(token);
      router.replace("/saved");
    } catch (cause) {
      if (cause instanceof ApiError && cause.status === 401) setError("Email hoặc mật khẩu chưa đúng.");
      else if (cause instanceof ApiError && cause.status === 409) setError("Email này đã được đăng ký.");
      else setError(errorText(cause));
    } finally { setBusy(false); }
  }

  return <form className="panel auth" onSubmit={submit}>
    <h1>{title}</h1>
    <label>Email<input type="email" name="email" autoComplete="email" required/></label>
    <label>Mật khẩu<input type="password" name="password" autoComplete={register ? "new-password" : "current-password"} required/></label>
    {register && <small>Ít nhất 8 ký tự, tối đa 72 byte.</small>}
    {error && <p role="alert">{error}</p>}
    <button className="primary" disabled={busy}>{busy ? "Đang xử lý…" : title}</button>
    <Link href={register ? "/login" : "/register"}>{register ? "Đã có tài khoản? Đăng nhập" : "Chưa có tài khoản? Đăng ký"}</Link>
  </form>;
}
