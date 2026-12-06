"use client";

import NavLink from "./NavLink";
import { useEffect, useState } from "react";
import { getProfile } from "@/lib/api";
import { expireSession, setToken, useToken } from "@/lib/auth";

export default function Account() {
  const token = useToken();
  return token ? <Profile key={token} token={token}/> : <NavLink className="account" href="/login">Đăng nhập</NavLink>;
}

function Profile({ token }: { token: string }) {
  const [label, setLabel] = useState("Đang tải tài khoản…");
  useEffect(() => {
    let active = true;
    getProfile(token).then(profile => { if (active) setLabel(profile.email); }).catch(error => {
      if (active) { expireSession(error, token); setLabel("Chưa tải được tài khoản"); }
    });
    return () => { active = false; };
  }, [token]);
  return <div className="account-group"><span className="account-email" title={label}>{label}</span><button onClick={() => setToken(null)}>Đăng xuất</button></div>;
}
