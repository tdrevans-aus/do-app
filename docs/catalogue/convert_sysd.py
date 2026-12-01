#!/usr/bin/env python3
"""Conversion of docs/catalogue/sysd-starter.json into the Stuff You Should Do asset.

Run from the repository root:

    python3 docs/catalogue/convert_sysd.py

It writes app/src/main/assets/catalogue/sysd.json. The starter file holds each job's
shared words (true anywhere English is spoken, Spec 15). The editorial choices
(priority, local overlays, hidden regions, renewal dates, topics, related items and
keywords) live in the tables below, from SYSD-STARTER-NOTES.md and Tim's decisions.
Edit the starter or the tables and run it again; the asset is committed and never
edited by hand.
"""

import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
SOURCE = ROOT / "docs" / "catalogue" / "sysd-starter.json"
TARGET = ROOT / "app" / "src" / "main" / "assets" / "catalogue" / "sysd.json"
# Spec 16: stable item numbers shared with the website (docs/web/LIST-FORMAT.md section 1).
ORDINALS = ROOT / "docs" / "catalogue" / "ordinals.json"

# Spec 15: schema 2 (localRules, topic, rulesVary); catalogue version 2.
SCHEMA = 2
CATALOGUE_VERSION = 2

# The starter file uses today's stored names; the asset uses Do's names.
ALERT_NAMES = {"STANDARD": "NORMAL", "CRITICAL": "LOUD", "PROMINENT": "ALARM"}

# The region codes this build can resolve (RegionResolver): Australia and its states.
REGION_CODES = {"AU", "AU-NSW", "AU-VIC", "AU-QLD", "AU-WA", "AU-SA", "AU-TAS", "AU-ACT", "AU-NT"}

# The seven yearly renewals whose date belongs to the user (starter notes, Assumptions).
NEEDS_DATE = {
    "renter-lease-end-check",
    "renter-contents-insurance",
    "car-rego-renewal",
    "car-insurance-renewal",
    "pets-council-registration",
    "money-insurance-renewals",
    "money-health-insurance-review",
}

# Spec 15 (Tim, 1 Dec 2026): what differs by place is an overlay on the shared job.
# Keyed by region code (a country such as AU, or a state such as AU-NSW). Each rule may
# have an interval (replaces the shared one there), a why (added after the shared why
# there) and a source (an editorial note, not shown). The most specific rule wins field
# by field. Every Australian rule from Spec 11 is kept here.
SRC_CHECK = "needs a source check (Spec 15)"
LOCAL_RULES = {
    "home-smoke-alarm-test": {
        "AU": {"why": "Rules on alarm type and placement vary, so check your state's.",
               "source": "Fire and Rescue NSW, ACT ESA, WA Government, Fire Rescue Victoria (starter notes)"},
    },
    "home-smoke-alarm-expiry": {
        "AU": {"why": "Check your state's rules.",
               "source": "Fire and Rescue NSW, ACT ESA, WA Government, Fire Rescue Victoria (starter notes)"},
    },
    "home-safety-switch-test": {
        "AU": {"why": "Check your state's recommended interval.",
               "source": "WA Building and Energy, QLD Electrical Safety Office, CBOS Tasmania, Energy Safe Victoria: every 3 months (starter notes)"},
        # Starter notes: NSW guidance says test safety switches at least every 6 months.
        "AU-NSW": {"interval": {"every": 6, "unit": "MONTH"},
                   "why": "NSW guidance says at least every 6 months.",
                   "source": "NSW Government, safety switches protect you (starter notes)"},
    },
    # QA, 1 Dec 2026 (Tim approved): the roof space has live wiring. Source only, no extra words.
    "home-roof-check": {
        "AU": {"why": "Use a torch, and turn the power off at the switchboard before going in.",
               "source": "WA Building and Energy, working in the roof space (fatal electric shocks in roof spaces); "
                         "Electrical Safety Office Qld, roof spaces (step only on the joists)"},
    },
    "home-gutters-clean": {
        "AU": {"why": "Clear gutters also leave less dry fuel for embers in bushfire season.",
               "source": "v1 why; " + SRC_CHECK},
    },
    "renter-inspection-prep": {
        "AU": {"why": "How often they happen varies by state.", "source": "v1 why (starter notes, low confidence)"},
    },
    "renter-lease-end-check": {
        "AU": {"why": "Notice rules vary by state.", "source": "v1 why"},
    },
    "renter-condition-photos": {
        "AU": {"why": "That includes getting your bond back.", "source": "v1 why"},
    },
    "car-rego-renewal": {
        "AU": {"why": "Without it you may have no compulsory third party (CTP) cover. Check your state's rules.",
               "source": "v1 why; " + SRC_CHECK},
    },
    "kids-school-forms": {
        "AU": {"why": "Check your state's rules.", "source": "Tim, 28 Nov 2026"},
    },
    "pets-microchip-details": {
        "AU": {"why": "Check your state's rules.", "source": "Tim, 28 Nov 2026"},
    },
    "pets-council-registration": {
        "AU": {"why": "In Australia it's usually your local council, and rules vary by state.", "source": "v1 why"},
    },
    # QA, 1 Dec 2026: "child health nurse" and "trustee service" are Australian terms, kept here.
    "kids-health-check": {
        "AU": {"why": "A child health nurse can help too.", "source": "v1 why"},
    },
    "money-will-review": {
        "AU": {"why": "A trustee service can also help.", "source": "v1 why; " + SRC_CHECK},
    },
    "health-skin-check": {
        "AU": {"why": "Australia has one of the highest rates of skin cancer in the world.",
               "source": "v1 why ('common in Australia'); " + SRC_CHECK},
    },
    "money-tax-return": {
        "AU": {"why": "The tax year ends on 30 June, and returns you lodge yourself are due by 31 October.",
               "source": "ATO, preparing your tax return (starter notes)"},
    },
    "money-drivers-licence": {
        "AU": {"why": "Renewal periods vary by state.", "source": "v1 why"},
    },
    "money-super-check": {
        "AU": {"why": "In Australia that's your super, including any lost super.", "source": "v1 why"},
    },
    "money-energy-plan-compare": {
        "AU": {"why": "Retail choice varies by state, so check what applies.", "source": "v1 why (starter notes)"},
    },
}

