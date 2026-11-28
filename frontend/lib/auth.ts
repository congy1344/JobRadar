"use client";

import { useSyncExternalStore } from "react";
import { ApiError } from "./api";

const key = "jobradar.token";
const readToken = () => localStorage.getItem(key);

export function setToken(token: string | null) {
  if (token) localStorage.setItem(key, token);
  else localStorage.removeItem(key);
  window.dispatchEvent(new Event("jobradar.auth"));
}

function subscribe(callback: () => void) {
  window.addEventListener("storage", callback);
  window.addEventListener("jobradar.auth", callback);
  return () => {
    window.removeEventListener("storage", callback);
    window.removeEventListener("jobradar.auth", callback);
  };
}

export const useToken = () => useSyncExternalStore(subscribe, readToken, () => undefined);

export function expireSession(error: unknown, token: string) {
  if (error instanceof ApiError && error.status === 401 && token === readToken()) setToken(null);
}
