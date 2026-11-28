"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";

export default function NearMe({ lat, lng, radius }: { lat: string; lng: string; radius: string }) {
  const router = useRouter();
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState(false);
  const active = Boolean(lat && lng);
  return <fieldset>
    <legend>Khoảng cách</legend>
    <label>Bán kính (km)
      <input id="radius" type="number" min="0" step="any" defaultValue={radius || "10"}
        name={active ? "radiusKm" : undefined} required={active} />
    </label>
    {active && <><input type="hidden" name="lat" value={lat}/><input type="hidden" name="lng" value={lng}/></>}
    <button type="button" disabled={busy} onClick={event => {
      const form = event.currentTarget.form!;
      const input = form.querySelector<HTMLInputElement>("#radius")!;
      if (!input.value) input.value = "10";
      if (!form.reportValidity()) return;
      if (!navigator.geolocation) { setMessage("Trình duyệt chưa hỗ trợ định vị."); return; }
      setBusy(true);
      setMessage("");
      navigator.geolocation.getCurrentPosition(({ coords }) => {
        const query = new URLSearchParams();
        new FormData(form).forEach((value, key) => { if (value) query.set(key, String(value)); });
        query.set("lat", String(coords.latitude));
        query.set("lng", String(coords.longitude));
        query.set("radiusKm", input.value);
        router.push("/?" + query);
        setBusy(false);
      }, () => {
        setBusy(false);
        setMessage("Không lấy được vị trí. Hãy kiểm tra quyền định vị rồi thử lại.");
      }, { timeout: 10000 });
    }}>{busy ? "Đang định vị…" : active ? "Cập nhật vị trí" : "Tìm gần tôi"}</button>
    {active && <small>Đang lọc quanh vị trí đã chọn.</small>}
    <span role="status">{message}</span>
  </fieldset>;
}
