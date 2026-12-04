import { describe, expect, it } from "vitest";
import { needsOnPhone, parsePhoneReminder, reminderView } from "../src/agent/views";

const phone = {
  uuid: "9b2f6c1e-3a0d-4c55-9d8e-6f1a2b3c4d5e",
  title: "Bins",
  dueAt: 1764324000000,
  status: "active",
  alertLevel: "PROMINENT",
  requestedAlertLevel: "PROMINENT",
  approval: "APPROVED",
  repeat: null,
  version: 2,
  updatedAt: 1764300000000,
};

describe("needs_on_phone", () => {
  it("keeps only known names, once each, in a stable order", () => {
    expect(needsOnPhone(["dnd", "full_screen", "dnd", "camera", 3])).toEqual(["full_screen", "dnd"]);
    expect(needsOnPhone(undefined)).toEqual([]);
    expect(needsOnPhone("dnd")).toEqual([]);
  });

  it("an older phone that sends nothing shows an empty list to the assistant", () => {
    const view = reminderView(parsePhoneReminder(phone)!);
    expect(view.needs_on_phone).toEqual([]);
  });

  it("passes what the phone reports through to the assistant", () => {
    const view = reminderView(parsePhoneReminder({ ...phone, needsOnPhone: ["full_screen", "dnd"] })!);
    expect(view.needs_on_phone).toEqual(["full_screen", "dnd"]);
    expect(view.alert_level).toBe("alarm");
  });
});