# Starter notes: household electricity retail choice is limited in much of WA.
# Tim, 28 Nov 2026: also hidden in TAS and NT (needs a source check before release).
HIDDEN_IN = {
    "money-energy-plan-compare": ["AU-WA", "AU-TAS", "AU-NT"],
}

# Tim, 28 Nov 2026: the renter smoke alarm test merges into the home one, which
# shows under both areas. The first area is the item's category.
MERGED = {"renter-smoke-alarm-test": "home-smoke-alarm-test"}
AREAS = {
    "home-smoke-alarm-test": ["home", "renter"],
}

# Spec 15 (Tim, 1 Dec 2026): every job belongs to a topic. The app shows one line per
# topic with its lead job (the first in the picks order). Every job in a topic has the
# same category. Topic id: (display name, [jobs]).
TOPICS = {
    "smoke-alarms": ("Smoke alarms", ["home-smoke-alarm-test", "home-smoke-alarm-expiry"]),
    "safety-switches": ("Safety switches", ["home-safety-switch-test"]),
    "roof-gutters": ("Roof and gutters", ["home-gutters-clean", "home-roof-check"]),
    "air-con": ("Air-con", ["home-aircon-filter-clean", "home-aircon-service"]),
    "water-leaks": ("Water leaks", ["home-leak-check", "home-water-meter-test"]),
    "hot-water": ("Hot water system", ["home-hot-water-check"]),
    "termites": ("Termites", ["home-termite-inspection"]),
    "clothes-dryer": ("Clothes dryer", ["home-dryer-vent-clean"]),
    "rental-inspections": ("Inspections and condition", ["renter-inspection-prep", "renter-condition-photos"]),
    "rental-repairs": ("Repairs", ["renter-report-problems", "renter-repairs-list"]),
    "lease": ("Your lease", ["renter-lease-end-check"]),
    "contents-insurance": ("Contents insurance", ["renter-contents-insurance"]),
    "car-registration": ("Car registration", ["car-rego-renewal"]),
    "car-service": ("Car service", ["car-service"]),
    "tyres": ("Tyres", ["car-tyre-pressure", "car-tyre-rotation"]),
    "car-checks": ("Quick car checks", ["car-fluids-check", "car-wiper-blades"]),
    "car-insurance": ("Car insurance", ["car-insurance-renewal"]),
    "kids-check-ups": ("Kids' check-ups", ["kids-health-check", "kids-immunisation-check"]),
    "kids-teeth": ("Kids' teeth", ["kids-dentist"]),
    "school": ("School", ["kids-school-forms", "kids-emergency-contacts"]),
    "car-seats": ("Car seats", ["kids-car-seat-check"]),
    "growing-kids": ("Growing kids", ["kids-clothes-shoes-sizes"]),
    "pet-parasites": ("Worms, fleas and ticks", ["pets-worming", "pets-flea-tick"]),
    "vet-visits": ("Vet visits", ["pets-vet-check", "pets-vaccinations"]),
    "pet-id": ("Microchip and registration", ["pets-microchip-details", "pets-council-registration"]),
    "dentist": ("Dentist", ["health-dentist"]),
    "skin-checks": ("Skin checks", ["health-skin-check"]),
    "eye-tests": ("Eye tests", ["health-eye-test"]),
    "check-ups": ("Check-ups", ["health-gp-checkup"]),
    "flu-vaccine": ("Flu vaccine", ["health-flu-vaccine"]),
    "medicines": ("Medicines and first aid", ["health-prescriptions-check", "health-first-aid-kit"]),
    "tax": ("Tax return", ["money-tax-return"]),
    "insurance": ("Insurance", ["money-insurance-renewals", "money-health-insurance-review"]),
    "id-documents": ("Licence and passport", ["money-drivers-licence", "money-passport-expiry"]),
    "bills": ("Bills and subscriptions", ["money-subscriptions-review", "money-energy-plan-compare"]),
    "retirement": ("Retirement savings", ["money-super-check"]),
    "will": ("Your will", ["money-will-review"]),
    "backups": ("Backups", ["digital-phone-backup", "digital-computer-backup"]),
    "accounts": ("Account security", ["digital-password-check", "digital-account-recovery"]),
    "updates": ("Updates and permissions", ["digital-update-devices", "digital-app-permissions"]),
}

