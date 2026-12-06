"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";

const RADII = ["3", "5", "10", "20", "30"] as const;

export default function NearMe({ lat, lng, radius }: { lat: string; lng: string; radius: string }) {
  const router = useRouter();
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState(false);
  const [selectedRadius, setSelectedRadius] = useState(radius || "10");
  const active = Boolean(lat && lng);
  const radiusOptions = RADII.includes(selectedRadius as (typeof RADII)[number])
    ? [...RADII]
    : [...RADII, selectedRadius];

  return <fieldset className="choice-filter">
    <legend>Khoảng cách (km)</legend>
    <div className="choice-grid">
      {radiusOptions.map(km => <label key={km}>
        <input type="radio" name="near-radius" value={km}
          checked={selectedRadius === km}
          onChange={() => setSelectedRadius(km)}/>
        <span>{km} km</span>
      </label>)}
    </div>
    {active && <>
      <input type="hidden" name="lat" value={lat}/>
      <input type="hidden" name="lng" value={lng}/>
      <input type="hidden" name="radiusKm" value={selectedRadius}/>
    </>}
    <button type="button" disabled={busy} onClick={event => {
      const form = event.currentTarget.form!;
      if (!navigator.geolocation) { setMessage("Trình duyệt chưa hỗ trợ định vị."); return; }
      setBusy(true);
      setMessage("");
      navigator.geolocation.getCurrentPosition(({ coords }) => {
        const query = new URLSearchParams();
        new FormData(form).forEach((value, key) => {
          if (value && key !== "near-radius") query.set(key, String(value));
        });
        query.set("lat", String(coords.latitude));
        query.set("lng", String(coords.longitude));
        query.set("radiusKm", selectedRadius);
        router.push("/?" + query);
        setBusy(false);
      }, () => {
        setBusy(false);
        setMessage("Không lấy được vị trí. Hãy kiểm tra quyền định vị rồi thử lại.");
      }, { timeout: 10000 });
    }}>{busy ? "Đang định vị…" : active ? "Cập nhật vị trí" : "Tìm gần tôi"}</button>
    {active && <small>Đang lọc quanh vị trí đã chọn ({selectedRadius} km).</small>}
    <span role="status">{message}</span>
  </fieldset>;
}
