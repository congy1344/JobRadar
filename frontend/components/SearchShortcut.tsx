"use client";

import { useEffect } from "react";

/**
 * Focuses the job search input when pressing "/" outside of editable controls.
 */
export default function SearchShortcut({ targetId }: { targetId: string }) {
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== "/" || event.metaKey || event.ctrlKey || event.altKey) return;

      const active = event.target as HTMLElement | null;
      if (
        active &&
        (active.tagName === "INPUT" ||
          active.tagName === "TEXTAREA" ||
          active.tagName === "SELECT" ||
          active.isContentEditable)
      ) {
        return;
      }

      const input = document.getElementById(targetId) as HTMLInputElement | null;
      if (!input) return;

      const toggle = document.getElementById("toggle-filters") as HTMLInputElement | null;
      if (toggle && !toggle.checked) {
        toggle.checked = true;
      }

      event.preventDefault();
      input.focus();
      input.select();
    };

    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [targetId]);

  return null;
}