# Spec 15: items whose shared title, why, interval or regions changed from catalogue v1
# (version 2). New jobs start at version 1. No id changed.
VERSION_2 = {
    "home-smoke-alarm-test", "home-smoke-alarm-expiry", "home-safety-switch-test", "home-gutters-clean",
    "home-aircon-filter-clean", "home-aircon-service", "home-hot-water-check", "home-termite-inspection",
    "home-dryer-vent-clean", "home-roof-check", "renter-inspection-prep", "renter-lease-end-check",
    "renter-repairs-list", "renter-condition-photos", "car-rego-renewal", "car-service", "car-tyre-rotation",
    "car-fluids-check", "kids-health-check", "kids-immunisation-check", "kids-school-forms",
    "kids-car-seat-check", "pets-flea-tick", "pets-microchip-details", "pets-council-registration",
    "health-skin-check", "health-gp-checkup", "health-flu-vaccine", "health-prescriptions-check",
    "money-tax-return", "money-drivers-licence", "money-super-check", "money-energy-plan-compare",
    # After QA (1 Dec 2026): neutral words for "tyre" and "trustee service".
    "car-tyre-pressure", "money-will-review",
}
# Tim, 1 Dec 2026 (after the QA re-test): items whose content changed again from the
# version 2 asset (tyre titles restored, roof why tightened with neutral words).
VERSION_3 = {"car-tyre-pressure", "car-tyre-rotation", "home-roof-check"}
NEW_IN_V2 = {"home-leak-check", "home-water-meter-test", "renter-report-problems"}

# Spec 15: shared words must be true anywhere. These never appear in a shared title or
# why (whole words; the short forms are case-sensitive). The app's tests hold the same list.
BANNED_WORDS = [
    "rego", "medicare", "centrelink", "super", "superannuation", "bushfire", "bond", "lodge",
    "council", "logbook", "australia", "australian", "your state", "state's",
    "new south wales", "victoria", "victorian", "queensland", "western australia", "south australia",
    "tasmania", "tasmanian", "northern territory", "australian capital territory",
    # After QA: regional terms with a neutral word available. ("tyre" is a spelling, like licence
    # and storey, so it is allowed: Tim, 1 Dec 2026.)
    "child health nurse", "trustee service",
]
BANNED_EXACT = ["ATO", "GP", "CTP", "NSW", "VIC", "Vic", "QLD", "Qld", "WA", "SA", "TAS", "Tas", "ACT", "NT"]


def banned_in(text):
    lower = text.lower()
    hits = [w for w in BANNED_WORDS if re.search(r"(?<![a-z])" + re.escape(w) + r"(?![a-z])", lower)]
    hits += [w for w in BANNED_EXACT if re.search(r"(?<![A-Za-z])" + re.escape(w) + r"(?![A-Za-z])", text)]
    return hits

# 0 to 100. High-confidence, common items higher; low-confidence items lower.
PRIORITY = {
    "home-smoke-alarm-test": 95,
    "home-smoke-alarm-expiry": 80,
    "home-safety-switch-test": 88,
    "home-gutters-clean": 64,
    "home-aircon-filter-clean": 60,
    "home-aircon-service": 52,
    "home-hot-water-check": 40,
    "home-termite-inspection": 72,
    "home-dryer-vent-clean": 34,
    "home-roof-check": 36,
    # Spec 15 (Tim, 1 Dec 2026): new jobs, medium confidence, mid-table until sourced.
    "home-leak-check": 56,
    "home-water-meter-test": 49,
    "renter-report-problems": 50,
    "renter-inspection-prep": 44,
    "renter-lease-end-check": 70,
    "renter-contents-insurance": 58,
    "renter-repairs-list": 42,
    "renter-condition-photos": 38,
    "car-rego-renewal": 93,
    "car-service": 78,
    "car-tyre-pressure": 84,
    "car-tyre-rotation": 58,
    "car-wiper-blades": 50,
    "car-fluids-check": 56,
    "car-insurance-renewal": 66,
    "kids-health-check": 46,
    "kids-dentist": 74,
    "kids-immunisation-check": 45,
    "kids-school-forms": 48,
    "kids-emergency-contacts": 41,
    "kids-car-seat-check": 47,
    "kids-clothes-shoes-sizes": 35,
    "pets-worming": 68,
    "pets-flea-tick": 67,
    "pets-vaccinations": 63,
    "pets-vet-check": 85,
    "pets-microchip-details": 54,
    "pets-council-registration": 60,
    "health-dentist": 89,
    "health-skin-check": 45,
    "health-eye-test": 43,
    "health-gp-checkup": 65,
    "health-flu-vaccine": 86,
    "health-prescriptions-check": 39,
    "health-first-aid-kit": 52,
    "money-tax-return": 91,
    "money-insurance-renewals": 57,
    "money-health-insurance-review": 59,
    "money-drivers-licence": 62,
    "money-passport-expiry": 64,
    "money-subscriptions-review": 63,
    "money-super-check": 61,
    "money-will-review": 37,
    "money-energy-plan-compare": 55,
    "digital-password-check": 44,
    "digital-phone-backup": 76,
    "digital-computer-backup": 62,
    "digital-update-devices": 66,
    "digital-app-permissions": 36,
    "digital-account-recovery": 42,
}

# Up to three related items each, best first. Every id must exist.
RELATED = {
    "home-smoke-alarm-test": ["home-smoke-alarm-expiry", "home-safety-switch-test"],
    "home-smoke-alarm-expiry": ["home-smoke-alarm-test"],
    "home-safety-switch-test": ["home-smoke-alarm-test"],
    "home-gutters-clean": ["home-roof-check"],
    "home-aircon-filter-clean": ["home-aircon-service"],
    "home-aircon-service": ["home-aircon-filter-clean"],
    "home-hot-water-check": ["home-safety-switch-test"],
    "home-termite-inspection": ["home-roof-check"],
    "home-dryer-vent-clean": ["home-aircon-filter-clean"],
    "home-roof-check": ["home-gutters-clean"],
    "home-leak-check": ["home-water-meter-test", "home-hot-water-check"],
    "home-water-meter-test": ["home-leak-check"],
    "renter-report-problems": ["renter-repairs-list", "renter-inspection-prep"],
    "renter-inspection-prep": ["renter-repairs-list", "renter-condition-photos"],
    "renter-lease-end-check": ["renter-condition-photos", "renter-contents-insurance"],
    "renter-contents-insurance": ["money-insurance-renewals"],
    "renter-repairs-list": ["renter-inspection-prep"],
    "renter-condition-photos": ["renter-lease-end-check"],
    "car-rego-renewal": ["car-insurance-renewal", "money-drivers-licence"],
    "car-service": ["car-tyre-rotation", "car-rego-renewal"],
    "car-tyre-pressure": ["car-tyre-rotation", "car-fluids-check"],
    "car-tyre-rotation": ["car-tyre-pressure"],
    "car-wiper-blades": ["car-fluids-check"],
    "car-fluids-check": ["car-tyre-pressure", "car-wiper-blades"],
    "car-insurance-renewal": ["car-rego-renewal"],
    "kids-health-check": ["kids-immunisation-check", "kids-dentist"],
    "kids-dentist": ["kids-health-check"],
    "kids-immunisation-check": ["kids-health-check"],
    "kids-school-forms": ["kids-emergency-contacts"],
    "kids-emergency-contacts": ["kids-school-forms"],
    "kids-car-seat-check": ["kids-clothes-shoes-sizes"],
    "kids-clothes-shoes-sizes": ["kids-car-seat-check"],
    "pets-worming": ["pets-flea-tick"],
    "pets-flea-tick": ["pets-worming"],
    "pets-vaccinations": ["pets-vet-check"],
    "pets-vet-check": ["pets-vaccinations", "pets-worming"],
    "pets-microchip-details": ["pets-council-registration"],
    "pets-council-registration": ["pets-microchip-details"],
    "health-dentist": ["health-gp-checkup"],
    "health-skin-check": ["health-gp-checkup"],
    "health-eye-test": ["health-gp-checkup"],
    "health-gp-checkup": ["health-prescriptions-check", "health-skin-check"],
    "health-flu-vaccine": ["health-gp-checkup"],
    "health-prescriptions-check": ["health-first-aid-kit"],
    "health-first-aid-kit": ["health-prescriptions-check"],
    "money-tax-return": ["money-super-check"],
    "money-insurance-renewals": ["money-health-insurance-review"],
    "money-health-insurance-review": ["money-insurance-renewals"],
    "money-drivers-licence": ["money-passport-expiry"],
    "money-passport-expiry": ["money-drivers-licence"],
    "money-subscriptions-review": ["money-energy-plan-compare"],
    "money-super-check": ["money-tax-return"],
    "money-will-review": ["money-super-check"],
    "money-energy-plan-compare": ["money-subscriptions-review"],
    "digital-password-check": ["digital-account-recovery"],
    "digital-phone-backup": ["digital-computer-backup"],
    "digital-computer-backup": ["digital-phone-backup"],
    "digital-update-devices": ["digital-app-permissions"],
    "digital-app-permissions": ["digital-password-check"],
    "digital-account-recovery": ["digital-password-check"],
}

# Lower case phrases matched against what someone types in Add.
KEYWORDS = {
    "home-smoke-alarm-test": ["smoke alarm", "smoke detector", "fire alarm", "smoke alarm rental"],
    "home-smoke-alarm-expiry": ["smoke alarm expiry", "replace smoke alarm"],
    "home-safety-switch-test": ["safety switch", "rcd", "circuit breaker"],
    "home-gutters-clean": ["clean the gutters", "gutters"],
    "home-aircon-filter-clean": ["aircon filter", "air-con filter", "air conditioner filter"],
    "home-aircon-service": ["aircon service", "air-con service", "air conditioner service"],
    "home-hot-water-check": ["hot water", "hot water system"],
    "home-termite-inspection": ["termite", "termites", "pest inspection"],
    "home-dryer-vent-clean": ["dryer vent", "dryer duct", "dryer lint"],
    "home-roof-check": ["roof check", "roof tiles", "roof leak"],
    "home-leak-check": ["water leak", "leaking tap", "dripping tap", "leak check"],
    "home-water-meter-test": ["water meter", "meter reading", "leak test"],
    "renter-report-problems": ["report a leak", "tell the landlord", "landlord repairs"],
    "renter-inspection-prep": ["rental inspection", "routine inspection", "house inspection"],
    "renter-lease-end-check": ["lease ends", "end of lease", "lease renewal"],
    "renter-contents-insurance": ["contents insurance"],
    "renter-repairs-list": ["repairs list", "rental repairs", "property manager"],
    "renter-condition-photos": ["condition report", "rental photos"],
    "car-rego-renewal": ["rego", "car rego", "car registration"],
    "car-service": ["car service", "service the car", "logbook service"],
    "car-tyre-pressure": ["tyre pressure", "tyres", "tire pressure"],
    "car-tyre-rotation": ["tyre rotation", "rotate tyres", "tyre tread"],
    "car-wiper-blades": ["wipers", "wiper blades"],
    "car-fluids-check": ["engine oil", "oil change", "coolant", "washer fluid"],
    "car-insurance-renewal": ["car insurance"],
    "kids-health-check": ["kids health check", "child health check"],
    "kids-dentist": ["kids dentist", "kids dental"],
    "kids-immunisation-check": ["immunisation", "immunisations", "kids vaccinations"],
    "kids-school-forms": ["school forms", "permission slip", "enrolment forms"],
    "kids-emergency-contacts": ["emergency contacts"],
    "kids-car-seat-check": ["car seat", "booster seat"],
    "kids-clothes-shoes-sizes": ["shoe size", "school shoes", "clothes sizes"],
    "pets-worming": ["worming", "worm the dog", "worm the cat", "worming tablet"],
    "pets-flea-tick": ["flea treatment", "flea and tick", "tick treatment", "fleas"],
    "pets-vaccinations": ["pet vaccination", "dog vaccination", "cat vaccination"],
    "pets-vet-check": ["vet check", "vet appointment", "the vet"],
    "pets-microchip-details": ["microchip"],
    "pets-council-registration": ["pet registration", "dog registration", "cat registration"],
    "health-dentist": ["dentist", "dental"],
    "health-skin-check": ["skin check"],
    "health-eye-test": ["eye test", "optometrist", "new glasses"],
    "health-gp-checkup": ["gp appointment", "gp check-up", "doctor appointment", "health check-up"],
    "health-flu-vaccine": ["flu shot", "flu vaccine"],
    "health-prescriptions-check": ["prescription", "prescriptions", "repeat script"],
    "health-first-aid-kit": ["first aid", "first aid kit"],
    "money-tax-return": ["tax return", "lodge tax", "ato"],
    "money-insurance-renewals": ["insurance renewal", "home insurance", "insurance renewals"],
    "money-health-insurance-review": ["health insurance", "private health"],
    "money-drivers-licence": ["drivers licence", "driver's licence", "licence renewal"],
    "money-passport-expiry": ["passport"],
    "money-subscriptions-review": ["subscriptions", "streaming subscriptions", "cancel subscription"],
    "money-super-check": ["superannuation", "super fund", "super balance", "retirement savings", "pension fund"],
    "money-will-review": ["make a will", "update my will", "review my will", "update the will"],
    "money-energy-plan-compare": ["energy plan", "electricity plan", "electricity bill", "power bill"],
    "digital-password-check": ["passwords", "password manager", "change passwords"],
    "digital-phone-backup": ["phone backup", "back up phone"],
    "digital-computer-backup": ["computer backup", "back up computer", "laptop backup"],
    "digital-update-devices": ["software update", "update devices"],
    "digital-app-permissions": ["app permissions"],
    "digital-account-recovery": ["account recovery", "two-factor", "2fa"],
}


def convert(starter):
    starter = [item for item in starter if item["id"] not in MERGED]
    ids = [item["id"] for item in starter]
    known = set(ids)
    topic_of = {}
    for topic_id, (name, members) in TOPICS.items():
        for member in members:
            if member in topic_of:
                sys.exit(f"{member} is in two topics")
            topic_of[member] = topic_id
    for table in (PRIORITY, RELATED, KEYWORDS, topic_of):
        missing = known - set(table)
        extra = set(table) - known
        if missing or extra:
            sys.exit(f"table mismatch: missing={sorted(missing)} extra={sorted(extra)}")
    for item_id, related in RELATED.items():
        for other in related:
            if other not in known or other == item_id or other in MERGED:
                sys.exit(f"bad related {item_id} -> {other}")
    by_id = {item["id"]: item for item in starter}
    for topic_id, (name, members) in TOPICS.items():
        categories = {by_id[m]["category"] for m in members}
        if len(categories) != 1:
            sys.exit(f"topic {topic_id} spans {sorted(categories)}")
    for item_id, rules in list(LOCAL_RULES.items()) + [(k, {c: {} for c in v}) for k, v in HIDDEN_IN.items()]:
        if item_id not in known:
            sys.exit(f"local rule for unknown {item_id}")
        for code in rules:
            if code not in REGION_CODES:
                sys.exit(f"bad region code {item_id} {code}")
    for item_id in VERSION_2 | VERSION_3 | NEW_IN_V2:
        if item_id not in known:
            sys.exit(f"unknown version entry {item_id}")
    items = []
    for item in starter:
        item_id = item["id"]
        hits = banned_in(item["title"]) + banned_in(item["why"])
        if hits:
            sys.exit(f"{item_id}: shared text names a place: {hits}")
        topic_id = topic_of[item_id]
        items.append({
            "id": item_id,
            "version": 3 if item_id in VERSION_3 else 2 if item_id in VERSION_2 else 1,
            "category": item["category"],
            "areas": AREAS.get(item_id, [item["category"]]),
            "topic": {"id": topic_id, "name": TOPICS[topic_id][0]},
            "title": item["title"],
            "why": item["why"],
            "interval": item["interval"],
            "repeatFrom": item["repeatFrom"],
            "suggestedMonth": item["suggestedMonth"],
            "suggestedTime": item["suggestedTime"],
            "alertLevel": ALERT_NAMES[item["alertLevel"]],
            "regions": item["regions"],
            "rulesVary": item["rulesVary"],
            "localRules": LOCAL_RULES.get(item_id, {}),
            "hiddenIn": HIDDEN_IN.get(item_id, []),
            "needsDate": item_id in NEEDS_DATE,
            "priority": PRIORITY[item_id],
            # Tim, 28 Nov 2026: low-confidence items are never pre-ticked (they can be ticked by hand).
            "preTick": item["confidence"] != "low",
            "related": RELATED[item_id],
            "keywords": KEYWORDS[item_id],
            "health": item["health"],
            "link": item["link"],
        })
    return {"schema": SCHEMA, "catalogueVersion": CATALOGUE_VERSION, "items": items}


def add_ordinals(catalogue, table):
    """Spec 16: writes each item's ordinal and the retired ordinals into the asset.

    Fails if an item has no ordinal, two ids share one, an ordinal is not a whole number
    of 0 or more, or a retired id has no ordinal. Ordinals are append-only (LIST-FORMAT
    section 1): never change or reuse one; a new item takes the next unused number.
    """
    ordinals = table.get("ordinals")
    if table.get("format") != 1 or not isinstance(ordinals, dict):
        sys.exit("ordinals.json: expected format 1 with an ordinals map")
    seen = {}
    for item_id, number in ordinals.items():
        if not isinstance(number, int) or isinstance(number, bool) or number < 0:
            sys.exit(f"ordinals.json: bad ordinal for {item_id}: {number!r}")
        if number in seen:
            sys.exit(f"ordinals.json: {item_id} and {seen[number]} share ordinal {number}")
        seen[number] = item_id
    retired = table.get("retired", [])
    for item_id in retired:
        if item_id not in ordinals:
            sys.exit(f"ordinals.json: retired {item_id} has no ordinal")
    for item in catalogue["items"]:
        if item["id"] not in ordinals:
            sys.exit(f"ordinals.json: {item['id']} has no ordinal")
        if item["id"] in retired:
            sys.exit(f"ordinals.json: {item['id']} is retired but still in the catalogue")
        item["ordinal"] = ordinals[item["id"]]
    catalogue["retiredOrdinals"] = sorted(ordinals[item_id] for item_id in retired)
    return catalogue


def main(argv=None):
    import argparse
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ordinals", default=str(ORDINALS), help="ordinals.json to read (tests use a copy)")
    parser.add_argument("--out", default=str(TARGET), help="where to write the asset (tests use a temporary file)")
    args = parser.parse_args(argv)
    starter = json.loads(SOURCE.read_text(encoding="utf-8"))
    catalogue = convert(starter)
    catalogue = add_ordinals(catalogue, json.loads(pathlib.Path(args.ordinals).read_text(encoding="utf-8")))
    target = pathlib.Path(args.out)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(catalogue, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    items = catalogue["items"]
    print(f"{len(items)} items, {len({i['topic']['id'] for i in items})} topics")
    top = sorted(items, key=lambda i: -i["priority"])[:15]
    for rank, item in enumerate(top, 1):
        print(f"{rank:2d}. {item['priority']:3d} {item['id']}: {item['title']}")


if __name__ == "__main__":
    main()
